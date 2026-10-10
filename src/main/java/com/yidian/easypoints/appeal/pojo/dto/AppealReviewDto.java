package com.yidian.easypoints.appeal.pojo.dto;

import lombok.Data;

// 申诉审核入参（管理端文档契约：一级审核）
@Data
public class AppealReviewDto {

    // 审核结果（approved/rejected）
    private String status;

    // 处理备注（必填）
    private String resultRemark;
}
