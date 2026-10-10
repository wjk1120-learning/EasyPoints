package com.yidian.easypoints.mall.pojo.dto;

import lombok.Data;

// 礼品库存调整入参（相对增减）
@Data
public class GiftStockAdjustDto {

    // 调整增量（正=补货、负=减库存；必填非零）
    private Integer delta;
}
