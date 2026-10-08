package com.yidian.easypoints.mall.enums;

import lombok.Getter;

// 礼品上架状态
@Getter
public enum GiftStatus {

    ACTIVE("active"),

    INACTIVE("inactive");

    // 数据库存储值
    private final String code;

    GiftStatus(String code) {
        this.code = code;
    }

    // 按存储值解析（非法值返回 null）
    public static GiftStatus fromCode(String code) {
        for (GiftStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
