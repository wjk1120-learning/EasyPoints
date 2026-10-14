package com.yidian.easypoints.point.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// 台账规则纯函数单测（双积分矩阵与后端设计 5.2 权威口径一一对照）
class LedgerPolicyUtilTest {

    @Test
    void normalizeDelta_shouldForceSignByExplicitType() {
        // 扣分按负数计入：penalty 输入正数 → 流水为负（存量用例 2）
        assertEquals(-50, LedgerPolicyUtil.normalizeDelta("penalty", 50));
        assertEquals(-50, LedgerPolicyUtil.normalizeDelta("penalty", -50));
        assertEquals(50, LedgerPolicyUtil.normalizeDelta("reward", 50));
        assertEquals(50, LedgerPolicyUtil.normalizeDelta("reward", -50));
        // 未显式给 type：按正负原样
        assertEquals(30, LedgerPolicyUtil.normalizeDelta(null, 30));
        assertEquals(-30, LedgerPolicyUtil.normalizeDelta(null, -30));
    }

    @Test
    void cumulativeDelta_shouldMatchSourceMatrix() {
        // 兑换链路不得触碰实际积分（恒 0）
        assertEquals(0, LedgerPolicyUtil.cumulativeDelta("mall_order", -200));
        assertEquals(0, LedgerPolicyUtil.cumulativeDelta("mall_order_refund", 200));
        // 其余来源双维度同动
        assertEquals(100, LedgerPolicyUtil.cumulativeDelta("manual_adjustment", 100));
        assertEquals(-100, LedgerPolicyUtil.cumulativeDelta("manual_adjustment", -100));
        assertEquals(60, LedgerPolicyUtil.cumulativeDelta("monthly_performance", 60));
        assertEquals(80, LedgerPolicyUtil.cumulativeDelta("task_reward", 80));
        assertEquals(90, LedgerPolicyUtil.cumulativeDelta("point_application", 90));
    }

    @Test
    void deriveType_shouldMapSourceType() {
        // 显式 reward/penalty 优先
        assertEquals("reward", LedgerPolicyUtil.deriveType("reward", "manual_adjustment", 10));
        assertEquals("penalty", LedgerPolicyUtil.deriveType("penalty", "manual_adjustment", -10));
        // 按 source_type 映射（文档口径：performance=任务奖励、application=申请到账）
        assertEquals("reward", LedgerPolicyUtil.deriveType(null, "monthly_performance", 5));
        assertEquals("penalty", LedgerPolicyUtil.deriveType(null, "monthly_performance", -5));
        assertEquals("performance", LedgerPolicyUtil.deriveType(null, "task_reward", 5));
        assertEquals("application", LedgerPolicyUtil.deriveType(null, "point_application", 5));
        assertEquals("reward", LedgerPolicyUtil.deriveType(null, "appeal_compensation", 50));
        assertEquals(50, LedgerPolicyUtil.cumulativeDelta("appeal_compensation", 50));
        assertEquals("exchange", LedgerPolicyUtil.deriveType(null, "mall_order", -5));
        assertEquals("refund", LedgerPolicyUtil.deriveType(null, "mall_order_refund", 5));
        assertEquals("reversal", LedgerPolicyUtil.deriveType(null, "reversal", 5));
        // manual 未显式：按正负推断
        assertEquals("reward", LedgerPolicyUtil.deriveType(null, "manual_adjustment", 10));
        assertEquals("penalty", LedgerPolicyUtil.deriveType(null, "manual_adjustment", -10));
    }
}
