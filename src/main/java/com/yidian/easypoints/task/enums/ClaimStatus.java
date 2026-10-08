package com.yidian.easypoints.task.enums;

import lombok.Getter;

// 任务领取状态机：claimed→submitted→approved/rejected（终态；rejected 必填备注可申诉）
@Getter
public enum ClaimStatus {

    CLAIMED("claimed", "已领取"),

    SUBMITTED("submitted", "已提交"),

    APPROVED("approved", "通过"),

    REJECTED("rejected", "驳回");

    // 数据库存储值
    private final String code;

    // 中文展示（消息/日志富化）
    private final String text;

    ClaimStatus(String code, String text) {
        this.code = code;
        this.text = text;
    }
}
