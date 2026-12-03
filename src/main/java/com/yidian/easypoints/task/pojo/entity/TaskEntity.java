package com.yidian.easypoints.task.pojo.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.yidian.easypoints.common.util.TimeUtil;
import lombok.Data;

import java.time.Instant;

// 任务（tasks）：删除为 status=deleted 软删除，保住历史与外键
// JSON 输出附 deadline（yyyy-MM-dd，由 validUntil 推导；管理端文档契约字段）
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

    // 状态（published/unpublished；deleted 为内部软删除值）
    private String status;

    // 领取人数上限（NULL=不限；先到先得，占用口径=状态≠rejected，驳回自动释放名额）
    private Integer maxClaimers;

    // 创建管理员（审计快照，不建外键）
    private Long createdBy;

    private Instant createdAt;

    private Instant updatedAt;

    // 任务截止日（文档契约字段；由 validUntil 取日期部分，NULL=长期有效）
    @JsonProperty("deadline")
    public String deadline() {
        return validUntil == null ? null : TimeUtil.formatDate(validUntil);
    }
}
