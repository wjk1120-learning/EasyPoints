package com.yidian.easypoints.task.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 任务领取/提交/审核（task_claims）：uk(task_id, employee_id) 落实一人一任务仅可领取一次
@Data
public class TaskClaimEntity {

    private Long id;

    // 任务 ID（关联 tasks.id）
    private Long taskId;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 状态（claimed→submitted→approved/rejected 终态；rejected 必填备注可申诉）
    private String status;

    // 提交的成果说明
    private String submittedText;

    // 佐证图片 URL 数组 JSON 字符串（≤9 张，url 来自 POST /miniapp/uploads）
    private String evidenceImages;

    // 审核备注；rejected 时必填（驳回原因）
    private String reviewRemark;

    // 审核管理员（审计快照，不建外键）
    private Long reviewerId;

    // 审核时间
    private Instant reviewedAt;

    // 领取时间（即 created_at）
    private Instant createdAt;

    private Instant updatedAt;
}
