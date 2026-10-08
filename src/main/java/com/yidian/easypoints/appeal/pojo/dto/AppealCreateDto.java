package com.yidian.easypoints.appeal.pojo.dto;

import lombok.Data;

import java.util.List;

// 申诉提交入参（v3.0 起仅收多态目标参数，不兼容旧参 pointRecordId）
@Data
public class AppealCreateDto {

    // 申诉目标类型（point_record/task_claim/order/point_application）
    private String targetType;

    // 申诉目标 ID（point_changed 消息 payload.pointRecordId 可直接作 targetId）
    private Long targetId;

    // 申诉理由（必填）
    private String reason;

    // 佐证图片 URL 列表（选填 ≤9 张，url 来自 POST /miniapp/uploads）
    private List<String> evidenceImages;
}
