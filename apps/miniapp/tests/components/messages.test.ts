import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const hooks = vi.hoisted(() => ({
  registry: {} as Record<string, Array<(...args: any[]) => any>>
}));

vi.mock("@dcloudio/uni-app", () => ({
  onShow: (cb: (...args: unknown[]) => unknown) => (hooks.registry.onShow ||= []).push(cb),
  onReachBottom: (cb: (...args: unknown[]) => unknown) => (hooks.registry.onReachBottom ||= []).push(cb)
}));

vi.mock("../../api/message/message", () => ({
  fetchMessages: vi.fn(),
  markMessageRead: vi.fn(async () => ({})),
  markAllMessagesRead: vi.fn(async () => ({}))
}));

import { flushPromises, mount } from "@vue/test-utils";
import { createUniStub } from "../helpers/uni-stub";
import Messages from "../../pages/messages/index.vue";
import { fetchMessages, markMessageRead, markAllMessagesRead } from "../../api/message/message";

/** 契约 10.1 Message 形状：附录 E 枚举 type + 顶层 voteId 深链（字段名以契约为准：isRead） */
const PAGE1 = {
  data: [
    { id: 1, type: "vote_invitation", title: "系统通知", summary: "有新的投票待你参与：Q4 团建方案评选", isRead: false, voteId: 12, createdAt: "2026-10-15 10:00:00" },
    { id: 2, type: "order_status", title: "兑换审核结果", summary: "你的兑换「颈椎按摩仪」已通过审核", isRead: false, voteId: null, orderId: 88, createdAt: "2026-10-14 10:00:00" },
    { id: 3, type: "point_changed", title: "积分变动", summary: "人工扣分：迟到，-5 分", isRead: true, voteId: null, createdAt: "2026-10-13 10:00:00" }
  ],
  meta: { total: 4, page: 1, pageSize: 20 }
};

const PAGE2 = {
  data: [
    { id: 4, type: "task_review", title: "任务审核结果", summary: "「知识库整理」已通过", isRead: false, voteId: null, createdAt: "2026-10-12 10:00:00" }
  ],
  meta: { total: 4, page: 2, pageSize: 20 }
};

let stub!: ReturnType<typeof createUniStub>;

async function mountMessages() {
  const wrapper = mount(Messages, {
    global: { stubs: { NavBar: true, AppTabBar: true, AppIcon: true, EmptyState: true } }
  });
  for (const cb of hooks.registry.onShow ?? []) await cb();
  await flushPromises();
  return wrapper;
}

describe("通知中心（契约 10.1~10.3 / 附录 E / PRD 4.8）", () => {
  beforeEach(() => {
    stub = createUniStub();
    vi.clearAllMocks();
    delete hooks.registry.onShow;
    delete hooks.registry.onReachBottom;
    // 深拷贝 fixture：组件会原地改 isRead，跨用例共享对象会互相污染
    vi.mocked(fetchMessages).mockResolvedValue(JSON.parse(JSON.stringify(PAGE1)) as never);
  });
  afterEach(() => {
    delete (globalThis as unknown as { uni?: unknown }).uni;
  });

  it("PageResult 解析 + 契约枚举映射类型标签 + 未读数", async () => {
    const wrapper = await mountMessages();

    expect(fetchMessages).toHaveBeenCalledWith({ page: 1, pageSize: 20 });
    const msgs = wrapper.findAll(".msg");
    expect(msgs).toHaveLength(3);
    expect(wrapper.find(".msg-tag").text()).toBe("投票");
    expect(wrapper.html()).toContain("兑换审核");
    expect(wrapper.find(".list-head-text").text()).toContain("2 条未读消息");
  });

  it("投票消息点击：读顶层 voteId 直达投票详情（不再解析 summary），并发已读", async () => {
    const wrapper = await mountMessages();

    await wrapper.findAll(".msg")[0].trigger("tap");
    await flushPromises();

    expect(markMessageRead).toHaveBeenCalledWith(1);
    expect(stub.navigations[0]).toBe("/pages/vote/index?id=12");
  });

  it("普通消息点击：进消息详情页", async () => {
    const wrapper = await mountMessages();

    await wrapper.findAll(".msg")[1].trigger("tap");
    await flushPromises();

    expect(stub.navigations[0]).toContain("/pages/message/index?id=2");
    expect(stub.navigations[0]).toContain(encodeURIComponent("兑换审核结果"));
    expect(stub.navigations[0]).toContain("orderId=88"); // 深链业务 ID 透传（反馈清单 #3）
  });

  it("规则更新消息：类型标签映射规则，点击透传 ruleId 深链", async () => {
    vi.mocked(fetchMessages).mockResolvedValue({
      data: [
        { id: 9, type: "rule_update", title: "规则更新通知", summary: "规则：积分管理制度（第 3 版）已发布，请查看最新内容", isRead: false, voteId: null, ruleId: 5, createdAt: "2026-10-20 10:00:00" }
      ],
      meta: { total: 1, page: 1, pageSize: 20 }
    } as never);
    const wrapper = await mountMessages();

    expect(wrapper.find(".msg-tag").text()).toBe("规则");
    await wrapper.findAll(".msg")[0].trigger("tap");
    await flushPromises();

    expect(stub.navigations[0]).toContain("/pages/message/index?id=9");
    expect(stub.navigations[0]).toContain("ruleId=5");
  });

  it("类型筛选（v4.9 服务端 type 多选）：切换重置第一页并携带 type 参数，结果直达不再本地过滤", async () => {
    const wrapper = await mountMessages();

    // 覆写 showActionSheet：直接命中「礼品动态」（FILTERS 下标 3）
    (stub.uni as unknown as { showActionSheet: (o: { success?: (res: { tapIndex: number }) => void }) => void }).showActionSheet = (o) => o.success?.({ tapIndex: 3 });
    const giftPage = {
      data: [
        { id: 9, type: "gift_stock_adjusted", title: "礼品库存变动", summary: "礼品：保温杯；补货 +10；剩余库存 25 件", isRead: false, giftId: 5, createdAt: "2026-12-10 09:00:00" }
      ],
      meta: { total: 1, page: 1, pageSize: 20 }
    };
    vi.mocked(fetchMessages).mockResolvedValue(JSON.parse(JSON.stringify(giftPage)) as never);
    await wrapper.find(".list-head-filter").trigger("tap");
    await flushPromises();

    const calls = vi.mocked(fetchMessages).mock.calls;
    const lastCall = calls[calls.length - 1]![0] as { page: number; pageSize: number; type?: string };
    expect(lastCall).toEqual({ page: 1, pageSize: 20, type: "gift_published,order_approved,gift_stock_adjusted" });
    // 服务端已按类型过滤：返回什么展示什么（库存变动消息角标=礼品动态组），无本地二次过滤
    expect(wrapper.findAll(".msg")).toHaveLength(1);
    expect(wrapper.find(".msg-tag").text()).toBe("礼品动态");
  });

  it("全员广播（v4.4/v4.6）：任务发布/礼品动态标签渲染，点击深链 switchTab；库存变动归礼品动态组", async () => {
    vi.mocked(fetchMessages).mockResolvedValue({
      data: [
        { id: 21, type: "task_published", title: "新任务发布", summary: "任务：月度之星；奖励 50 积分", isRead: true, createdAt: "2026-12-08 09:00:00" },
        { id: 22, type: "gift_published", title: "新礼品上架", summary: "礼品：保温杯；兑换价 200 积分", isRead: true, createdAt: "2026-12-08 09:01:00" },
        { id: 23, type: "order_approved", title: "兑换动态", summary: "张三 兑换了礼品：保温杯；消耗 200 积分", isRead: true, createdAt: "2026-12-08 09:02:00" },
        { id: 24, type: "gift_stock_adjusted", title: "礼品库存变动", summary: "礼品：保温杯；补货 +10；剩余库存 25 件", isRead: true, createdAt: "2026-12-10 09:00:00" }
      ],
      meta: { total: 4, page: 1, pageSize: 20 }
    } as never);
    const wrapper = await mountMessages();

    const text = wrapper.text();
    expect(text).toContain("任务发布");
    expect(text).toContain("礼品动态");
    // v4.6 第 4 类广播不落「其他」兜底（角标标签为映射后的礼品动态）
    const stockTag = wrapper.findAll(".msg").find((m) => m.text().includes("礼品库存变动"))!.find(".msg-tag");
    expect(stockTag.text()).toBe("礼品动态");

    await wrapper.findAll(".msg").find((m) => m.text().includes("新任务发布"))!.trigger("tap");
    await flushPromises();
    expect(stub.navigations[0]).toBe("/pages/tasks/index");

    await wrapper.findAll(".msg").find((m) => m.text().includes("新礼品上架"))!.trigger("tap");
    await flushPromises();
    expect(stub.navigations[1]).toBe("/pages/mall/index");

    // v4.6 礼品库存变动点击同样跳积分商城
    await wrapper.findAll(".msg").find((m) => m.text().includes("礼品库存变动"))!.trigger("tap");
    await flushPromises();
    expect(stub.navigations[2]).toBe("/pages/mall/index");
  });

  it("上拉加载第二页：追加且到总数后 footer 显示已全部", async () => {
    const wrapper = await mountMessages();
    expect(wrapper.find(".list-footer").text()).toBe("上拉加载更多");

    vi.mocked(fetchMessages).mockResolvedValue(PAGE2 as never);
    for (const cb of hooks.registry.onReachBottom ?? []) cb();
    await flushPromises();

    expect(fetchMessages).toHaveBeenLastCalledWith({ page: 2, pageSize: 20 });
    expect(wrapper.findAll(".msg")).toHaveLength(4);
    expect(wrapper.find(".list-footer").text()).toBe("已展示全部消息");
  });

  it("重复点击已读过的消息：不再发第二次已读请求（后端对重复标已读 404）", async () => {
    const wrapper = await mountMessages();

    await wrapper.findAll(".msg")[0].trigger("tap"); // 第一次：标已读
    await flushPromises();
    await wrapper.findAll(".msg")[0].trigger("tap"); // 第二次：本地已记录，跳过
    await flushPromises();

    expect(markMessageRead).toHaveBeenCalledTimes(1);
  });

  it("全部已读：调契约 10.3 read-all 批量接口，单条接口不发，全部行置已读", async () => {
    const wrapper = await mountMessages();

    await wrapper.find(".list-head-read").trigger("tap");
    await flushPromises();

    expect(markAllMessagesRead).toHaveBeenCalledTimes(1);
    expect(markMessageRead).not.toHaveBeenCalled();
    expect(wrapper.find(".list-head-text").text()).toContain("消息已全部已读");
    expect(wrapper.findAll(".msg-read")).toHaveLength(3);
  });
});
