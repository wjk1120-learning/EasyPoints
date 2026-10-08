package com.yidian.easypoints.task.pojo.dto;

import lombok.Data;

// 任务领取审核入参
@Data
public class ClaimReviewDto {

    // 审核结果（approved/rejected）
    private String status;

    // 审核备注（rejected 必填）
    private String remark;
}
