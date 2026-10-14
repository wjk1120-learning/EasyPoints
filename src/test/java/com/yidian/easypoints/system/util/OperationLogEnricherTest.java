package com.yidian.easypoints.system.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 操作日志富化单测（actionText/businessSummary/traceKey/员工动作判定）
class OperationLogEnricherTest {

    @Test
    void isEmployeeAction_shouldClassifyEmployeeActions() {
        // 员工动作：兑换/申诉/领任务/提交任务/申请/投票
        assertTrue(OperationLogEnricher.isEmployeeAction("order.created"));
        assertTrue(OperationLogEnricher.isEmployeeAction("appeal.created"));
        assertTrue(OperationLogEnricher.isEmployeeAction("task.claimed"));
        assertTrue(OperationLogEnricher.isEmployeeAction("task.submitted"));
        assertTrue(OperationLogEnricher.isEmployeeAction("application.created"));
        assertTrue(OperationLogEnricher.isEmployeeAction("vote.submitted"));
        // 管理动作
        assertFalse(OperationLogEnricher.isEmployeeAction("point_record.created"));
        assertFalse(OperationLogEnricher.isEmployeeAction("order.status_changed"));
        assertFalse(OperationLogEnricher.isEmployeeAction("task.reviewed"));
    }

    @Test
    void actionText_shouldDifferentiatePointRecords() {
        // 按 sourceType/type 细分
        assertEquals("积分冲正", OperationLogEnricher.actionText("point_record.created",
                Map.of("sourceType", "reversal")));
        assertEquals("绩效录分", OperationLogEnricher.actionText("point_record.created",
                Map.of("sourceType", "monthly_performance")));
        assertEquals("积分回退", OperationLogEnricher.actionText("point_record.created",
                Map.of("sourceType", "mall_order_refund")));
        assertEquals("积分扣减", OperationLogEnricher.actionText("point_record.created",
                Map.of("sourceType", "manual_adjustment", "type", "penalty")));
        assertEquals("积分加分", OperationLogEnricher.actionText("point_record.created",
                Map.of("sourceType", "manual_adjustment", "type", "reward")));
        // 其他动作
        assertEquals("订单创建", OperationLogEnricher.actionText("order.created", Map.of()));
        assertEquals("任务审核", OperationLogEnricher.actionText("task.reviewed", Map.of()));
    }

    @Test
    void businessSummary_shouldComposeKeyElements() {
        // 订单创建：ID/礼品/扣减积分
        assertEquals("创建兑换订单 ID:9，礼品：带薪休假半天，扣减积分 1500",
                OperationLogEnricher.businessSummary("order.created",
                        Map.of("order", Map.of("id", 9, "giftName", "带薪休假半天", "pointsCost", 1500))));
        // 状态变更：前后状态
        assertEquals("订单 ID:9 状态从「待审核」变更为「已通过」",
                OperationLogEnricher.businessSummary("order.status_changed",
                        Map.of("orderId", 9, "fromStatus", "待审核", "toStatus", "已通过")));
        // 人工加分：员工/积分/备注
        assertEquals("增加张三 积分 10 分，备注：季度奖励",
                OperationLogEnricher.businessSummary("point_record.created",
                        Map.of("employeeName", "张三", "sourceType", "manual_adjustment",
                                "pointRecord", Map.of("pointsDelta", 10, "remark", "季度奖励"))));
        // 月度绩效：月份 + 积分
        assertEquals("为张三录入 2026-09 月绩效积分 30 分",
                OperationLogEnricher.businessSummary("point_record.created",
                        Map.of("employeeName", "张三", "sourceType", "monthly_performance", "sourceId", "2026-09",
                                "pointRecord", Map.of("pointsDelta", 30))));
        // 冲正：原流水 ID
        assertEquals("冲正张三 积分 -10 分，原流水 ID:55",
                OperationLogEnricher.businessSummary("point_record.created",
                        Map.of("employeeName", "张三", "sourceType", "reversal", "sourceId", "55",
                                "pointRecord", Map.of("pointsDelta", -10))));
    }

    @Test
    void traceBusinessKey_shouldDeriveStableKeys() {
        // 业务键含实体标识，且字符集受限
        assertEquals("order-create-9", OperationLogEnricher.traceBusinessKey("order.created",
                Map.of("order", Map.of("id", 9)), 1L));
        assertEquals("order-status-9", OperationLogEnricher.traceBusinessKey("order.status_changed",
                Map.of("orderId", 9), 1L));
        assertEquals("point-12", OperationLogEnricher.traceBusinessKey("point_record.created",
                Map.of("pointRecord", Map.of("id", 12)), 1L));
        // 未覆盖动作回落 log-id
        assertEquals("unknown-action-3", OperationLogEnricher.traceBusinessKey("unknown.action",
                Map.of(), 3L));
    }
}
