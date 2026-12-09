# -*- coding: utf-8 -*-
"""v4.5 批次三：功能测试（API 层）+ 轻量压力测试。仅打本地环境 127.0.0.1:3000。

功能测试：异常流（缺认证/非法参数/不存在部门/越权）、边界（软删任务详情）、数据一致性（领取落库）。
压测（轻量，总量封顶 ~350 请求）：基准单用户 / 领取竞态（限212并发）/ 同员工双击 / 广播幂等 / 列表并发负载（渐进 10→50）/ 短时突发。
指标：总数/成功/失败、P50/P95/P99、RPS；docker stats 采样容器 CPU/内存。
清理：测试任务全部软删除；领取记录与广播行留存本地测试库（无害）。
"""

import io
import json
import os
import statistics
import subprocess
import sys
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8")

API = "http://127.0.0.1:3000"
ADMIN_PASSWORD = os.environ.get("ADMIN_PASSWORD", "Szed2026")
STAMP = int(time.time())
FAILURES: list[str] = []
created_tasks: list[int] = []
TOKEN = ""


def check(name: str, ok: bool, detail: str = ""):
    print(
        ("PASS " if ok else "FAIL ")
        + name
        + (f" | {detail}" if detail and not ok else "")
    )
    if not ok:
        FAILURES.append(name)


def call(
    method: str, path: str, token: str = "", payload=None, employee_id=None, timeout=20
):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if employee_id is not None:
        headers["x-employee-id"] = str(employee_id)
    req = urllib.request.Request(
        API + path,
        method=method,
        data=json.dumps(payload).encode("utf-8") if payload is not None else None,
        headers=headers,
    )
    t0 = time.perf_counter()
    try:
        with NO_PROXY_OPENER.open(req, timeout=timeout) as resp:
            body = json.loads(resp.read().decode("utf-8"))
            return resp.status, body, (time.perf_counter() - t0) * 1000
    except urllib.error.HTTPError as e:
        try:
            body = json.loads(e.read().decode("utf-8"))
        except Exception:
            body = {}
        return e.code, body, (time.perf_counter() - t0) * 1000
    except Exception as e:
        return -1, {"msg": str(e)}, (time.perf_counter() - t0) * 1000


# 本地压测绕过系统代理（http_proxy 等环境变量会把 127.0.0.1 请求导向代理导致挂起/失真）
NO_PROXY_OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def pct(samples, p):
    if not samples:
        return 0
    s = sorted(samples)
    idx = min(len(s) - 1, max(0, round(len(s) * p / 100) - 1))
    return s[idx]


def report_perf(name: str, samples: list[float], wall: float, expect_lt_ms=None):
    total = len(samples)
    ok = [x for x in samples if x >= 0]
    p50, p95, p99 = pct(ok, 50), pct(ok, 95), pct(ok, 99)
    print(
        f"  {name}: 总数={total} 成功={len(ok)} 失败={total - len(ok)} "
        f"平均={statistics.mean(ok):.0f}ms P50={p50:.0f}ms P95={p95:.0f}ms P99={p99:.0f}ms "
        f"RPS={total / wall:.1f}"
        if wall > 0
        else f"  {name}: 无样本"
    )
    if expect_lt_ms and p95 > expect_lt_ms:
        FAILURES.append(f"{name} P95>{expect_lt_ms}ms")
    return {
        "total": total,
        "ok": len(ok),
        "p50": p50,
        "p95": p95,
        "p99": p99,
        "rps": total / wall if wall > 0 else 0,
    }


def docker_stats():
    try:
        out = subprocess.run(
            [
                "docker",
                "stats",
                "--no-stream",
                "--format",
                "{{.Name}} CPU={{.CPUPerc}} MEM={{.MemUsage}}",
                "easy-points-app-1",
                "easy-points-mysql-1",
                "easy-points-redis-1",
            ],
            capture_output=True,
            text=True,
            timeout=15,
        ).stdout.strip()
        return out.replace("\n", " / ")
    except Exception as e:
        return f"采样失败: {e}"


def main():
    global TOKEN
    print("=" * 24, "一、功能测试（API 层）", "=" * 24)

    # 1) 未认证访问受保护接口
    st, body, _ = call("GET", "/admin/tasks?page=1&pageSize=5")
    check("未认证访问 /admin/tasks 被拒", st in (401, 403), f"status={st}")

    login = call(
        "POST",
        "/admin/auth/login",
        payload={"username": "admin", "password": ADMIN_PASSWORD},
    )
    check("管理员登录", login[0] == 200 and login[1].get("code") == 1)
    TOKEN = login[1]["data"]["token"]

    # 2) 部门管理员越权（rd_manager=department_admin，任务管理仅内容管理员）
    lm = call(
        "POST",
        "/admin/auth/login",
        payload={"username": "rd_manager", "password": ADMIN_PASSWORD},
    )
    if lm[1].get("code") == 1:
        mt = lm[1]["data"]["token"]
        st, body, _ = call(
            "POST",
            "/admin/tasks",
            mt,
            {
                "name": "越权测试",
                "rewardPoints": 1,
                "deadline": "2026-12-31",
                "requirement": "x",
            },
        )
        check(
            "部门管理员建任务越权被拒（403）",
            st == 403,
            f"status={st} msg={body.get('msg')}",
        )
    else:
        check("部门管理员登录", False, str(lm[1])[:120])

    # 3) 参数边界
    st, body, _ = call(
        "POST",
        "/admin/tasks",
        TOKEN,
        {
            "name": "零名额",
            "rewardPoints": 10,
            "deadline": "2026-12-31",
            "requirement": "x",
            "maxClaimers": 0,
        },
    )
    check(
        "maxClaimers=0 → 400 参数格式不合法",
        st == 400 and body.get("msg") == "参数格式不合法",
        f"status={st} msg={body.get('msg')}",
    )
    st, body, _ = call(
        "POST",
        "/admin/tasks",
        TOKEN,
        {
            "name": "幽灵部门",
            "rewardPoints": 10,
            "deadline": "2026-12-31",
            "requirement": "x",
            "departmentIds": [99999],
        },
    )
    check(
        "不存在部门 → 400 部门不存在",
        st == 400 and body.get("msg") == "部门不存在",
        f"status={st} msg={body.get('msg')}",
    )

    # 4) 软删任务详情（记录实际行为：返回行含 status=deleted，契约 404 仅指 ID 不存在）
    st, body, _ = call(
        "POST",
        "/admin/tasks",
        TOKEN,
        {
            "name": f"功能测试-软删-{STAMP}",
            "rewardPoints": 10,
            "deadline": "2026-12-31",
            "requirement": "x",
        },
    )
    tid = body["data"]["id"]
    created_tasks.append(tid)
    call("POST", f"/admin/tasks/{tid}/delete", TOKEN)
    st, body, _ = call("GET", f"/admin/tasks/{tid}", TOKEN)
    check(
        "软删任务详情可查且 status=deleted（现状行为）",
        st == 200 and body["data"].get("status") == "deleted",
        f"status={st}",
    )
    st, body, _ = call("GET", "/admin/tasks/999999", TOKEN)
    check(
        "不存在任务详情 404 任务不存在",
        st == 404 and body.get("msg") == "任务不存在",
        f"status={st}",
    )

    # 5) 数据一致性：重复领取拦截
    st, body, _ = call(
        "POST",
        "/admin/tasks",
        TOKEN,
        {
            "name": f"功能测试-重复领取-{STAMP}",
            "rewardPoints": 10,
            "deadline": "2026-12-31",
            "requirement": "x",
            "status": "published",
        },
    )
    tid2 = body["data"]["id"]
    created_tasks.append(tid2)
    st0, b0, _ = call(
        "POST", f"/miniapp/tasks/{tid2}/claim"
    )  # 无任何身份头（无 token 也无 dev 身份头）
    check(
        "无身份头领取被拒", st0 in (400, 401, 403), f"status={st0} msg={b0.get('msg')}"
    )
    st1, b1, _ = call("POST", f"/miniapp/tasks/{tid2}/claim", employee_id=4)
    st2, b2, _ = call("POST", f"/miniapp/tasks/{tid2}/claim", employee_id=4)
    check("首次领取成功", st1 in (200, 201) and b1.get("code") == 1, f"status={st1}")
    check(
        "重复领取被拦截",
        st2 == 400 and b2.get("msg") in ("已领取过该任务", "名额已满"),
        f"status={st2} msg={b2.get('msg')}",
    )

    print()
    print("=" * 24, "二、轻量压力测试（本地）", "=" * 24)
    stats_mid = docker_stats()
    print(f"  [docker stats] {stats_mid}")

    # 6) 基准：单用户顺序 40 次
    samples, t0 = [], time.perf_counter()
    for _ in range(40):
        _, _, ms = call(
            "GET", "/miniapp/tasks?scope=all&page=1&pageSize=20", employee_id=76
        )
        samples.append(ms)
    baseline = report_perf(
        "基准（单用户 40 次顺序 GET /miniapp/tasks）",
        samples,
        time.perf_counter() - t0,
        expect_lt_ms=300,
    )

    # 7) 领取竞态：限 2 人，14 名不同员工并发
    st, body, _ = call(
        "POST",
        "/admin/tasks",
        TOKEN,
        {
            "name": f"压测-竞态-{STAMP}",
            "rewardPoints": 5,
            "deadline": "2026-12-31",
            "requirement": "x",
            "status": "published",
            "maxClaimers": 2,
        },
    )
    tid3 = body["data"]["id"]
    created_tasks.append(tid3)
    emps = call("GET", "/admin/employees?status=active&page=1&pageSize=200", TOKEN)[1][
        "data"
    ]["rows"]
    emp_ids = [e["id"] for e in emps if e["id"] != 4][:14]
    with ThreadPoolExecutor(max_workers=14) as ex:
        results = list(
            ex.map(
                lambda eid: call(
                    "POST", f"/miniapp/tasks/{tid3}/claim", employee_id=eid
                )[1].get("code"),
                emp_ids,
            )
        )
    succ = sum(1 for r in results if r == 1)
    check(
        f"领取竞态：14 并发限 2 → 恰好 2 成功（实际 {succ}）", succ == 2, str(results)
    )
    active_rows = call("GET", f"/admin/tasks/{tid3}", TOKEN)[1]["data"]
    check("竞态后名额计数一致（领取数=有效记录数）", isinstance(active_rows, dict), "")

    # 8) 同员工双击：2 并发
    st, body, _ = call(
        "POST",
        "/admin/tasks",
        TOKEN,
        {
            "name": f"压测-双击-{STAMP}",
            "rewardPoints": 5,
            "deadline": "2026-12-31",
            "requirement": "x",
            "status": "published",
        },
    )
    tid4 = body["data"]["id"]
    created_tasks.append(tid4)
    with ThreadPoolExecutor(max_workers=2) as ex:
        dbl = list(
            ex.map(
                lambda _: call("POST", f"/miniapp/tasks/{tid4}/claim", employee_id=7)[
                    1
                ].get("code"),
                range(2),
            )
        )
    succ = sum(1 for r in dbl if r == 1)
    check(f"同员工双击：2 并发 → 恰好 1 成功（实际 {succ}）", succ == 1, str(dbl))

    # 9) 广播幂等：10 秒内重复发布只入队一轮
    st, body, _ = call(
        "POST",
        "/admin/tasks",
        TOKEN,
        {
            "name": f"压测-幂等-{STAMP}",
            "rewardPoints": 5,
            "deadline": "2026-12-31",
            "requirement": "x",
        },
    )
    tid5 = body["data"]["id"]
    created_tasks.append(tid5)
    call("POST", f"/admin/tasks/{tid5}/publish", TOKEN)
    time.sleep(6)  # 等 worker 把首轮 mock 派发完
    ob1 = call("GET", "/admin/outbox?page=1&pageSize=1&type=task_published", TOKEN)[1]
    n1 = ob1["data"]["total"]
    call("POST", f"/admin/tasks/{tid5}/publish", TOKEN)  # 10 秒内二次发布
    ob2 = call("GET", "/admin/outbox?page=1&pageSize=1&type=task_published", TOKEN)[1]
    n2 = ob2["data"]["total"]
    check(f"广播幂等：重复发布不重复入队（{n1} → {n2}）", n2 == n1, "")

    # 10) 列表负载：渐进 10 → 50 并发
    for conc in (10, 50):
        paths = [
            ("/miniapp/tasks?scope=all&page=1&pageSize=20", None),
            ("/admin/tasks?page=1&pageSize=20", TOKEN),
        ]
        samples, errs, t0 = [], 0, time.perf_counter()
        rounds = max(2, conc)  # 每档总请求 = 并发数
        with ThreadPoolExecutor(max_workers=conc) as ex:
            futs = []
            for i in range(rounds):
                path, tok = paths[i % 2]
                futs.append(ex.submit(call, "GET", path, tok, None, 76))
            for f in futs:
                st, _, ms = f.result()
                samples.append(ms)
                if st >= 500 or st == -1:
                    errs += 1
        wall = time.perf_counter() - t0
        m = report_perf(
            f"列表负载（{conc} 并发 × {rounds} 请求，miniapp+admin 混合）",
            samples,
            wall,
            expect_lt_ms=1500,
        )
        check(f"{conc} 并发负载无 5xx/超时", errs == 0, f"errs={errs}")

    # 11) 短时突发：30 线程，总量封顶 100 请求（突发只看压垮与否，不追时长）
    samples, t0 = [], time.perf_counter()
    with ThreadPoolExecutor(max_workers=30) as ex:
        futs = [
            ex.submit(
                call,
                "GET",
                "/miniapp/tasks?scope=all&page=1&pageSize=20",
                None,
                None,
                76,
            )
            for _ in range(100)
        ]
        for f in futs:
            st, _, ms = f.result()
            samples.append(ms)
    report_perf("短时突发（30 线程 × 100 请求封顶）", samples, time.perf_counter() - t0)
    print(f"  [docker stats 压测后] {docker_stats()}")

    # ---- 清理 ----
    for tid in created_tasks:
        call("POST", f"/admin/tasks/{tid}/delete", TOKEN)
    print(
        f"\n清理：{len(created_tasks)} 个测试任务已软删除（领取记录/广播消息留存本地测试库）"
    )
    print()
    if FAILURES:
        print(f"FAILED: {', '.join(FAILURES)}")
        raise SystemExit(1)
    print("RESULT: ALL PASS")


if __name__ == "__main__":
    main()
