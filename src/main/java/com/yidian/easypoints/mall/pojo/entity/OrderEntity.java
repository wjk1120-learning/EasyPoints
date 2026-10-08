package com.yidian.easypoints.mall.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 兑换订单（orders）：礼品名与积分均为下单时快照，防改名/改价影响历史
@Data
public class OrderEntity {

    private Long id;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 礼品 ID（关联 gifts.id）
    private Long giftId;

    // 礼品名快照
    private String giftName;

    // 成交积分快照（仅扣实时积分）
    private Integer pointsCost;

    // 状态机：pending_review→approved→shipped→completed；pending_review/approved→rejected、pending_review→cancelled（终态退分+回补库存）
    private String status;

    // 审核备注（rejected/cancelled 必填）
    private String reviewRemark;

    private Instant createdAt;

    private Instant updatedAt;
}
