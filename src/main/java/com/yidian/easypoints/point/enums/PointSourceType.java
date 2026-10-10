package com.yidian.easypoints.point.enums;

import lombok.Getter;

// 积分流水业务来源（决定双维度矩阵，数据库设计 5.2 权威口径）
@Getter
public enum PointSourceType {

    // 管理员单笔奖惩
    MANUAL_ADJUSTMENT("manual_adjustment"),

    // 月度批量录分
    MONTHLY_PERFORMANCE("monthly_performance"),

    // 任务审核通过
    TASK_REWARD("task_reward"),

    // 积分申请审核通过
    POINT_APPLICATION("point_application"),

    // 兑换礼品（仅实时维度）
    MALL_ORDER("mall_order"),

    // 订单驳回/取消退分（仅实时维度）
    MALL_ORDER_REFUND("mall_order_refund"),

    // 申诉通过补分（扣分流水申诉成立，双维度补回）
    APPEAL_COMPENSATION("appeal_compensation"),

    // 冲正（双维度对原流水取反）
    REVERSAL("reversal");

    // 数据库存储值
    private final String code;

    PointSourceType(String code) {
        this.code = code;
    }
}
