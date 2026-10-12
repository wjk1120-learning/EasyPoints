package com.yidian.easypoints.appeal.pojo.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.Instant;

// 申诉（appeals，四类目标、一次性）：uk(target_type, target_id) 落实单条异议仅一次申诉
// JSON 输出附小程序契约字段：pointRecordId/statusText/resolution（计算字段，存储列不变）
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

    // 一级状态机（文档契约）：pending_review → approved（通过并补分）/ rejected
    private String status;

    // 审核管理员 ID（一级审核时回填，审计快照，不建外键）
    private Long reviewerId;

    // 处理备注（审核时必填）
    private String resultRemark;

    private Instant createdAt;

    private Instant updatedAt;

    // 关联积分流水 ID（小程序契约字段；仅 targetType=point_record 时=targetId，其余目标为 null）
    // 标准 getter 形式：AppealVo 的同名字段 getter 覆盖本方法，两侧语义一致
    public Long getPointRecordId() {
        return "point_record".equals(targetType) ? targetId : null;
    }

    // 状态中文（小程序契约：机器值 status + 展示值 statusText 双输出）
    @JsonProperty("statusText")
    public String statusText() {
        return switch (status == null ? "" : status) {
            case "pending_review" -> "待审核";
            case "approved" -> "审核通过";
            case "rejected" -> "已驳回";
            default -> "";
        };
    }

    // 处理意见（小程序契约字段，=resultRemark）
    @JsonProperty("resolution")
    public String resolution() {
        return resultRemark;
    }
}
