package com.yidian.easypoints.appeal.enums;

import lombok.Getter;

// 申诉两阶段状态机：pending_department_review → department_rejected(终)
// 或 → department_approved → pending_hr_review → hr_approved | hr_rejected(终)
@Getter
public enum AppealStatus {

    PENDING_DEPARTMENT_REVIEW("pending_department_review", "待部门审核", true),

    DEPARTMENT_APPROVED("department_approved", "部门初审通过", false),

    PENDING_HR_REVIEW("pending_hr_review", "待人事审核", true),

    DEPARTMENT_REJECTED("department_rejected", "部门初审驳回", false),

    HR_APPROVED("hr_approved", "人事审核通过", false),

    HR_REJECTED("hr_rejected", "人事审核驳回", false);

    // 数据库存储值
    private final String code;

    // 中文展示
    private final String text;

    // 是否可审核（两阶段待审态）
    private final boolean reviewable;

    AppealStatus(String code, String text, boolean reviewable) {
        this.code = code;
        this.text = text;
        this.reviewable = reviewable;
    }

    // 按存储值解析（非法值返回 null）
    public static AppealStatus fromCode(String code) {
        for (AppealStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
