package com.yidian.easypoints.appeal.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 申诉（appeals，四类目标、一次性）：uk(target_type, target_id) 落实单条异议仅一次申诉
@Data
public class AppealEntity {

    private Long id;

    // 申诉目标类型（point_record/task_claim/order/point_application）
    private String targetType;

    // 申诉目标 ID（与 target_type 联合唯一）
    private Long targetId;

    // 员工 ID（须为目标记录的本人）
    private Long employeeId;

    // 申诉理由（必填）
    private String reason;

    // 佐证图片 URL 数组 JSON 字符串（选填 ≤9 张）
    private String evidenceImages;

    // 两阶段状态机：pending_department_review → department_rejected(终) 或 department_approved → pending_hr_review → hr_approved | hr_rejected(终)
    private String status;

    // 部门初审人（审计快照，不建外键）
    private Long departmentReviewerId;

    // 人事复审人（审计快照，不建外键）
    private Long hrReviewerId;

    // 处理备注（审核时必填）
    private String resultRemark;

    private Instant createdAt;

    private Instant updatedAt;
}
