package com.yidian.easypoints.application.pojo.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.yidian.easypoints.common.util.JsonUtil;
import lombok.Data;
import tools.jackson.core.type.TypeReference;

import java.time.Instant;
import java.util.List;

// 积分申请（point_applications，员工自申报）
// JSON 输出口径（管理端文档契约）：description→reason、evidenceImages 输出为数组；存储列名不受影响
@Data
public class PointApplicationEntity {

    private Long id;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 申请分值（必填、正数；CHECK 约束兜底）
    private Integer points;

    // 贡献描述（必填）；JSON 输出字段名为 reason
    @JsonProperty("reason")
    private String description;

    // 佐证图片 URL 数组 JSON 字符串（选填 ≤9 张，存储格式）；JSON 输出经 evidenceImageList 转为数组
    @JsonIgnore
    private String evidenceImages;

    // 状态（pending_review/approved/rejected）
    private String status;

    // 审核备注；rejected 必填
    private String reviewRemark;

    // 审核管理员（审计快照，不建外键；姓名由列表 VO join 带出）
    private Long reviewerId;

    // 审核时间
    private Instant reviewedAt;

    private Instant createdAt;

    private Instant updatedAt;

    // 佐证图片 URL 数组（JSON 输出口径：数组；存储异常时降级为空数组）
    @JsonProperty("evidenceImages")
    public List<String> getEvidenceImageList() {
        if (evidenceImages == null || evidenceImages.isBlank()) {
            return List.of();
        }
        try {
            return JsonUtil.fromJson(evidenceImages, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    // 状态中文（小程序契约：机器值 status + 展示值 statusText 双输出）
    @JsonProperty("statusText")
    public String statusText() {
        return switch (status == null ? "" : status) {
            case "pending_review" -> "待审核";
            case "approved" -> "已通过";
            case "rejected" -> "已驳回";
            default -> "";
        };
    }
}
