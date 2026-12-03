package com.yidian.easypoints.notification.util;

import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.notification.pojo.vo.MessageVo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 消息格式化单测（后端设计 7.9 六类消息的标题/摘要派生规则）
class MessageFormatterTest {

    // 构造消息实体（payload 为原始 JSON）
    private MessageOutboxEntity message(String type, String payload, String status) {
        MessageOutboxEntity entity = new MessageOutboxEntity();
        entity.setId(9L);
        entity.setType(type);
        entity.setPayload(payload);
        entity.setStatus(status);
        return entity;
    }

    @Test
    void format_shouldMapStatusText() {
        // 四态中文映射
        assertEquals("待发送", MessageFormatter.format(message("point_changed", "{}", "pending")).getStatusText());
        assertEquals("发送中", MessageFormatter.format(message("point_changed", "{}", "processing")).getStatusText());
        assertEquals("已发送", MessageFormatter.format(message("point_changed", "{}", "sent")).getStatusText());
        assertEquals("发送失败", MessageFormatter.format(message("point_changed", "{}", "failed")).getStatusText());
    }

    @Test
    void format_pointChangedWithBalancesAndRemark() {
        MessageVo vo = MessageFormatter.format(message("point_changed",
                "{\"pointRecordId\":1,\"pointsDelta\":5,\"balance\":800,\"cumulativeBalance\":1000,\"remark\":\"季度奖励\"}",
                "sent"));
        assertEquals("积分变动通知", vo.getTitle());
        assertEquals("+5 分，实际余额 800，累计余额 1000，备注：季度奖励", vo.getSummary());
    }

    @Test
    void format_pointChangedWithoutBalancesOrRemark() {
        // 无余额时"余额待更新"；负号方向原样；无备注省略备注段
        MessageVo noBalance = MessageFormatter.format(message("point_changed",
                "{\"pointsDelta\":-3}", "pending"));
        assertEquals("-3 分，余额待更新", noBalance.getSummary());
        MessageVo noRemark = MessageFormatter.format(message("point_changed",
                "{\"pointsDelta\":2,\"balance\":10,\"cumulativeBalance\":20}", "pending"));
        assertEquals("+2 分，实际余额 10，累计余额 20", noRemark.getSummary());
    }

    @Test
    void format_orderStatusSkipsMissingFields() {
        // 有礼品名：礼品段优先；状态映射中文；缺省字段跳过
        MessageVo vo = MessageFormatter.format(message("order_status",
                "{\"orderId\":7,\"giftName\":\"京东购物卡\",\"pointsCost\":1000,\"status\":\"approved\"}",
                "sent"));
        assertEquals("订单状态更新", vo.getTitle());
        assertEquals("礼品：京东购物卡；积分：1000；状态：已通过", vo.getSummary());
        // 无礼品名回落订单号
        MessageVo fallback = MessageFormatter.format(message("order_status",
                "{\"orderId\":7,\"status\":\"rejected\",\"reviewRemark\":\"库存不足\"}", "sent"));
        assertEquals("订单：#7；状态：已驳回；处理备注：库存不足", fallback.getSummary());
    }

    @Test
    void format_appealTaskApplicationResults() {
        MessageVo appeal = MessageFormatter.format(message("appeal_result",
                "{\"reason\":\"扣分有误\",\"status\":\"hr_approved\",\"resultRemark\":\"核实后调整\"}", "sent"));
        assertEquals("申诉处理结果", appeal.getTitle());
        assertEquals("申诉原因：扣分有误；处理结果：人事审核通过；处理备注：核实后调整", appeal.getSummary());
        MessageVo task = MessageFormatter.format(message("task_review",
                "{\"claimId\":3,\"taskName\":\"内训分享\",\"rewardPoints\":50,\"status\":\"approved\",\"reviewRemark\":\"通过\"}",
                "sent"));
        assertEquals("任务：内训分享；奖励：50 分；状态：通过；处理备注：通过", task.getSummary());
        MessageVo application = MessageFormatter.format(message("application_review",
                "{\"applicationId\":4,\"points\":30,\"status\":\"rejected\",\"reviewRemark\":\"证据不足\"}", "sent"));
        assertEquals("申请分值：30 分；状态：驳回；处理备注：证据不足", application.getSummary());
    }

    @Test
    void format_voteInvitation() {
        MessageVo vo = MessageFormatter.format(message("vote_invitation",
                "{\"voteId\":11,\"title\":\"月度之星\",\"endAt\":\"2026-10-08T12:00:00.000Z\"}", "pending"));
        assertEquals("投票邀请", vo.getTitle());
        assertEquals("有新的投票待你参与：月度之星（截止 2026-10-08T12:00:00.000Z）", vo.getSummary());
    }

    @Test
    void format_giftPublished() {
        MessageVo vo = MessageFormatter.format(message("gift_published",
                "{\"giftId\":5,\"giftName\":\"保温杯\",\"pointsCost\":200}", "pending"));
        assertEquals("新礼品上架", vo.getTitle());
        assertEquals("礼品：保温杯；兑换价 200 积分", vo.getSummary());
        assertEquals(5L, vo.getGiftId());
    }

    @Test
    void format_taskPublished() {
        MessageVo vo = MessageFormatter.format(message("task_published",
                "{\"taskId\":7,\"taskName\":\"内训分享\",\"rewardPoints\":50}", "pending"));
        assertEquals("新任务发布", vo.getTitle());
        assertEquals("任务：内训分享；奖励 50 积分", vo.getSummary());
        assertEquals(7L, vo.getTaskId());
    }

    @Test
    void format_orderApproved() {
        MessageVo vo = MessageFormatter.format(message("order_approved",
                "{\"orderId\":11,\"giftId\":5,\"giftName\":\"保温杯\",\"pointsCost\":200,\"employeeName\":\"张三\"}",
                "pending"));
        assertEquals("兑换动态", vo.getTitle());
        assertEquals("张三 兑换了礼品：保温杯；消耗 200 积分", vo.getSummary());
        assertEquals(5L, vo.getGiftId());
    }

    @Test
    void format_shouldMarkReadState() {
        MessageOutboxEntity entity = message("point_changed", "{}", "sent");
        entity.setReadAt(java.time.Instant.now());
        assertTrue(MessageFormatter.format(entity).isRead());
        assertFalse(MessageFormatter.format(message("point_changed", "{}", "sent")).isRead());
    }

    @Test
    void format_shouldSerializeIsReadFieldName() {
        // Jackson 按 Bean 规范剥 boolean isRead 的 is 前缀（输出 read），
        // @JsonProperty("isRead") 锚定序列化名回契约 10.1；readAt 不能被误判为裸 read
        String json = JsonUtil.toJson(MessageFormatter.format(message("point_changed", "{}", "sent")));
        assertTrue(json.contains("\"isRead\":false"), () -> "应输出 isRead 字段: " + json);
        assertFalse(json.contains("\"read\":"), () -> "不应再输出裸 read 字段: " + json);
    }

    @Test
    void format_shouldPromoteDeepLinkBusinessIds() {
        // 反馈清单 #3：payload 业务 ID 提升为顶层深链字段（消息详情直达申诉表单），无条件提取、互不冲突
        MessageVo point = MessageFormatter.format(message("point_changed",
                "{\"pointRecordId\":101,\"pointsDelta\":5}", "sent"));
        assertEquals(101L, point.getPointRecordId());
        assertNull(point.getOrderId());
        assertNull(point.getClaimId());
        assertNull(point.getApplicationId());
        assertNull(point.getVoteId());

        MessageVo order = MessageFormatter.format(message("order_status",
                "{\"orderId\":7,\"status\":\"approved\"}", "sent"));
        assertEquals(7L, order.getOrderId());
        assertNull(order.getPointRecordId());

        MessageVo task = MessageFormatter.format(message("task_review",
                "{\"claimId\":3,\"taskName\":\"内训分享\",\"status\":\"approved\"}", "sent"));
        assertEquals(3L, task.getClaimId());

        MessageVo application = MessageFormatter.format(message("application_review",
                "{\"applicationId\":4,\"points\":30,\"status\":\"rejected\"}", "sent"));
        assertEquals(4L, application.getApplicationId());

        // 非数值与缺省 payload → null，不阻断展示
        assertNull(MessageFormatter.format(message("point_changed", "{\"pointRecordId\":\"x\"}", "sent")).getPointRecordId());
        assertNull(MessageFormatter.format(message("point_changed", "{}", "sent")).getPointRecordId());
        assertNull(MessageFormatter.format(message("vote_invitation", "{\"voteId\":11}", "pending")).getPointRecordId());
    }

    @Test
    void format_ruleUpdateTitleAndSummary() {
        // rule_update：标题固定，摘要=规则名+版本+动作（发布/更新）；ruleId 提升为深链字段
        MessageVo published = MessageFormatter.format(message("rule_update",
                "{\"ruleId\":5,\"title\":\"积分管理制度\",\"version\":3,\"action\":\"published\"}", "pending"));
        assertEquals("规则更新通知", published.getTitle());
        assertEquals("规则：积分管理制度（第 3 版）已发布，请查看最新内容", published.getSummary());
        assertEquals(5L, published.getRuleId());

        MessageVo updated = MessageFormatter.format(message("rule_update",
                "{\"ruleId\":5,\"title\":\"积分管理制度\",\"version\":4,\"action\":\"updated\"}", "pending"));
        assertEquals("规则：积分管理制度（第 4 版）已更新，请查看最新内容", updated.getSummary());
    }

    @Test
    void format_ruleUpdateDefaultsAndNullRuleId() {
        // action 非法回退"更新"；无 ruleId 深链为 null
        MessageVo fallback = MessageFormatter.format(message("rule_update",
                "{\"title\":\"积分管理制度\",\"version\":2,\"action\":\"unknown\"}", "pending"));
        assertEquals("规则：积分管理制度（第 2 版）已更新，请查看最新内容", fallback.getSummary());
        assertNull(MessageFormatter.format(message("rule_update", "{}", "pending")).getRuleId());
    }
}
