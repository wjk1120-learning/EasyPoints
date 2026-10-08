package com.yidian.easypoints.application.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 积分申请（point_applications，员工自申报）
@Data
public class PointApplicationEntity {

    private Long id;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 申请分值（必填、正数；CHECK 约束兜底）
    private Integer points;

    // 贡献描述（必填）
    private String description;

    // 佐证图片 URL 数组 JSON 字符串（选填 ≤9 张）
    private String evidenceImages;

    // 状态（pending/approved/rejected）
    private String status;

    // 审核备注；rejected 必填
    private String reviewRemark;

    // 审核管理员（审计快照，不建外键）
    private Long reviewerId;

    // 审核时间
    private Instant reviewedAt;

    private Instant createdAt;

    private Instant updatedAt;
}
