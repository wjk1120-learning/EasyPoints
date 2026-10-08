package com.yidian.easypoints.application.enums;

import lombok.Getter;

// 积分申请状态（pending→approved/rejected 终态）
@Getter
public enum ApplicationStatus {

    PENDING("pending"),

    APPROVED("approved"),

    REJECTED("rejected");

    // 数据库存储值
    private final String code;

    ApplicationStatus(String code) {
        this.code = code;
    }
}
