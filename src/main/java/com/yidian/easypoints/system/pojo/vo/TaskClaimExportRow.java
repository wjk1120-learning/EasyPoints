package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 任务审核记录导出行（定稿口径：任务领取人、状态、任务名称、任务成果）
@Data
@ColumnWidth(20)
public class TaskClaimExportRow {

    // 任务领取人（姓名）
    @ExcelProperty("任务领取人")
    private String employeeName;

    // 状态（进行中/待审核/已通过/已驳回）
    @ExcelProperty("状态")
    private String status;

    // 任务名称
    @ExcelProperty("任务名称")
    private String taskName;

    // 任务成果（提交的成果说明）
    @ExcelProperty("任务成果")
    private String submittedText;
}
