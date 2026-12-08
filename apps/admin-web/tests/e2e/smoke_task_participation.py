# -*- coding: utf-8 -*-
"""L4 冒烟：任务部门范围+限员（v4.5）— 真实登录 + 真实后端走查 UI 链路（无 route 注入）。

覆盖：新增任务选部门+限员 → 提交字段完整（POST body）→ 列表名额列 →
编辑经详情接口回显（GET /admin/tasks/{id}）→ 清空人数上限保存（PUT body）→ 软删除清理。

前置：admin-web dev server（5173）与后端（3000）已启动；管理员账号密码正确
（ADMIN_PASSWORD 环境变量可覆盖，默认 Szed2026）。任务保持暂缓状态，不触发全员广播。
"""
import os
import sys
import io
import time

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8")

from playwright.sync_api import sync_playwright

BASE = "http://localhost:5173"
ADMIN_PASSWORD = os.environ.get("ADMIN_PASSWORD", "Szed2026")
TASK_NAME = f"v4.5冒烟-部门限员-{int(time.time())}"
FAILURES: list[str] = []


def check(name: str, ok: bool, detail: str = ""):
    print(("PASS " if ok else "FAIL ") + name + (f" | {detail}" if detail and not ok else ""))
    if not ok:
        FAILURES.append(name)


with sync_playwright() as p:
    browser = p.chromium.launch(headless=True)
    page = browser.new_page(viewport={"width": 1440, "height": 1100})
    console_errors = []
    page.on("console", lambda m: console_errors.append(m.text) if m.type == "error" else None)

    # 真实登录
    page.goto(BASE)
    page.wait_for_load_state("networkidle")
    page.locator("input").nth(0).fill("admin")
    page.locator("input").nth(1).fill(ADMIN_PASSWORD)
    page.locator("button").filter(has_text="登").first.click()
    page.wait_for_load_state("networkidle")
    page.wait_for_timeout(1200)
    check("真实登录成功", page.locator("input[type=password]").count() == 0, page.url)

    # 新增任务：选部门 + 限 2 人
    page.goto(BASE + "/tasks")
    page.wait_for_selector(".panel", timeout=8000)
    page.locator("button").filter(has_text="新增任务").first.click()
    page.wait_for_selector(".el-dialog", timeout=5000)
    dialog = page.locator(".el-dialog")
    dialog.get_by_placeholder("例如：整理客户回访文档").fill(TASK_NAME)
    dialog.get_by_placeholder("说明验收标准，例如：上传回访记录截图").fill("提交验收文档")
    dialog.locator(".el-date-editor input").fill("2026-12-31")
    dialog.locator(".el-date-editor input").press("Enter")
    check("表单含「领取人数」与「可领取部门」", "领取人数" in dialog.inner_text() and "可领取部门" in dialog.inner_text())

    # 勾选前两个部门（选项来自真实在职员工推导，按 departmentId 升序）
    dialog.locator(".el-select").first.click()
    page.wait_for_selector(".el-select-dropdown__item", timeout=5000)
    options = page.locator(".el-select-dropdown__item:visible")
    label_a = options.nth(0).inner_text()
    label_b = options.nth(1).inner_text()
    options.nth(0).click()
    options.nth(1).click()
    page.keyboard.press("Escape")
    check("部门多选回显选中标签", label_a in dialog.locator(".el-select").first.inner_text())

    # 限员按钮组 + 名额 2
    dialog.locator(".el-radio-button").filter(has_text="限制人数").click()
    page.wait_for_timeout(300)
    dialog.locator(".el-input-number input").nth(1).fill("2")
    dialog.locator(".el-input-number input").nth(1).press("Tab")
    page.screenshot(path="tests/e2e/snapshots/smoke_task_participation_form.png", full_page=True)

    # 保存并截获 POST body
    with page.expect_request(lambda r: r.url.split("?")[0].endswith("/admin/tasks") and r.method == "POST") as req_info:
        dialog.locator("button").filter(has_text="保存").click()
    post_body = req_info.value.post_data_json
    check("POST 携带 maxClaimers=2", post_body is not None and post_body.get("maxClaimers") == 2, str(post_body))
    check("POST 携带 departmentIds 两个部门", isinstance(post_body, dict) and len(post_body.get("departmentIds") or []) == 2, str(post_body))
    dept_ids = sorted(post_body.get("departmentIds") or [])
    page.wait_for_timeout(1200)

    # 列表名额列
    row = page.locator(".el-table__row").filter(has_text=TASK_NAME).first
    check("列表「名额」列显示 限 2 人", "限 2 人" in row.inner_text(), row.inner_text()[:80])

    # 编辑回显：详情接口提供范围
    row.locator("button").filter(has_text="编辑").click()
    page.wait_for_selector(".el-dialog", timeout=5000)
    page.wait_for_timeout(800)
    select_text = page.locator(".el-dialog .el-select").first.inner_text()
    check("编辑回显部门标签", (label_a in select_text) or (label_b in select_text), select_text[:60])
    quota_value = page.locator(".el-dialog .el-input-number input").nth(1).input_value()
    check("编辑回显名额 2", quota_value == "2", quota_value)

    # 切回不限人数后保存：maxClaimers=null 且部门范围保持（防漏传清空）
    page.locator(".el-dialog .el-radio-button").filter(has_text="不限人数").click()
    page.wait_for_timeout(300)
    with page.expect_request(lambda r: "/admin/tasks/" in r.url and r.method == "PUT") as req2:
        page.locator(".el-dialog button").filter(has_text="保存").click()
    put_body = req2.value.post_data_json
    check("PUT maxClaimers=null", put_body is not None and put_body.get("maxClaimers") is None, str(put_body))
    check("PUT departmentIds 保持不丢", sorted(put_body.get("departmentIds") or []) == dept_ids, str(put_body))
    page.wait_for_timeout(1200)

    # 清理：软删除冒烟任务（保持暂缓状态全程未触发广播）
    row = page.locator(".el-table__row").filter(has_text=TASK_NAME).first
    row.locator("button").filter(has_text="删除").click()
    page.wait_for_selector(".el-message-box", timeout=5000)
    page.locator(".el-message-box button").filter(has_text="确认删除").click()
    page.wait_for_timeout(1200)
    check("冒烟任务已删除", page.locator(".el-table__row").filter(has_text=TASK_NAME).count() == 0)

    page.screenshot(path="tests/e2e/snapshots/smoke_task_participation.png", full_page=True)
    js_errors = [e for e in console_errors if "Failed to load resource" not in e and "favicon" not in e.lower()]
    check("无 JS 运行错误", len(js_errors) == 0, "; ".join(js_errors[:3]))
    browser.close()

print(f"\nRESULT: {'ALL PASS' if not FAILURES else 'FAILED: ' + ', '.join(FAILURES)}")
sys.exit(0 if not FAILURES else 1)
