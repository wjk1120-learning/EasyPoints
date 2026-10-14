package com.yidian.easypoints.mall.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 订单状态机单测（文档契约三态：pending_review→approved 闭环/rejected 终态退分）
class OrderStatusTest {

    @Test
    void canTransitionTo_shouldFollowStateMachine() {
        // 待审核 → 通过/驳回
        assertTrue(OrderStatus.PENDING_REVIEW.canTransitionTo(OrderStatus.APPROVED));
        assertTrue(OrderStatus.PENDING_REVIEW.canTransitionTo(OrderStatus.REJECTED));
    }

    @Test
    void canTransitionTo_shouldRejectIllegalTransitions() {
        // 终态再变更（通过即闭环终点，不可再驳回/变更）
        assertFalse(OrderStatus.APPROVED.canTransitionTo(OrderStatus.REJECTED));
        assertFalse(OrderStatus.REJECTED.canTransitionTo(OrderStatus.APPROVED));
        assertFalse(OrderStatus.APPROVED.canTransitionTo(OrderStatus.APPROVED));
        // 待审核不可自流转
        assertFalse(OrderStatus.PENDING_REVIEW.canTransitionTo(OrderStatus.PENDING_REVIEW));
    }

    @Test
    void terminalAndRefundFlags_shouldBeConsistent() {
        assertTrue(OrderStatus.APPROVED.isTerminal());
        assertTrue(OrderStatus.REJECTED.isTerminal());
        assertFalse(OrderStatus.PENDING_REVIEW.isTerminal());
        // 仅驳回触发退分+回补库存
        assertTrue(OrderStatus.REJECTED.isRefund());
        assertFalse(OrderStatus.APPROVED.isRefund());
        assertFalse(OrderStatus.PENDING_REVIEW.isRefund());
    }
}
