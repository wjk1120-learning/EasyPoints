package com.yidian.easypoints.notification.util;

import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.notification.constant.MessageTextMappings;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.notification.pojo.vo.MessageVo;

import java.util.Map;

// 消息格式化（formatEmployeeMessage）：按 7.9 规则从 payload 派生 title/summary/statusText，前端通知中心直接消费
// 纯函数无状态，单测直接覆盖
// 工具类禁止实例化
public final class MessageFormatter {

    private MessageFormatter() {}

    // 富化消息行（statusText/中文映射 + 按类型派生标题摘要 + payload 深链 ID 提取）
    public static MessageVo format(MessageOutboxEntity entity) {
        MessageVo vo = new MessageVo();
        vo.setId(entity.getId());
        vo.setType(entity.getType());
        vo.setStatus(entity.getStatus());
        vo.setStatusText(MessageTextMappings.OUTBOX_STATUS.getOrDefault(entity.getStatus(), entity.getStatus()));
        vo.setRead(entity.getReadAt() != null);
        vo.setReadAt(entity.getReadAt());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        Map<String, Object> payload = readPayloadSafely(entity);
        vo.setVoteId(numericId(payload, "voteId"));
        vo.setGiftId(numericId(payload, "giftId"));
        vo.setTaskId(numericId(payload, "taskId"));
        vo.setPointRecordId(numericId(payload, "pointRecordId"));
        vo.setOrderId(numericId(payload, "orderId"));
        vo.setClaimId(numericId(payload, "claimId"));
        vo.setApplicationId(numericId(payload, "applicationId"));
        vo.setRuleId(numericId(payload, "ruleId"));
        fillTitleAndSummary(vo, entity);
        return vo;
    }

    // payload 解析（失败静默为空 Map：深链 ID 提取不因脏 payload 阻断消息展示）
    private static Map<String, Object> readPayloadSafely(MessageOutboxEntity entity) {
        try {
            return JsonUtil.readMap(entity.getPayload());
        } catch (Exception e) {
            return Map.of();
        }
    }

    // 取可空数值 ID（payload 含数值时带出为深链字段，缺省/非数值为 null）
    private static Long numericId(Map<String, Object> payload, String key) {
        return payload.get(key) instanceof Number number ? number.longValue() : null;
    }

    // 按类型派生标题与摘要（payload 字段缺失时跳过对应段）
    private static void fillTitleAndSummary(MessageVo vo, MessageOutboxEntity entity) {
        Map<String, Object> payload = JsonUtil.readMap(entity.getPayload());
        switch (entity.getType()) {
            case "point_changed" -> {
                vo.setTitle("积分变动通知");
                vo.setSummary(pointChangedSummary(payload));
            }
            case "order_status" -> {
                vo.setTitle("订单状态更新");
                vo.setSummary(orderStatusSummary(payload));
            }
            case "appeal_result" -> {
                vo.setTitle("申诉处理结果");
                vo.setSummary(join("申诉原因：" + text(payload, "reason"),
                        "处理结果：" + MessageTextMappings.APPEAL_STATUS.getOrDefault(text(payload, "status"), ""),
                        segmentIfPresent("处理备注：", text(payload, "resultRemark"))));
            }
            case "task_review" -> {
                vo.setTitle("任务审核结果");
                vo.setSummary(join("任务：" + text(payload, "taskName"),
                        "奖励：" + text(payload, "rewardPoints") + " 分",
                        "状态：" + MessageTextMappings.REVIEW_RESULT.getOrDefault(text(payload, "status"), ""),
                        segmentIfPresent("处理备注：", text(payload, "reviewRemark"))));
            }
            case "application_review" -> {
                vo.setTitle("积分申请审核结果");
                vo.setSummary(join("申请分值：" + text(payload, "points") + " 分",
                        "状态：" + MessageTextMappings.REVIEW_RESULT.getOrDefault(text(payload, "status"), ""),
                        segmentIfPresent("处理备注：", text(payload, "reviewRemark"))));
            }
            case "vote_invitation" -> {
                vo.setTitle("投票邀请");
                vo.setSummary("有新的投票待你参与：" + text(payload, "title")
                        + "（截止 " + text(payload, "endAt") + "）");
            }
            case "gift_published" -> {
                vo.setTitle("新礼品上架");
                vo.setSummary(join("礼品：" + text(payload, "giftName"),
                        "兑换价 " + (int) number(payload, "pointsCost") + " 积分"));
            }
            case "task_published" -> {
                vo.setTitle("新任务发布");
                vo.setSummary(join("任务：" + text(payload, "taskName"),
                        "奖励 " + (int) number(payload, "rewardPoints") + " 积分"));
            }
            case "order_approved" -> {
                vo.setTitle("兑换动态");
                vo.setSummary(join(text(payload, "employeeName") + " 兑换了礼品：" + text(payload, "giftName"),
                        "消耗 " + (int) number(payload, "pointsCost") + " 积分"));
            }
            case "rule_update" -> {
                vo.setTitle("规则更新通知");
                // Map.of 派生的映射不接受 null key 查询：action 缺省先归一空串再查映射
                String action = text(payload, "action");
                String actionText = MessageTextMappings.RULE_ACTION.getOrDefault(action == null ? "" : action, "更新");
                vo.setSummary("规则：" + text(payload, "title")
                        + "（第 " + text(payload, "version") + " 版）已" + actionText
                        + "，请查看最新内容");
            }
            default -> {
                // 未知类型：标题退化为类型码，摘要退化为原文
                vo.setTitle(entity.getType());
                vo.setSummary(entity.getPayload());
            }
        }
    }

    // 积分变动摘要：±N 分，实际余额 X，累计余额 Y，备注：r（无余额时"余额待更新"，无备注省略备注段）
    private static String pointChangedSummary(Map<String, Object> payload) {
        int delta = (int) number(payload, "pointsDelta");
        String signed = delta > 0 ? "+" + delta : String.valueOf(delta);
        StringBuilder sb = new StringBuilder(signed).append(" 分");
        Integer balance = nullableInt(payload, "balance");
        Integer cumulative = nullableInt(payload, "cumulativeBalance");
        if (balance == null && cumulative == null) {
            sb.append("，余额待更新");
        } else {
            if (balance != null) {
                sb.append("，实际余额 ").append(balance);
            }
            if (cumulative != null) {
                sb.append("，累计余额 ").append(cumulative);
            }
        }
        String remark = text(payload, "remark");
        if (remark != null && !remark.isBlank()) {
            sb.append("，备注：").append(remark);
        }
        return sb.toString();
    }

    // 订单状态摘要：分号拼接 [礼品：x / 订单：#id、积分、状态、处理备注]（缺省字段跳过）
    private static String orderStatusSummary(Map<String, Object> payload) {
        String giftName = text(payload, "giftName");
        String orderId = text(payload, "orderId");
        String subject = giftName != null ? "礼品：" + giftName
                : (orderId != null ? "订单：#" + orderId : null);
        return join(subject,
                segmentIfPresent("积分：", text(payload, "pointsCost")),
                segmentIfPresent("状态：",
                        MessageTextMappings.ORDER_STATUS.getOrDefault(text(payload, "status"), text(payload, "status"))),
                segmentIfPresent("处理备注：", text(payload, "reviewRemark")));
    }

    // 分号拼接（null 段跳过）
    private static String join(String... segments) {
        StringBuilder sb = new StringBuilder();
        for (String segment : segments) {
            if (segment == null || segment.isBlank()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append("；");
            }
            sb.append(segment);
        }
        return sb.toString();
    }

    // 有值才拼前缀段
    private static String segmentIfPresent(String prefix, String value) {
        return value == null || value.isBlank() ? null : prefix + value;
    }

    // 取字符串值（缺失返回 null）
    private static String text(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value == null ? null : String.valueOf(value);
    }

    // 取数值（缺失按 0）
    private static double number(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value instanceof Number n ? n.doubleValue() : 0;
    }

    // 取可空整数
    private static Integer nullableInt(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value instanceof Number n ? n.intValue() : null;
    }
}
