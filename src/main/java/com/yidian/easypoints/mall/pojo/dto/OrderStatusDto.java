package com.yidian.easypoints.mall.pojo.dto;

import lombok.Data;

// 订单状态变更入参
@Data
public class OrderStatusDto {

    // 目标状态（approved/shipped/completed/rejected/cancelled）
    private String status;

    // 处理备注（rejected/cancelled 必填）
    private String remark;
}
