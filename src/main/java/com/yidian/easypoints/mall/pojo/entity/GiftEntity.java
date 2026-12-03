package com.yidian.easypoints.mall.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 礼品（gifts）
@Data
public class GiftEntity {

    private Long id;

    // 礼品名称
    private String name;

    // 兑换所需实时积分
    private Integer pointsCost;

    // 库存（兑换 -1、驳回/取消回补 +1，事务内 FOR UPDATE 防超兑）
    private Integer stock;

    // 上架状态（active=员工端可见 / inactive=下架隐藏）
    private String status;

    // 单人限兑数量（NULL=不限，应用层校验）
    private Integer limitPerUser;

    // 封面图 URL（/uploads/gifts/{id}/cover-{uuid}.{ext}）
    private String coverImageUrl;

    // 商品描述（选填，≤500 字；员工端礼品卡片纯展示）
    private String description;

    private Instant createdAt;

    private Instant updatedAt;
}
