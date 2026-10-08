package com.yidian.easypoints.rule.enums;

import lombok.Getter;

// 规则状态（仅 published 对员工端可见）
@Getter
public enum RuleStatus {

    DRAFT("draft"),

    PUBLISHED("published");

    // 数据库存储值
    private final String code;

    RuleStatus(String code) {
        this.code = code;
    }

    // 按存储值解析（非法值返回 null）
    public static RuleStatus fromCode(String code) {
        for (RuleStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
