package com.yidian.easypoints.mall.enums;

import lombok.Getter;

// 订单状态机：pending_review→approved→shipped→completed；pending_review/approved→rejected、pending_review→cancelled
// rejected/cancelled/completed 为终态；进入 rejected/cancelled（自非终态）触发退分+回补库存
@Getter
public enum OrderStatus {

    PENDING_REVIEW("pending_review", "待审核"),

    APPROVED("approved", "已通过"),

    SHIPPED("shipped", "已发货"),

    COMPLETED("completed", "已完成"),

    REJECTED("rejected", "已驳回"),

    CANCELLED("cancelled", "已取消");

    // 数据库存储值
    private final String code;

    // 中文展示（消息/日志富化）
    private final String text;

    OrderStatus(String code, String text) {
        this.code = code;
        this.text = text;
    }

    // 状态机流转校验（终态不可再变更）
    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case PENDING_REVIEW -> target == APPROVED || target == REJECTED || target == CANCELLED;
            case APPROVED -> target == SHIPPED || target == REJECTED;
            case SHIPPED -> target == COMPLETED;
            default -> false;
        };
    }

    // 是否终态
    public boolean isTerminal() {
        return this == COMPLETED || this == REJECTED || this == CANCELLED;
    }

    // 是否退分态（驳回/取消，进入时退实时积分并回补库存）
    public boolean isRefund() {
        return this == REJECTED || this == CANCELLED;
    }

    // 按存储值解析（非法值返回 null 由调用方转 400）
    public static OrderStatus fromCode(String code) {
        for (OrderStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
