package com.yidian.easypoints.appeal.enums;

import lombok.Getter;

// 申诉目标类型（四类；一次性由 uk_appeal_target 唯一约束保证）
@Getter
public enum AppealTargetType {

    // 积分流水（建议为扣分类流水）
    POINT_RECORD("point_record"),

    // 任务领取（仅 rejected 可申诉）
    TASK_CLAIM("task_claim"),

    // 订单（仅 rejected/cancelled 可申诉）
    ORDER("order"),

    // 积分申请（仅 rejected 可申诉）
    POINT_APPLICATION("point_application");

    // 数据库存储值
    private final String code;

    AppealTargetType(String code) {
        this.code = code;
    }

    // 按存储值解析（非法值返回 null）
    public static AppealTargetType fromCode(String code) {
        for (AppealTargetType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }
}
