package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 积分流水导出行（表头顺序固定：员工、部门、可用积分变动、累计积分变动、类型、操作人、时间、备注、来源类型、来源ID、冲正原流水ID）
// 列口径：术语定稿「可用积分/累计积分」（PRD 3.1，2026-10-10 前端反馈③确认保留部门/来源等扩展列，多列不碍事）
@Data
@ColumnWidth(20)
public class PointRecordExportRow {

    // 员工
    @ExcelProperty("员工")
    private String employeeName;

    // 部门
    @ExcelProperty("部门")
    private String departmentName;

    // 可用积分变动
    @ExcelProperty("可用积分变动")
    private Integer pointsDelta;

    // 累计积分变动
    @ExcelProperty("累计积分变动")
    private Integer cumulativePointsDelta;

    // 类型
    @ExcelProperty("类型")
    private String type;

    // 操作人
    @ExcelProperty("操作人")
    private String operatorName;

    // 时间（yyyy-MM-dd HH:mm:ss）
    @ExcelProperty("时间")
    private String occurredAt;

    // 备注
    @ExcelProperty("备注")
    private String remark;

    // 来源类型
    @ExcelProperty("来源类型")
    private String sourceType;

    // 来源 ID
    @ExcelProperty("来源ID")
    private String sourceId;

    // 冲正原流水 ID
    @ExcelProperty("冲正原流水ID")
    private String reversalOfId;
}
