package com.yidian.easypoints.application.pojo.dto;

import lombok.Data;

// 积分申请审核入参
@Data
public class ApplicationReviewDto {

    // 审核结果（approved/rejected）
    private String status;

    // 审核备注（rejected 必填）
    private String remark;
}
