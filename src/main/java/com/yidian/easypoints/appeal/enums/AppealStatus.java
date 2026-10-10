package com.yidian.easypoints.appeal.enums;

import lombok.Getter;

// 申诉状态机（管理端文档契约一级三态）：pending_review → approved（通过并触发补分）/ rejected
// 旧两阶段流程（部门初审→人事复核）废弃；历史数据由迁移脚本归并
@Getter
public enum AppealStatus {

    PENDING_REVIEW("pending_review", "待审核", true),

    APPROVED("approved", "审核通过", false),

    REJECTED("rejected", "已驳回", false);

    // 数据库存储值
    private final String code;

    // 中文展示
    private final String text;

    // 是否可审核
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
