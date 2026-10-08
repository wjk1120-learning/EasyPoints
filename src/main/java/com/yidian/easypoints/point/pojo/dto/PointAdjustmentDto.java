package com.yidian.easypoints.point.pojo.dto;

import lombok.Data;

import java.util.List;

// 单笔奖惩入参
@Data
public class PointAdjustmentDto {

    // 员工 ID
    private Long employeeId;

    // 积分变动（非零；type=penalty 时输入正数也按负数计入）
    private Integer pointsDelta;

    // 类型（reward/penalty；可空，按正负推断）
    private String type;

    // 变动原因备注（必填）
    private String remark;
}
