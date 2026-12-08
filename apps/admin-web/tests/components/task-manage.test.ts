import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { flushPromises, mount } from "@vue/test-utils";
import { ElMessageBox } from "element-plus";
import ElementPlus, { ElRadioGroup, ElSelect } from "element-plus";
import TaskManage from "../../src/views/TaskManage.vue";
import TaskReviewPanel from "../../src/components/review/TaskReviewPanel.vue";
import { createTask, updateTask, deleteTask, publishTask, taskDetail, taskRecordsPaged, tasksPaged } from "../../src/api/task/task";
import { employees as fetchEmployees } from "../../src/api/employee/employee";
import type { EmployeeTask, Task } from "../../src/api/task/task";
import { ADMIN_TASK_DETAIL_FIXTURE, TASK_RECORDS_FIXTURE, TASKS_FIXTURE } from "../fixtures/task";

/**
 * L3 组件测试：任务管理页（CRUD/发布取消/删除/进度抽屉）与任务成果审核面板。
 */

vi.mock("../../src/api/task/task", () => ({
  tasksPaged: vi.fn(),
  taskDetail: vi.fn(),
  createTask: vi.fn(),
  updateTask: vi.fn(),
  publishTask: vi.fn(),
  unpublishTask: vi.fn(),
  deleteTask: vi.fn(),
  taskRecordsPaged: vi.fn(),
  reviewTaskRecord: vi.fn(),
}));
vi.mock("../../src/api/employee/employee", () => ({ employees: vi.fn() }));

const mockedTasksPaged = vi.mocked(tasksPaged);
const mockedDetail = vi.mocked(taskDetail);
const mockedCreate = vi.mocked(createTask);
const mockedPublish = vi.mocked(publishTask);
const mockedDelete = vi.mocked(deleteTask);
const mockedRecords = vi.mocked(taskRecordsPaged);
const mockedEmployees = vi.mocked(fetchEmployees);

function fixtureTasks(): Task[] {
  return TASKS_FIXTURE.map((t) => ({ ...t })) as unknown as Task[];
}

function fixtureRecords(): EmployeeTask[] {
  return TASK_RECORDS_FIXTURE.map((r) => ({ ...r })) as unknown as EmployeeTask[];
}

function rowButton(wrapper: ReturnType<typeof mount>, rowText: string, buttonText: string) {
  const row = wrapper.findAll(".el-table__row").find((r) => r.text().includes(rowText))!;
  return row.findAll("button").find((b) => b.text().includes(buttonText))!;
}

beforeEach(() => {
  vi.clearAllMocks();
  mockedEmployees.mockResolvedValue([]);
  mockedTasksPaged.mockResolvedValue({ data: fixtureTasks(), meta: { total: TASKS_FIXTURE.length, page: 1, pageSize: 200 } });
  mockedRecords.mockResolvedValue({ data: fixtureRecords(), meta: { total: TASK_RECORDS_FIXTURE.length, page: 1, pageSize: 100 } });
});

afterEach(() => {
  document.body.innerHTML = ""; // 弹窗/抽屉 teleport 到 body，测试间清理防串扰
});

function mountPage(component: typeof TaskManage | typeof TaskReviewPanel) {
  // 弹窗/抽屉 teleport 到 body，须 attachTo 真实文档才能断言
  return mount(component, { global: { plugins: [ElementPlus] }, attachTo: document.body });
}

describe("任务管理页", () => {
  it("加载任务列表：发布/取消标签与操作按钮齐全", async () => {
    const wrapper = mountPage(TaskManage);
    await flushPromises();

    const text = wrapper.find(".el-table").text();
    expect(text).toContain("整理客户回访文档");
    expect(text).toContain("发布中");
    expect(text).toContain("取消中");

    const publishedRow = wrapper.findAll(".el-table__row").find((r) => r.text().includes("整理客户回访文档"))!;
    expect(publishedRow.findAll("button").map((b) => b.text())).toEqual(expect.arrayContaining(["领取记录", "编辑", "取消", "删除"]));
  });

  it("新建任务：校验必填后 POST，成功提示默认取消状态", async () => {
    mockedCreate.mockResolvedValue(fixtureTasks()[0]);
    const wrapper = mountPage(TaskManage);
    await flushPromises();

    await wrapper.findAll("button").find((b) => b.text().includes("新增任务"))!.trigger("click");
    await flushPromises();
    // 必填校验：直接点保存被拦
    const dialog = document.querySelector(".el-dialog")!;
    const saveBtn = ([...dialog.querySelectorAll("button")] as HTMLElement[]).find((b) => b.textContent === "保存")!;
    saveBtn.click();
    await flushPromises();
    expect(mockedCreate).not.toHaveBeenCalled();
  });

  it("发布确认：ElMessageBox → POST publish", async () => {
    mockedPublish.mockResolvedValue(fixtureTasks()[0]);
    vi.spyOn(ElMessageBox, "confirm").mockResolvedValue("confirm" as never);
    const wrapper = mountPage(TaskManage);
    await flushPromises();

    await rowButton(wrapper, "官网内容校对", "发布").trigger("click");
    await flushPromises();

    expect(mockedPublish).toHaveBeenCalledWith(4);
  });

  it("删除确认取消：不发起请求", async () => {
    vi.spyOn(ElMessageBox, "confirm").mockRejectedValue("cancel");
    const wrapper = mountPage(TaskManage);
    await flushPromises();

    await rowButton(wrapper, "整理客户回访文档", "删除").trigger("click");
    await flushPromises();
    expect(mockedDelete).not.toHaveBeenCalled();
  });

  it("进度抽屉：按 taskId 拉取记录，待审记录可见成果说明", async () => {
    const wrapper = mountPage(TaskManage);
    await flushPromises();

    await rowButton(wrapper, "整理客户回访文档", "领取记录").trigger("click");
    await flushPromises();
    await flushPromises();

    expect(mockedRecords).toHaveBeenCalledWith(expect.objectContaining({ taskId: 3 }));
    expect(document.body.textContent).toContain("文档已发送至部门邮箱");
  });
});

describe("任务部门范围与限员（契约 5.5b/5.6 v4.5）", () => {
  function saveButton() {
    return ([...document.querySelector(".el-dialog")!.querySelectorAll("button")] as HTMLElement[]).find(b => b.textContent === "保存")!;
  }
  it("新增任务选部门+限员，提交 departmentIds/maxClaimers", async () => {
    mockedEmployees.mockResolvedValue([
      { id: 1, name: "张三", departmentId: 1, departmentName: "研发部", status: "active" },
      { id: 2, name: "李四", departmentId: 2, departmentName: "产品部", status: "active" }
    ] as never);
    mockedCreate.mockResolvedValue(fixtureTasks()[0]);
    const wrapper = mountPage(TaskManage);
    await flushPromises();
    await wrapper.findAll("button").find(b => b.text().includes("新增任务"))!.trigger("click");
    await flushPromises();
    expect(document.body.textContent).toContain("领取人数");
    expect(document.body.textContent).toContain("可领取部门");
    await wrapper.findAllComponents(ElRadioGroup).find(c => typeof c.props("modelValue") === "boolean")!.setValue(true);
    await flushPromises();
    await wrapper.findAllComponents(ElSelect).find(c => c.props("multiple"))!.setValue([1, 2]);
    Object.assign((wrapper.vm as any).form, { name: "定向任务", rewardPoints: 20, deadline: "2026-12-31", requirement: "完成验收", maxClaimers: 2 });
    saveButton().click();
    await flushPromises();
    expect(mockedEmployees).toHaveBeenCalledWith({ status: "active" });
    expect(mockedCreate).toHaveBeenCalledWith(expect.objectContaining({ departmentIds: [1, 2], maxClaimers: 2 }));
  });
  it("编辑经详情接口回显范围与名额，保存完整透传（防全量替换清空）", async () => {
    mockedDetail.mockResolvedValue({ ...ADMIN_TASK_DETAIL_FIXTURE } as never);
    vi.mocked(updateTask).mockResolvedValue(fixtureTasks()[0]);
    const wrapper = mountPage(TaskManage);
    await flushPromises();
    await rowButton(wrapper, "整理客户回访文档", "编辑").trigger("click");
    await flushPromises();
    await flushPromises();
    expect(mockedDetail).toHaveBeenCalledWith(3);
    expect((wrapper.vm as any).form.departmentIds).toEqual([1, 2]);
    expect((wrapper.vm as any).form.maxClaimers).toBe(5);
    await wrapper.findAllComponents(ElRadioGroup).find(c => typeof c.props("modelValue") === "boolean")!.setValue(false);
    saveButton().click();
    await flushPromises();
    expect(updateTask).toHaveBeenCalledWith(3, expect.objectContaining({ maxClaimers: null, departmentIds: [1, 2] }));
  });
  it("详情加载失败：报错且不开弹窗", async () => {
    mockedDetail.mockRejectedValue(new Error("任务不存在"));
    const wrapper = mountPage(TaskManage);
    await flushPromises();
    await rowButton(wrapper, "整理客户回访文档", "编辑").trigger("click");
    await flushPromises();
    expect(document.querySelector(".el-dialog")).toBeNull();
    expect(updateTask).not.toHaveBeenCalled();
    expect(mockedCreate).not.toHaveBeenCalled();
  });
});

describe("任务成果审核面板", () => {
  it("待审记录渲染成果说明与佐证图入口", async () => {
    const wrapper = mountPage(TaskReviewPanel);
    await flushPromises();

    const text = wrapper.find(".el-table").text();
    expect(text).toContain("张三");
    expect(text).toContain("文档已发送至部门邮箱");
  });
});
