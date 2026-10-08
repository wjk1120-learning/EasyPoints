package com.yidian.easypoints.appeal.pojo.dto;

import lombok.Data;

// 申诉审核入参（两阶段）
@Data
public class AppealReviewDto {

    // 审核结果（approved/rejected）
    private String status;

    // 审核阶段（department=部门初审 / hr=人事复审）
    private String stage;

    // 处理备注（必填）
    private String resultRemark;
}
