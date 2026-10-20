package com.yidian.easypoints.notification.constant;

import java.util.Map;

// 消息富化常量：状态/类型中文映射（后端设计 7.9 状态中文映射的唯一口径）
// 工具类禁止实例化
public final class MessageTextMappings {

    private MessageTextMappings() {}

    // 派发状态中文（statusText）
    public static final Map<String, String> OUTBOX_STATUS = Map.of(
            "pending", "待发送",
            "processing", "发送中",
            "sent", "已发送",
            "failed", "发送失败");

    // 订单状态中文
    public static final Map<String, String> ORDER_STATUS = Map.of(
            "pending_review", "待审核",
            "approved", "已通过",
            "shipped", "已发货",
            "completed", "已完成",
            "rejected", "已驳回",
            "cancelled", "已取消");

    // 申诉状态中文（一级三态为现行口径；两阶段历史值保留供未派发存量消息富化）
    public static final Map<String, String> APPEAL_STATUS = Map.of(
            "pending_review", "待审核",
            "approved", "审核通过",
            "rejected", "已驳回",
            "pending_department_review", "待部门审核",
            "department_approved", "部门初审通过",
            "pending_hr_review", "待人事审核",
            "department_rejected", "部门初审驳回",
            "hr_approved", "人事审核通过",
            "hr_rejected", "人事审核驳回");

    // 任务/申请审核结果中文
    public static final Map<String, String> REVIEW_RESULT = Map.of(
            "approved", "通过",
            "rejected", "驳回");

    // 规则更新动作中文（rule_update 消息）
    public static final Map<String, String> RULE_ACTION = Map.of(
            "published", "发布",
            "updated", "更新");
}
