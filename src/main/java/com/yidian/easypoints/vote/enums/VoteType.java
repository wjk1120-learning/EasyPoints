package com.yidian.easypoints.vote.enums;

import lombok.Getter;

// 投票类型（创建时选定不可改）
@Getter
public enum VoteType {

    SINGLE("single"),

    MULTIPLE("multiple");

    // 数据库存储值
    private final String code;

    VoteType(String code) {
        this.code = code;
    }

    // 按存储值解析（非法值返回 null）
    public static VoteType fromCode(String code) {
        for (VoteType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }
}
