package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 任务领取导出行（员工、任务、奖励积分、状态、审核备注、提交时间）
@Data
@ColumnWidth(20)
public class TaskClaimExportRow {

    // 员工
    @ExcelProperty("员工")
    private String employeeName;

    // 任务
    @ExcelProperty("任务")
    private String taskName;

    // 奖励积分
    @ExcelProperty("奖励积分")
    private Integer rewardPoints;

    // 状态（中文）
    @ExcelProperty("状态")
    private String status;

    // 审核备注
    @ExcelProperty("审核备注")
    private String reviewRemark;

    // 提交时间（ISO-Z；未提交为空）
    @ExcelProperty("提交时间")
    private String submittedAt;
}
