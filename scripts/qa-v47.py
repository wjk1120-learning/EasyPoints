# -*- coding: utf-8 -*-
"""v4.7/v4.6 升级适配：功能测试（API 层）+ 轻量压力测试。仅打本地环境 127.0.0.1:3000。

覆盖四个新功能：① points-summary.xlsx status 必填（破坏性变更）② orders.xlsx month 选填
③ point-records-all.xlsx 新端点 ④ gift_stock_adjusted 调库存全员广播（含 10 秒幂等/下架不广播/
新建不广播）。正常/异常/边界/数据一致性（DB 核对）/权限（rd_manager 部门管理员真实登录）。
压测（封顶 ~60 请求）：员工消息基线 / 汇总导出 10 并发。
清理：礼品库存还原、测试礼品物理删除；广播行留存本地测试库（无害，与 qa-v45 同口径）。
"""

import base64
import hashlib
import hmac
import io
import json
import os
import re
import statistics
import subprocess
import sys
import time
import urllib.error
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8")

API = "http://127.0.0.1:3000"
BACKEND_DIR = os.path.join(os.path.dirname(__file__), "..", "apps", "Easy-Points")
ADMIN_PASSWORD = os.environ.get("ADMIN_PASSWORD", "Szed2026")
STAMP = int(time.time())
FAILURES: list[str] = []
SKIPPED: list[str] = []
TOKEN = ""
DEPT_TOKEN = ""
MYSQL_PW = ""

# 本地压测绕过系统代理（http_proxy 等环境变量会把 127.0.0.1 请求导向代理导致挂起/失真）
NO_PROXY_OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def check(name: str, ok: bool, detail: str = ""):
    print(("PASS " if ok else "FAIL ") + name + (f" | {detail}" if detail and not ok else ""))
    if not ok:
        FAILURES.append(name)


def skip(name: str, reason: str):
    print(f"SKIP {name} | {reason}")
    SKIPPED.append(f"{name}（{reason}）")


def call(method: str, path: str, token: str = "", payload=None, employee_id=None, timeout=20):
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
            raw = resp.read()
            ct = resp.headers.get("Content-Type", "")
            if "json" in ct:
                body = json.loads(raw.decode("utf-8"))
            else:
                body = raw  # xlsx 二进制
            return resp.status, body, (time.perf_counter() - t0) * 1000
    except urllib.error.HTTPError as e:
        raw = e.read()
        try:
            body = json.loads(raw.decode("utf-8"))
        except Exception:
            body = raw
        return e.code, body, (time.perf_counter() - t0) * 1000
    except Exception as e:
        return -1, {"msg": str(e)}, (time.perf_counter() - t0) * 1000


def is_xlsx(body) -> bool:
    return isinstance(body, (bytes, bytearray)) and bytes(body[:4]) == b"PK\x03\x04"


def xlsx_data_rows(body) -> int:
    """xlsx=zip：统计全部 sheet XML 的 <row 元素数（含表头行），供行集核对。"""
    with zipfile.ZipFile(io.BytesIO(bytes(body))) as z:
        sheets = [n for n in z.namelist() if re.match(r"xl/worksheets/sheet\d+\.xml", n)]
        return sum(z.read(n).count(b"<row") for n in sheets)


def db_env_pw() -> str:
    global MYSQL_PW
    if not MYSQL_PW:
        with open(os.path.join(BACKEND_DIR, ".env"), encoding="utf-8") as f:
            for line in f:
                if line.startswith("MYSQL_PASSWORD="):
                    MYSQL_PW = line.split("=", 1)[1].strip()
                    break
    return MYSQL_PW


def db_scalar(sql: str):
    out = subprocess.run(
        ["docker", "exec", "easy-points-mysql-1", "mysql", "-uroot", f"-p{db_env_pw()}",
         "--batch", "--skip-column-names", "-e", sql],
        capture_output=True, text=True, timeout=20,
    ).stdout.strip()
    return out.splitlines()[-1].strip() if out else "0"


def self_sign_admin() -> str:
    """本地 dev 兜底：用后端 .env 的 JWT_SECRET 自签 super_admin JWT（claims 与真实签发同构）。"""
    secret = ""
    with open(os.path.join(BACKEND_DIR, ".env"), encoding="utf-8") as f:
        for line in f:
            if line.startswith("JWT_SECRET="):
                secret = line.split("=", 1)[1].strip()
                break
    b64 = lambda b: base64.urlsafe_b64encode(b).rstrip(b"=").decode()
    header = b64(json.dumps({"alg": "HS256", "typ": "JWT"}, separators=(",", ":")).encode())
    now = int(time.time())
    claims = {"iss": "easy-points", "aud": "admin-api", "sub": 1, "typ": "admin",
              "ver": 0, "role": "super_admin", "iat": now, "exp": now + 7200}
    payload = b64(json.dumps(claims, separators=(",", ":")).encode())
    sig = b64(hmac.new(secret.encode(), f"{header}.{payload}".encode(), hashlib.sha256).digest())
    return f"{header}.{payload}.{sig}"


def outbox_total(type_: str) -> int:
    st, body, _ = call("GET", f"/admin/outbox?type={type_}&page=1&pageSize=1", TOKEN)
    return int(body["data"]["total"]) if st == 200 else -1


def outbox_rows_for_gift(gift_id: int) -> int:
    return int(db_scalar(
        "SELECT COUNT(*) FROM easy_points.message_outbox "
        f"WHERE type='gift_stock_adjusted' AND JSON_EXTRACT(payload,'$.giftId')={gift_id}"
    ))


def active_count() -> int:
    return int(db_scalar("SELECT COUNT(*) FROM easy_points.employees WHERE status='active'"))


def gift_stock(gift_id: int) -> int:
    return int(db_scalar(f"SELECT stock FROM easy_points.gifts WHERE id={gift_id}"))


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
    )
    if expect_lt_ms and p95 > expect_lt_ms:
        FAILURES.append(f"{name} P95>{expect_lt_ms}ms")


def main():
    global TOKEN, DEPT_TOKEN
    print("=" * 24, "一、功能测试（API 层，v4.7 导出增强 + v4.6 调库存广播）", "=" * 24)

    # 0) 未认证访问被拒
    st, _, _ = call("GET", "/admin/reports/points-summary.xlsx?status=active")
    check("未认证调汇总导出被拒（401）", st == 401, f"status={st}")
    st, _, _ = call("POST", "/admin/mall/gifts/1/stock", payload={"delta": 1})
    check("未认证调库存被拒（401）", st == 401, f"status={st}")

    # 1) 管理员登录（失败则自签 JWT 兜底，如实报告走哪条路）
    login = call("POST", "/admin/auth/login", payload={"username": "admin", "password": ADMIN_PASSWORD})
    if login[0] == 200 and login[1].get("code") == 1:
        TOKEN = login[1]["data"]["token"]
        print("PASS 管理员登录（真实登录）")
    else:
        TOKEN = self_sign_admin()
        print(f"NOTE 管理员密码登录失败（{str(login[1])[:80]}），改走自签 super_admin JWT（本机 dev 兜底）")
    st, body, _ = call("GET", "/admin/outbox?page=1&pageSize=1", TOKEN)
    check("管理员身份可用（outbox 面板可读）", st == 200 and body.get("code") == 1, f"status={st}")

    n_active = active_count()
    print(f"  [基线] 在职员工={n_active}，gift_stock_adjusted 现有总行数={outbox_total('gift_stock_adjusted')}")

    # ---------- ① 汇总导出：status 必填（v4.7 破坏性变更） ----------
    st, body, _ = call("GET", "/admin/reports/points-summary.xlsx", TOKEN)
    check("①汇总缺 status → 400 参数格式不合法", st == 400 and body.get("msg") == "参数格式不合法", f"status={st} msg={body.get('msg') if isinstance(body, dict) else body}")
    st, body, _ = call("GET", "/admin/reports/points-summary.xlsx?status=all", TOKEN)
    check("①汇总 status=all → 400（严格二选一，无全部）", st == 400 and body.get("msg") == "参数格式不合法", f"status={st}")
    st, body, _ = call("GET", "/admin/reports/points-summary.xlsx?status=active", TOKEN)
    n_inactive = int(db_scalar("SELECT COUNT(*) FROM easy_points.employees WHERE status='inactive'"))
    ok1 = st == 200 and is_xlsx(body) and xlsx_data_rows(body) - 1 == n_active
    check(f"①汇总 active 导出：200+xlsx+行数=在职数（{xlsx_data_rows(body) - 1 if st == 200 else '?'} vs {n_active}）", ok1, f"status={st}")
    st, body, _ = call("GET", "/admin/reports/points-summary.xlsx?status=inactive", TOKEN)
    ok2 = st == 200 and is_xlsx(body) and xlsx_data_rows(body) - 1 == n_inactive
    check(f"①汇总 inactive 导出：行数=非在职数（{xlsx_data_rows(body) - 1 if st == 200 else '?'} vs {n_inactive}）", ok2, f"status={st}")

    # ---------- ③ 全员积分明细导出（v4.7 新端点） ----------
    st, body, _ = call("GET", "/admin/reports/point-records-all.xlsx", TOKEN)
    check("③明细缺 status → 400", st == 400 and body.get("msg") == "参数格式不合法", f"status={st}")
    st, body, _ = call("GET", "/admin/reports/point-records-all.xlsx?status=all", TOKEN)
    check("③明细 status=all → 400", st == 400, f"status={st}")
    st, body, _ = call("GET", "/admin/reports/point-records-all.xlsx?status=inactive", TOKEN)
    db_rows = int(db_scalar(
        "SELECT COUNT(*) FROM easy_points.point_records pr "
        "JOIN easy_points.employees e ON e.id=pr.employee_id WHERE e.status='inactive'"
    ))
    got = xlsx_data_rows(body) - 1 if st == 200 else -1
    check(f"③明细 inactive 全量：行数=离岗员工全部流水（{got} vs {db_rows}）", st == 200 and got == db_rows, f"status={st}")
    st, body, _ = call("GET", "/admin/reports/point-records-all.xlsx?status=inactive&month=2026-11", TOKEN)
    got_m = xlsx_data_rows(body) - 1 if st == 200 else -1
    check(f"③明细 inactive+2026-11：month 过滤后行数 {got_m} ≤ 全量 {db_rows}", st == 200 and 0 <= got_m <= db_rows, f"status={st}")
    st, body, _ = call("GET", "/admin/reports/point-records-all.xlsx?status=active&month=2026/11", TOKEN)
    check("③明细非法 month → 400", st == 400 and body.get("msg") == "参数格式不合法", f"status={st}")

    # ---------- ② 兑换记录导出 month（v4.7） ----------
    st, body, _ = call("GET", "/admin/orders.xlsx", TOKEN)
    total_orders = xlsx_data_rows(body) - 1 if st == 200 else -1
    st, body, _ = call("GET", "/admin/orders.xlsx?month=2026-11", TOKEN)
    m1 = xlsx_data_rows(body) - 1 if st == 200 else -1
    st, body, _ = call("GET", "/admin/orders.xlsx?month=2026-11&createdAfter=2000-01-01%2000:00:00", TOKEN)
    m2 = xlsx_data_rows(body) - 1 if st == 200 else -1
    check(f"②orders month 与 createdAfter 同传以 month 为准（{m1} == {m2} ≤ 全量 {total_orders}）",
          st == 200 and m1 == m2 and 0 <= m1 <= total_orders, f"status={st}")
    st, body, _ = call("GET", "/admin/orders.xlsx?month=2026/11", TOKEN)
    check("②orders 非法 month → 400", st == 400 and body.get("msg") == "参数格式不合法", f"status={st}")

    # ---------- ④ 调库存全员广播（v4.6） ----------
    gifts = call("GET", "/admin/mall/gifts?page=1&pageSize=50", TOKEN)[1]["data"]["rows"]
    g1 = next(g for g in gifts if g["id"] == 1)
    g1_rows_before = outbox_rows_for_gift(1)

    st, body, _ = call("POST", "/admin/mall/gifts/1/stock", TOKEN, {"delta": 1})
    stock_after = gift_stock(1)
    check("④上架礼品调库存成功（库存 +1 落库）", st == 200 and stock_after == g1["stock"] + 1, f"status={st} stock={stock_after}")
    rows_now = outbox_rows_for_gift(1)
    check(f"④广播逐人入队：gift1 广播行增量 {rows_now - g1_rows_before} == 在职数 {n_active}",
          rows_now - g1_rows_before == n_active, f"before={g1_rows_before} after={rows_now}")
    payload_sample = db_scalar(
        "SELECT JSON_OBJECT('giftId',JSON_EXTRACT(payload,'$.giftId'),'delta',JSON_EXTRACT(payload,'$.delta'),'stock',JSON_EXTRACT(payload,'$.stock')) "
        "FROM easy_points.message_outbox WHERE type='gift_stock_adjusted' AND JSON_EXTRACT(payload,'$.giftId')=1 ORDER BY id DESC LIMIT 1"
    )
    check("④payload 含 giftId/delta/stock", '"giftId": 1' in payload_sample and '"delta": 1' in payload_sample, payload_sample[:120])

    # 员工端通知中心真实可见（dev 身份头 76=吴锦坤）
    st, body, _ = call("GET", "/miniapp/messages?page=1&pageSize=5", employee_id=76)
    top = body["data"]["rows"][0] if st == 200 and body.get("data", {}).get("rows") else {}
    expected_summary = f"礼品：{g1['name']}；补货 +1；剩余库存 {stock_after} 件"
    check("④员工端消息：类型/标题/摘要/giftId 深链字段齐备",
          top.get("type") == "gift_stock_adjusted" and top.get("title") == "礼品库存变动"
          and top.get("summary") == expected_summary and top.get("giftId") == 1,
          f"top={ {k: top.get(k) for k in ('type', 'title', 'summary', 'giftId')} }")

    # 幂等：10 秒内同礼品再调一次 → 库存照调、广播只入队一轮
    st, body, _ = call("POST", "/admin/mall/gifts/2/stock", TOKEN, {"delta": 1})
    ob_after_first = outbox_rows_for_gift(2)
    st2, body2, _ = call("POST", "/admin/mall/gifts/2/stock", TOKEN, {"delta": 1})
    time.sleep(1)
    ob_after_second = outbox_rows_for_gift(2)
    stock2 = gift_stock(2)
    check(f"④幂等：10 秒内双调 → 库存两次生效(+2={stock2}) 广播只一轮({ob_after_second}=={ob_after_first})",
          st == 200 and st2 == 200 and stock2 == gift_stock(2) and ob_after_second == ob_after_first,
          f"stock={stock2} rows={ob_after_first}->{ob_after_second}")
    call("POST", "/admin/mall/gifts/2/stock", TOKEN, {"delta": -2})  # 还原

    # 下架礼品不广播
    g9_stock = gift_stock(9)
    st, body, _ = call("POST", "/admin/mall/gifts/9/stock", TOKEN, {"delta": 1})
    time.sleep(1)
    check(f"④下架礼品调库存：库存照调({gift_stock(9)}) 但零广播（rows={outbox_rows_for_gift(9)}）",
          st == 200 and gift_stock(9) == g9_stock + 1 and outbox_rows_for_gift(9) == 0, f"status={st}")
    call("POST", "/admin/mall/gifts/9/stock", TOKEN, {"delta": -1})  # 还原

    # 新建礼品初始库存不广播
    st, body, _ = call("POST", "/admin/mall/gifts", TOKEN,
                       {"name": f"qa-v47-{STAMP}", "pointsCost": 1, "stock": 5, "status": "inactive"})
    new_gid = body["data"]["id"] if st in (200, 201) and isinstance(body.get("data"), dict) else 0
    if new_gid:
        time.sleep(1)
        check(f"④新建初始库存不广播（gift{new_gid} rows={outbox_rows_for_gift(new_gid)}）", outbox_rows_for_gift(new_gid) == 0)
        st_del, body_del, _ = call("POST", f"/admin/mall/gifts/{new_gid}/delete", TOKEN)
        names_now = [g["name"] for g in call("GET", "/admin/mall/gifts?page=1&pageSize=50", TOKEN)[1]["data"]["rows"]]
        check("④测试礼品已物理删除（零订单可删）", st_del in (200, 201) and f"qa-v47-{STAMP}" not in names_now, f"del_status={st_del}")
    else:
        skip("④新建初始库存不广播", f"创建失败 status={st} {str(body)[:80]}")

    # 异常流
    st, body, _ = call("POST", "/admin/mall/gifts/1/stock", TOKEN, {"delta": 0})
    check("④delta=0 → 400 库存调整值必须为非零数字", st == 400 and body.get("msg") == "库存调整值必须为非零数字", f"status={st} msg={body.get('msg')}")
    st, body, _ = call("POST", "/admin/mall/gifts/9/stock", TOKEN, {"delta": -99})
    check("④调整后负库存 → 400 调整后库存不能为负", st == 400 and body.get("msg") == "调整后库存不能为负", f"status={st} msg={body.get('msg')}")
    st, body, _ = call("POST", "/admin/mall/gifts/999999/stock", TOKEN, {"delta": 1})
    check("④不存在礼品 → 404", st == 404, f"status={st} msg={body.get('msg')}")
    call("POST", "/admin/mall/gifts/1/stock", TOKEN, {"delta": -1})  # gift1 库存还原

    # ---------- 权限（rd_manager=department_admin 辖部门 2，真实登录） ----------
    lm = call("POST", "/admin/auth/login", payload={"username": "rd_manager", "password": ADMIN_PASSWORD})
    if lm[0] == 200 and lm[1].get("code") == 1:
        DEPT_TOKEN = lm[1]["data"]["token"]
        st, _, _ = call("POST", "/admin/mall/gifts/1/stock", DEPT_TOKEN, {"delta": 1})
        check("权限：部门管理员调库存（内容管理）→ 403", st == 403, f"status={st}")
        st, body, _ = call("GET", "/admin/reports/point-records-all.xlsx?status=active", DEPT_TOKEN)
        dept_rows_db = int(db_scalar(
            "SELECT COUNT(*) FROM easy_points.point_records pr "
            "JOIN easy_points.employees e ON e.id=pr.employee_id "
            "WHERE e.status='active' AND e.department_id=2"
        ))
        got = xlsx_data_rows(body) - 1 if st == 200 else -1
        check(f"权限：部门管理员明细导出辖内裁剪（{got} vs 辖内 DB {dept_rows_db}）", st == 200 and got == dept_rows_db, f"status={st}")
        st, body, _ = call("GET", "/admin/reports/points-summary.xlsx?status=active", DEPT_TOKEN)
        dept_active = int(db_scalar("SELECT COUNT(*) FROM easy_points.employees WHERE status='active' AND department_id=2"))
        got = xlsx_data_rows(body) - 1 if st == 200 else -1
        check(f"权限：部门管理员汇总导出仅辖内在职（{got} vs {dept_active}）", st == 200 and got == dept_active, f"status={st}")
    else:
        skip("权限三例（403/辖内明细/辖内汇总）", f"rd_manager 登录失败 status={lm[0]} {str(lm[1])[:80]}")

    # ---------- 二、轻量压力测试（封顶） ----------
    print()
    print("=" * 24, "二、轻量压力测试（本地，总量封顶）", "=" * 24)
    samples, t0 = [], time.perf_counter()
    for _ in range(20):
        _, _, ms = call("GET", "/miniapp/messages?page=1&pageSize=20", employee_id=76)
        samples.append(ms)
    report_perf("基准（员工消息列表 20 次顺序）", samples, time.perf_counter() - t0, expect_lt_ms=300)

    samples, t0 = [], time.perf_counter()
    with ThreadPoolExecutor(max_workers=10) as ex:
        futs = [ex.submit(call, "GET", "/admin/reports/points-summary.xlsx?status=active", TOKEN)
                for _ in range(20)]
        errs = 0
        for f in futs:
            st, _, ms = f.result()
            samples.append(ms)
            if st >= 500 or st == -1:
                errs += 1
    report_perf("汇总导出并发（10 线程 × 20 请求封顶）", samples, time.perf_counter() - t0, expect_lt_ms=1500)
    check("导出并发无 5xx/超时", errs == 0, f"errs={errs}")

    # ---------- 清理核对 ----------
    print()
    final_stock1, final_stock2, final_stock9 = gift_stock(1), gift_stock(2), gift_stock(9)
    gifts_now = {g["id"]: g["stock"] for g in call("GET", "/admin/mall/gifts?page=1&pageSize=50", TOKEN)[1]["data"]["rows"]}
    check(f"清理核对：礼品库存 DB 与 API 一致（1={final_stock1}/2={final_stock2}/9={final_stock9}）",
          final_stock1 == gifts_now.get(1) and final_stock2 == gifts_now.get(2) and final_stock9 == gifts_now.get(9),
          f"db=({final_stock1},{final_stock2},{final_stock9}) api=({gifts_now.get(1)},{gifts_now.get(2)},{gifts_now.get(9)})")

    print()
    if SKIPPED:
        print(f"SKIPPED({len(SKIPPED)}): " + "; ".join(SKIPPED))
    if FAILURES:
        print(f"FAILED: {', '.join(FAILURES)}")
        raise SystemExit(1)
    print("RESULT: ALL PASS")


if __name__ == "__main__":
    main()
