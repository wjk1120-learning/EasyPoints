package com.yidian.easypoints.task.enums;

import lombok.Getter;

// 任务状态（管理端文档契约：published/unpublished；deleted 为内部软删除值，管理端列表默认过滤）
@Getter
public enum TaskStatus {

    UNPUBLISHED("unpublished"),

    PUBLISHED("published"),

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
