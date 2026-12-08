# -*- coding: utf-8 -*-
"""v4.5 定向 H5 冒烟：任务部门范围+限员（员工视角）+ 广播消息深链。

前置：后端（3000，企微 mock）与员工端 dev:h5（5174）已启动；测试账号吴锦坤
（id=76，wecomUserId=WuJinKun，商务部 id=10，active）。

链路：
  1. 管理端 API 造数：任务 A（published，指定商务部，限 2 人）→ 吴锦坤范围内可领；
     任务 B（published，指定行政部）→ 吴锦坤范围外 locked。
  2. H5 用 wecomUserId=WuJinKun 直登 → 任务大厅断言 A 可领取+名额文案、B 灰置「不在可领取范围」。
  3. UI 领取 A → 刷新后变「进行中」。
  4. 通知中心出现「任务发布」广播（上架即全员入队，mock 不真推）→ 点击 switchTab 回任务大厅。
  5. 清理：两个冒烟任务软删除（领取记录与广播消息留存，本地测试库）。
"""
import json
import os
import sys
import io
import time
import urllib.request

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8")

from playwright.sync_api import sync_playwright

BASE = "http://localhost:5174"
API = "http://127.0.0.1:3000"
ADMIN_PASSWORD = os.environ.get("ADMIN_PASSWORD", "Szed2026")
STAMP = int(time.time())
TASK_IN = f"v4.5冒烟-商务部定向-{STAMP}"
TASK_OUT = f"v4.5冒烟-行政部定向-{STAMP}"
FAILURES: list[str] = []


def check(name: str, ok: bool, detail: str = ""):
    print(("PASS " if ok else "FAIL ") + name + (f" | {detail}" if detail and not ok else ""))
    if not ok:
        FAILURES.append(name)


def api_call(method: str, path: str, token: str = "", payload: dict | None = None) -> dict:
    req = urllib.request.Request(
        API + path,
        method=method,
        data=json.dumps(payload).encode("utf-8") if payload is not None else None,
        headers={"Content-Type": "application/json", **({"Authorization": f"Bearer {token}"} if token else {})},
    )
    with urllib.request.urlopen(req, timeout=15) as resp:
        return json.loads(resp.read().decode("utf-8"))


def find_card_text(page, name: str) -> str:
    cards = page.locator(".task-card").filter(has_text=name)
    return cards.first.inner_text() if cards.count() else ""


def main():
    # ---- 造数（管理端 API，dev 头直登） ----
    login = api_call("POST", "/admin/auth/login", payload={"username": "admin", "password": ADMIN_PASSWORD})
    check("管理端登录造数前置", login.get("code") == 1)
    token = login["data"]["token"]
    ta = api_call("POST", "/admin/tasks", token, {
        "name": TASK_IN, "description": "冒烟", "rewardPoints": 10, "requirement": "提交任意说明",
        "deadline": "2026-12-31", "status": "published", "departmentIds": [10], "maxClaimers": 2,
    })
    tb = api_call("POST", "/admin/tasks", token, {
        "name": TASK_OUT, "description": "冒烟", "rewardPoints": 10, "requirement": "提交任意说明",
        "deadline": "2026-12-31", "status": "published", "departmentIds": [4],
    })
    check("任务 A（商务部定向，限 2）创建", ta.get("code") == 1 and ta["data"].get("maxClaimers") == 2, str(ta)[:160])
    check("任务 B（行政部定向，不限）创建", tb.get("code") == 1, str(tb)[:160])
    id_a, id_b = ta["data"]["id"], tb["data"]["id"]

    try:
        with sync_playwright() as p:
            browser = p.chromium.launch(headless=True)
            page = browser.new_page(viewport={"width": 420, "height": 860})
            console_errors = []
            page.on("console", lambda m: console_errors.append(m.text) if m.type == "error" else None)

            # ---- 吴锦坤 dev 直登 ----
            page.goto(BASE)
            page.wait_for_timeout(1500)
            page.evaluate("localStorage.setItem('wecomUserId', 'WuJinKun')")
            page.goto(f"{BASE}/#/pages/tasks/index")
            page.wait_for_timeout(2500)

            card_in = find_card_text(page, TASK_IN)
            check("范围内任务：可领取 + 名额文案", ("可领取" in card_in) and ("已领取 0/2 人" in card_in) and ("剩余 2 个名额" in card_in), card_in[:120])
            check("范围内任务：有领取按钮", "领取任务" in card_in, card_in[:120])
            card_out = find_card_text(page, TASK_OUT)
            check("范围外任务：灰置「不在可领取范围」", "不在可领取范围" in card_out, card_out[:120])
            check("范围外任务：无领取按钮", "领取任务" not in card_out, card_out[:120])
            check("范围外任务：名额文案不限", "不限领取人数" in card_out, card_out[:120])

            # ---- UI 领取 A ----
            page.locator(".task-card").filter(has_text=TASK_IN).locator(".task-button").click()
            page.wait_for_timeout(1800)
            card_in = find_card_text(page, TASK_IN)
            check("领取成功后任务变进行中", "进行中" in card_in, card_in[:120])

            # ---- 通知中心：广播消息 + 深链 ----
            page.goto(f"{BASE}/#/pages/messages/index")
            page.wait_for_timeout(2200)
            body = page.locator("body").inner_text()
            check("通知中心有「任务发布」广播", "任务发布" in body, body[:150])
            row = page.locator(".msg").filter(has_text=TASK_IN).first
            if row.count() == 0:
                row = page.locator(".msg").filter(has_text="新任务发布").first
            row.click()
            page.wait_for_timeout(1800)
            check("广播点击深链回任务大厅", "#/pages/tasks/index" in page.url, page.url)
            page.screenshot(path="tests/e2e/snapshots/h5-task-v45.png", full_page=True)

            js_errors = [e for e in console_errors if "Failed to load resource" not in e and "favicon" not in e.lower()]
            check("无 JS 运行错误", len(js_errors) == 0, "; ".join(js_errors[:3]))
            browser.close()
    finally:
        # ---- 清理：软删除冒烟任务 ----
        for tid in (id_a, id_b):
            api_call("POST", f"/admin/tasks/{tid}/delete", token)
        print("清理：冒烟任务已软删除（领取记录/广播消息留存于本地测试库）")

    print()
    if FAILURES:
        print(f"FAILED: {', '.join(FAILURES)}")
        raise SystemExit(1)
    print("RESULT: ALL PASS")


if __name__ == "__main__":
    main()
