package com.yidian.easypoints.task.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 任务（tasks）：删除为 status=deleted 软删除，保住历史与外键
@Data
public class TaskEntity {

    private Long id;

    // 任务名称
    private String name;

    // 任务描述/简介
    private String description;

    // 奖励积分（>0；审核通过后双积分同加）
    private Integer rewardPoints;

    // 完成要求
    private String requirement;

    // 有效期起（NULL=立即生效）
    private Instant validFrom;

    // 有效期止（NULL=长期有效）
    private Instant validUntil;

    // 状态（draft/active/inactive/deleted 软删除）
    private String status;

    // 创建管理员（审计快照，不建外键）
    private Long createdBy;

    private Instant createdAt;

    private Instant updatedAt;
}
