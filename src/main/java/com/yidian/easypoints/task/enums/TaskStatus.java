package com.yidian.easypoints.task.enums;

import lombok.Getter;

// 任务状态（deleted 为软删除，历史领取记录保留）
@Getter
public enum TaskStatus {

    DRAFT("draft"),

    ACTIVE("active"),

    INACTIVE("inactive"),

    DELETED("deleted");

    // 数据库存储值
    private final String code;

    TaskStatus(String code) {
        this.code = code;
    }

    // 按存储值解析（非法值返回 null）
    public static TaskStatus fromCode(String code) {
        for (TaskStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        return null;
    }
}
