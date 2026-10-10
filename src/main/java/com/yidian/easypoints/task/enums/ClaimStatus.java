package com.yidian.easypoints.task.enums;

import lombok.Getter;

// 任务领取状态机（管理端文档契约）：in_progress→pending_review→approved/rejected（终态；rejected 必填备注可申诉）
@Getter
public enum ClaimStatus {

    IN_PROGRESS("in_progress", "进行中"),

    PENDING_REVIEW("pending_review", "待审核"),

    APPROVED("approved", "已通过"),

    REJECTED("rejected", "已驳回");

    // 数据库存储值
    private final String code;

    // 中文展示（消息/日志/导出富化）
    private final String text;

    ClaimStatus(String code, String text) {
        this.code = code;
        this.text = text;
    }
}
