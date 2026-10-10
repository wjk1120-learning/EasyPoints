package com.yidian.easypoints.mall.enums;

import lombok.Getter;

// 订单状态机（管理端文档契约三态）：pending_review → approved（审核通过即闭环终点）/ rejected
// rejected 为终态并触发退分+回补库存；历史 shipped/completed/cancelled 概念废弃（迁移脚本归并）
@Getter
public enum OrderStatus {

    PENDING_REVIEW("pending_review", "待审核"),

    APPROVED("approved", "已通过"),

    REJECTED("rejected", "已驳回");

    // 数据库存储值
    private final String code;

    // 中文展示（消息/日志富化）
    private final String text;

    OrderStatus(String code, String text) {
        this.code = code;
        this.text = text;
    }

    // 状态机流转校验：仅待审核可流转至通过/驳回，approved/rejected 均为终态不可再变更
    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case PENDING_REVIEW -> target == APPROVED || target == REJECTED;
            default -> false;
        };
    }

    // 是否终态
    public boolean isTerminal() {
        return this == APPROVED || this == REJECTED;
    }

    // 是否退分态（驳回进入时退实时积分并回补库存）
    public boolean isRefund() {
        return this == REJECTED;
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
