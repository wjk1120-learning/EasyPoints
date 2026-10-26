package com.yidian.easypoints.mall.pojo.dto;

import lombok.Data;

// 礼品新建/编辑入参
@Data
public class GiftSaveDto {

    // 礼品名称（必填）
    private String name;

    // 兑换所需实时积分（必填、正数）
    private Integer pointsCost;

    // 库存（新建可空默认 0、非负；编辑时忽略——库存变更走 /admin/mall/gifts/{id}/stock 相对增减）
    private Integer stock;

    // 上架状态（active/inactive；可空默认 active）
    private String status;

    // 单人限兑数量（可空=不限）
    private Integer limitPerUser;

    // 商品描述（可空，≤500 字；空白归一存 NULL，编辑传空即清空）
    private String description;
}
