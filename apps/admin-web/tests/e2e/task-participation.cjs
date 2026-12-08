// 独立浏览器冒烟：真实构建页面 + 隔离的 API fixture，不访问业务后端。
// BASE_URL 可指向 Vite 开发/预览服务；PLAYWRIGHT_MODULE 可指定已有 Playwright 入口。
// v4.5：任务部门范围（departmentIds）+ 领取人数上限（maxClaimers），编辑回显走 GET /admin/tasks/{id}。
// 运行前：npm i -D playwright（或全局）+ 本机 Chrome；BASE_URL 默认 dev 端口 5173。
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");
const assert = require("node:assert/strict");
const path = require("node:path");
const os = require("node:os");
const base = process.env.BASE_URL || "http://127.0.0.1:5173";
const task = { id: 1, name: "名额配置演示", description: "回访整理", rewardPoints: 50, requirement: "提交成果", deadline: "2026-12-31", status: "published", maxClaimers: 2 };
const detail = { ...task, departmentIds: [4, 10], departmentNames: ["行政部", "商务部"] };
(async () => {
  const browser = await chromium.launch({ headless: true, channel: "chrome" });
  try {
    const page = await browser.newPage({ viewport: { width: 1440, height: 1100 } });
    const errors = [];
    page.on("pageerror", e => errors.push(e.message));
    await page.addInitScript(() => {
      localStorage.setItem("token", "fixture-only");
      localStorage.setItem("admin", JSON.stringify({ id: 1, name: "测试管理员", role: "super_admin" }));
    });
    const writes = [];
    await page.route("**/admin/**", async route => {
      const req = route.request(), url = new URL(req.url());
      let data;
      if (["POST", "PUT"].includes(req.method())) {
        writes.push({ method: req.method(), path: url.pathname, body: req.postDataJSON() });
        data = { ...task, ...req.postDataJSON() };
      } else if (url.pathname === "/admin/tasks") data = { total: 1, rows: [task] };
      else if (/^\/admin\/tasks\/\d+$/.test(url.pathname)) data = { ...detail, id: Number(url.pathname.split("/").pop()) };
      else if (url.pathname === "/admin/employees") data = { total: 2, rows: [
        { id: 1, name: "张三", departmentId: 4, departmentName: "行政部", status: "active" },
        { id: 2, name: "李四", departmentId: 10, departmentName: "商务部", status: "active" }
      ] };
      else if (url.pathname === "/admin/badges") data = { exchangePending: 0, taskPending: 0, applicationPending: 0, appealPending: 0 };
      else if (url.pathname === "/admin/outbox/meta") data = { failed: 0 };
      else data = { total: 0, rows: [] };
      await route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify({ code: 1, msg: "测试数据", data }) });
    });
    await page.goto(base + "/tasks");
    await page.getByRole("button", { name: "新增任务", exact: true }).click();
    let dialog = page.getByRole("dialog");
    await dialog.getByPlaceholder("例如：整理客户回访文档").fill("部门范围限额任务");
    await dialog.getByPlaceholder("说明验收标准，例如：上传回访记录截图").fill("提交验收文档");
    await dialog.locator(".el-date-editor input").fill("2026-12-31");
    await dialog.locator(".el-date-editor input").press("Enter");
    await dialog.getByText("限制人数", { exact: true }).click();
    await dialog.locator(".el-input-number input").nth(1).fill("2");
    await dialog.locator(".el-input-number input").nth(1).press("Tab");
    // 部门多选：点开下拉勾选两个部门，点头部收起
    await dialog.locator(".el-select").last().click();
    await page.getByRole("option", { name: "行政部", exact: true }).click();
    await page.getByRole("option", { name: "商务部", exact: true }).click();
    await dialog.locator(".el-dialog__header").click();
    assert((await dialog.innerText()).includes("行政部"));
    const screenshot = process.env.SCREENSHOT_PATH || path.join(os.tmpdir(), "easypoints-task-tools", "task-participation.png");
    await page.screenshot({ path: screenshot, fullPage: true });
    await Promise.all([
      page.waitForResponse(r => new URL(r.url()).pathname === "/admin/tasks" && r.request().method() === "POST"),
      dialog.getByRole("button", { name: "保存", exact: true }).click()
    ]);
    assert.equal(writes[0].body.maxClaimers, 2);
    assert.deepEqual([...writes[0].body.departmentIds].sort(), [4, 10]);
    // 编辑回显：详情接口提供范围，弹窗应回填部门 tag 与名额
    await page.getByRole("button", { name: "编辑", exact: true }).click();
    dialog = page.getByRole("dialog");
    await page.waitForTimeout(400);
    assert((await dialog.innerText()).includes("行政部"));
    assert.equal(await dialog.locator(".el-input-number input").nth(1).inputValue(), "2");
    await dialog.getByText("不限人数", { exact: true }).click();
    await Promise.all([
      page.waitForResponse(r => new URL(r.url()).pathname === "/admin/tasks/1" && r.request().method() === "PUT"),
      dialog.getByRole("button", { name: "保存", exact: true }).click()
    ]);
    assert.equal(writes[1].body.maxClaimers, null);
    assert.deepEqual([...writes[1].body.departmentIds].sort(), [4, 10]);
    assert.deepEqual(errors, []);
    console.log(JSON.stringify({ result: "PASS", checks: ["新增部门多选与限员", "提交配置", "编辑回显", "取消人数限制", "无浏览器异常"], screenshot }));
  } finally { await browser.close(); }
})().catch(e => { console.error(e); process.exitCode = 1; });
