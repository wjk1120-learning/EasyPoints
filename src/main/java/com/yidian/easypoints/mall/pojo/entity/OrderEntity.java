package com.yidian.easypoints.mall.pojo.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.Instant;

// 兑换订单（orders）：礼品名与积分均为下单时快照，防改名/改价影响历史
@Data
public class OrderEntity {

    private Long id;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 礼品 ID
    private Long giftId;

    // 礼品名快照
    private String giftName;

    // 成交积分快照（仅扣实时积分）
    private Integer pointsCost;

    // 状态机（文档契约三态）：pending_review→approved（闭环终点）/rejected（终态退分+回补库存）
    private String status;

    // 审核备注（驳回必填）；JSON 输出字段名为 remark（管理端文档契约）
    @JsonProperty("remark")
    private String reviewRemark;

    private Instant createdAt;

    private Instant updatedAt;
}
