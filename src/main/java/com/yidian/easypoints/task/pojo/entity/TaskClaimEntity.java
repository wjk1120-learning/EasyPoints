package com.yidian.easypoints.task.pojo.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.yidian.easypoints.common.util.JsonUtil;
import lombok.Data;
import tools.jackson.core.type.TypeReference;

import java.time.Instant;
import java.util.List;

// 任务领取/提交/审核（task_claims）：uk(task_id, employee_id) 落实一人一任务仅可领取一次
// JSON 输出口径（管理端文档契约）：submittedText→submissionText、evidenceImages 输出为 submissionImages 数组
@Data
public class TaskClaimEntity {

    private Long id;

    // 任务 ID（关联 tasks.id）
    private Long taskId;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 状态（in_progress→pending_review→approved/rejected 终态；rejected 必填备注可申诉）
    private String status;

    // 提交的成果说明；JSON 输出字段名为 submissionText
    @JsonProperty("submissionText")
    private String submittedText;

    // 佐证图片 URL 数组 JSON 字符串（≤9 张，存储格式）；JSON 输出经 getSubmissionImageList 转为数组
    @JsonIgnore
    private String evidenceImages;

    // 审核备注；rejected 时必填（驳回原因）
    private String reviewRemark;

    // 审核管理员（审计快照，不建外键）
    private Long reviewerId;

    // 审核时间
    private Instant reviewedAt;

    // 提交时间（员工提交成果时回填；此前为 NULL）
    private Instant submittedAt;

    // 领取时间（即 created_at）
    private Instant createdAt;

    private Instant updatedAt;

    // 佐证图片 URL 数组（JSON 输出口径：submissionImages 数组；存储异常时降级为空数组）
    @JsonProperty("submissionImages")
    public List<String> getSubmissionImageList() {
        if (evidenceImages == null || evidenceImages.isBlank()) {
            return List.of();
        }
        try {
            return JsonUtil.fromJson(evidenceImages, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
