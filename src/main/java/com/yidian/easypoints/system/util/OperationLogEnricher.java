package com.yidian.easypoints.system.util;

import com.yidian.easypoints.common.util.JsonUtil;

import java.util.Map;
import java.util.Set;

// 操作日志富化纯函数：actionText / businessSummary / trace 业务键 / 员工动作判定（后端设计 7.11 富化规则）
// 无状态可单测；payload 值取数兼容 Integer/Long/String
// 工具类禁止实例化
public final class OperationLogEnricher {

    private OperationLogEnricher() {}

    // 操作对象标签（顶层 targetLabel；按 action 提取关键对象，未覆盖动作为空串）
    public static String targetLabel(String action, Map<String, Object> payload) {
        if (action == null || payload == null) {
            return "";
        }
        return switch (action) {
            case "point_record.created" -> text(payload, "employeeName");
            case "order.created" -> "订单#" + text(map(payload, "order"), "id");
            case "order.status_changed" -> "订单#" + text(payload, "orderId");
            case "appeal.created" -> "申诉#" + text(map(payload, "appeal"), "id");
            case "appeal.reviewed" -> "申诉#" + text(payload, "appealId");
            case "gift.created", "gift.updated" -> "礼品「" + text(map(payload, "gift"), "name") + "」";
            case "gift.published", "gift.unpublished", "gift.cover_uploaded" -> "礼品#" + text(payload, "giftId");
            case "gift.stock_adjusted" -> "礼品#" + text(payload, "giftId");
            case "task.created", "task.updated" -> "任务「" + text(map(payload, "task"), "name") + "」";
            case "task.published", "task.unpublished", "task.deleted" -> "任务#" + text(payload, "taskId");
            case "task.claimed" -> "任务「" + text(payload, "taskName") + "」";
            case "task.submitted", "task.reviewed" -> "任务记录#" + text(payload, "claimId");
            case "application.created" -> "积分申请#" + text(map(payload, "application"), "id");
            case "application.reviewed" -> "积分申请#" + text(payload, "applicationId");
            case "vote.created", "vote.updated", "vote.closed", "vote.exported", "vote.submitted"
                    -> "投票「" + text(payload, "title") + "」";
            default -> "";
        };
    }

    // 备注详情（顶层 remark；各动作备注键兼容取值：流水内 remark / 顶层 remark/reviewRemark/resultRemark）
    public static String remarkOf(Map<String, Object> payload) {
        if (payload == null) {
            return "";
        }
        String recordRemark = text(map(payload, "pointRecord"), "remark");
        if (!recordRemark.isEmpty()) {
            return recordRemark;
        }
        for (String key : new String[] {"remark", "reviewRemark", "resultRemark"}) {
            String value = text(payload, key);
            if (!value.isEmpty()) {
                return value;
            }
        }
        return "";
    }

    // 员工发起的动作（actorText 判定为员工身份）
    private static final Set<String> EMPLOYEE_ACTIONS = Set.of(
            "order.created", "appeal.created", "task.claimed", "task.submitted",
            "application.created", "vote.submitted");

    // 是否员工动作
    public static boolean isEmployeeAction(String action) {
        return EMPLOYEE_ACTIONS.contains(action);
    }

    // 动作中文（point_record.created 按 sourceType/type 细分）
    public static String actionText(String action, Map<String, Object> payload) {
        return switch (action == null ? "" : action) {
            case "point_record.created" -> pointActionText(payload);
            case "order.created" -> "订单创建";
            case "order.status_changed" -> "订单状态变更";
            case "appeal.created" -> "发起申诉";
            case "appeal.reviewed" -> "申诉处理";
            case "gift.created" -> "礼品创建";
            case "gift.updated" -> "礼品编辑";
            case "gift.published" -> "礼品上架";
            case "gift.unpublished" -> "礼品下架";
            case "gift.cover_uploaded" -> "礼品封面上传";
            case "task.created" -> "任务创建";
            case "task.updated" -> "任务编辑";
            case "task.published" -> "任务上架";
            case "task.unpublished" -> "任务下架";
            case "task.deleted" -> "任务删除";
            case "task.claimed" -> "任务领取";
            case "task.submitted" -> "任务提交";
            case "task.reviewed" -> "任务审核";
            case "application.created" -> "积分申请创建";
            case "application.reviewed" -> "积分申请审核";
            case "rules.updated" -> "规则更新";
            case "rule.updated" -> "规则更新";
            case "outbox.retried" -> "消息重试";
            case "outbox.retry_failed" -> "消息批量重试";
            case "wecom.contacts_synced" -> "通讯录同步";
            case "wecom.messages_dispatched" -> "消息派发";
            case "vote.created" -> "投票创建";
            case "vote.updated" -> "投票编辑";
            case "vote.closed" -> "投票关闭";
            case "vote.exported" -> "投票导出";
            case "vote.submitted" -> "投票提交";
            case "auth.token_reuse" -> "令牌重用告警";
            default -> action;
        };
    }

    // 积分流水动作细分：冲正/绩效/回退/兑换扣减/任务奖励/申请到账/扣分/加分
    private static String pointActionText(Map<String, Object> payload) {
        String sourceType = text(payload, "sourceType");
        String type = text(payload, "type");
        return switch (sourceType == null ? "" : sourceType) {
            case "reversal" -> "积分冲正";
            case "monthly_performance" -> "绩效录分";
            case "task_reward" -> "任务奖励";
            case "point_application" -> "申请到账";
            case "mall_order_refund" -> "积分回退";
            case "mall_order" -> "积分扣减";
            default -> "penalty".equals(type) ? "积分扣减" : "reward".equals(type) ? "积分加分" : "积分变动";
        };
    }

    // 业务摘要（按 action 生成中文关键要素；无规则时输出 payload JSON）
    public static String businessSummary(String action, Map<String, Object> payload) {
        if (action == null || payload == null) {
            return "";
        }
        return switch (action) {
            case "point_record.created" -> pointSummary(payload);
            case "order.created" -> {
                Map<String, Object> order = map(payload, "order");
                yield "创建兑换订单 ID:" + text(order, "id") + "，礼品：" + text(order, "giftName")
                        + "，扣减积分 " + numText(order, "pointsCost");
            }
            case "order.status_changed" -> "订单 ID:" + text(payload, "orderId") + " 状态从「"
                    + text(payload, "fromStatus") + "」变更为「" + text(payload, "toStatus") + "」";
            case "appeal.created" -> {
                Map<String, Object> appeal = map(payload, "appeal");
                yield "发起申诉 ID:" + text(appeal, "id") + "，目标：" + text(appeal, "targetType")
                        + "#" + text(appeal, "targetId");
            }
            case "appeal.reviewed" -> "处理申诉 ID:" + text(payload, "appealId") + "（"
                    + ("approved".equals(text(payload, "status")) ? "通过" : "驳回") + "）";
            case "gift.created", "gift.updated" -> {
                Map<String, Object> gift = map(payload, "gift");
                yield ("gift.created".equals(action) ? "创建" : "编辑") + "礼品 ID:" + text(gift, "id")
                        + "，名称：" + text(gift, "name") + "，积分：" + numText(gift, "pointsCost");
            }
            case "gift.published", "gift.unpublished" -> "礼品 ID:" + text(payload, "giftId")
                    + ("gift.published".equals(action) ? " 上架" : " 下架");
            case "gift.cover_uploaded" -> "礼品 ID:" + text(payload, "giftId") + " 上传封面";
            case "task.created", "task.updated" -> {
                Map<String, Object> task = map(payload, "task");
                yield ("task.created".equals(action) ? "创建" : "编辑") + "任务 ID:" + text(task, "id")
                        + "，名称：" + text(task, "name") + "，奖励：" + numText(task, "rewardPoints") + " 分";
            }
            case "task.published", "task.unpublished", "task.deleted" -> {
                String verb = switch (action) {
                    case "task.published" -> "上架";
                    case "task.unpublished" -> "下架";
                    default -> "删除";
                };
                yield "任务 ID:" + text(payload, "taskId") + " " + verb;
            }
            case "task.claimed" -> {
                Map<String, Object> claim = map(payload, "claim");
                yield "领取任务：" + text(payload, "taskName") + "（领取记录 ID:" + text(claim, "id") + "）";
            }
            case "task.submitted" -> "提交任务成果（记录 ID:" + text(payload, "claimId") + "）";
            case "task.reviewed" -> "审核任务「" + text(payload, "taskName") + "」："
                    + ("approved".equals(text(payload, "status")) ? "通过" : "驳回");
            case "application.created" -> {
                Map<String, Object> application = map(payload, "application");
                yield "提交积分申请 ID:" + text(application, "id") + "，分值：" + numText(application, "points");
            }
            case "application.reviewed" -> "审核积分申请 ID:" + text(payload, "applicationId") + "："
                    + ("approved".equals(text(payload, "status")) ? "通过" : "驳回");
            case "rules.updated" -> "更新规则「" + text(payload, "title") + "」至版本 " + numText(payload, "version");
            case "rule.updated" -> "更新积分规则至版本 " + numText(payload, "version");
            case "outbox.retried" -> "重试消息 ID:" + text(payload, "messageId") + "（" + text(payload, "type") + "）";
            case "outbox.retry_failed" -> "批量重试失败消息 " + numText(payload, "count") + " 条";
            case "wecom.contacts_synced" -> "同步通讯录：新增 " + numText(payload, "created")
                    + " / 更新 " + numText(payload, "updated") + " / 禁用 " + numText(payload, "disabled")
                    + "，共 " + numText(payload, "total") + " 人";
            case "wecom.messages_dispatched" -> "派发消息：成功 " + numText(payload, "sent")
                    + "，失败 " + numText(payload, "failed");
            case "vote.created", "vote.updated", "vote.closed", "vote.exported" -> {
                String verb = switch (action) {
                    case "vote.created" -> "创建";
                    case "vote.updated" -> "编辑";
                    case "vote.closed" -> "关闭";
                    default -> "导出";
                };
                yield verb + "投票 ID:" + text(payload, "voteId") + "「" + text(payload, "title") + "」";
            }
            case "vote.submitted" -> "提交投票 ID:" + text(payload, "voteId");
            case "auth.token_reuse" -> "检测到退役刷新令牌重用，撤销会话族 " + numText(payload, "familyId");
            default -> JsonUtil.toJson(payload);
        };
    }

    // 积分摘要：按 source_type 细分（增加/扣减/回退/录入/冲正；sourceId 顶层与流水内兼容取值）
    private static String pointSummary(Map<String, Object> payload) {
        Map<String, Object> record = map(payload, "pointRecord");
        String employee = text(payload, "employeeName");
        String sourceType = text(payload, "sourceType");
        String sourceId = !text(payload, "sourceId").isEmpty()
                ? text(payload, "sourceId") : text(record, "sourceId");
        int delta = (int) num(record, "pointsDelta");
        String remark = text(record, "remark");
        return switch (sourceType) {
            case "monthly_performance" -> "为" + employee + "录入 " + sourceId + " 月绩效积分 " + delta + " 分";
            case "reversal" -> "冲正" + employee + " 积分 " + delta + " 分，原流水 ID:" + sourceId;
            case "mall_order" -> "扣减" + employee + " 积分 " + Math.abs(delta) + " 分，备注：" + remark;
            case "mall_order_refund" -> "回退" + employee + " 积分 " + delta + " 分，备注：" + remark;
            default -> (delta > 0 ? "增加" : "扣减") + employee + " 积分 " + Math.abs(delta) + " 分，备注：" + remark;
        };
    }

    // trace 业务键（trace-{YYYYMMDD}-{key} 的 key 部分，仅 [a-zA-Z0-9_-]）
    public static String traceBusinessKey(String action, Map<String, Object> payload, long logId) {
        if (action == null || payload == null) {
            return "log-" + logId;
        }
        return switch (action) {
            case "order.created" -> "order-create-" + text(map(payload, "order"), "id");
            case "order.status_changed" -> "order-status-" + text(payload, "orderId");
            case "point_record.created" -> "point-" + text(map(payload, "pointRecord"), "id");
            case "appeal.created" -> "appeal-create-" + text(map(payload, "appeal"), "id");
            case "appeal.reviewed" -> "appeal-review-" + text(payload, "appealId");
            case "gift.created", "gift.updated" -> "gift-" + text(map(payload, "gift"), "id");
            case "gift.published", "gift.unpublished", "gift.cover_uploaded" -> "gift-" + text(payload, "giftId");
            case "task.created", "task.updated" -> "task-" + text(map(payload, "task"), "id");
            case "task.published", "task.unpublished", "task.deleted" -> "task-" + text(payload, "taskId");
            case "task.claimed" -> "task-claim-" + text(map(payload, "claim"), "id");
            case "task.submitted" -> "task-submit-" + text(payload, "claimId");
            case "task.reviewed" -> "task-review-" + text(payload, "claimId");
            case "application.created" -> "application-create-" + text(map(payload, "application"), "id");
            case "application.reviewed" -> "application-review-" + text(payload, "applicationId");
            case "rules.updated" -> "rules-" + text(payload, "ruleId");
            case "rule.updated" -> "rules-" + text(payload, "ruleId");
            case "outbox.retried" -> "outbox-" + text(payload, "messageId");
            case "outbox.retry_failed" -> "outbox-batch";
            case "wecom.contacts_synced" -> "wecom-sync";
            case "wecom.messages_dispatched" -> "wecom-dispatch";
            case "vote.created", "vote.updated", "vote.closed", "vote.exported", "vote.submitted"
                    -> "vote-" + text(payload, "voteId");
            case "auth.token_reuse" -> "token-reuse-" + numText(payload, "familyId");
            // 未覆盖动作：action 去非法字符（点号等转为连字符，trace 键仅允许 [a-zA-Z0-9_-]）
            default -> action.replaceAll("[^a-zA-Z0-9]+", "-") + "-" + logId;
        };
    }

    // 取嵌套 Map
    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        return value instanceof Map ? (Map<String, Object>) value : Map.of();
    }

    // 取字符串值
    private static String text(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    // 取数值
    private static double num(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        return value instanceof Number number ? number.doubleValue() : 0;
    }

    // 数值文本（无值输出 0）
    private static String numText(Map<String, Object> payload, String key) {
        Object value = payload == null ? null : payload.get(key);
        return value == null ? "0" : String.valueOf(value);
    }
}
