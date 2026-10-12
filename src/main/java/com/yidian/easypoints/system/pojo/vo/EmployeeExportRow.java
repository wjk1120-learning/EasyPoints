package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 员工导出行（姓名、部门、可用积分、累计积分、状态；术语定稿「可用/累计」口径）
@Data
@ColumnWidth(20)
public class EmployeeExportRow {

    // 姓名
    @ExcelProperty("姓名")
    private String name;

    // 部门
    @ExcelProperty("部门")
    private String departmentName;

    // 可用积分
    @ExcelProperty("可用积分")
    private Integer pointsBalance;

    // 累计积分
    @ExcelProperty("累计积分")
    private Integer cumulativePoints;

    // 状态（active=在职/inactive=离职）
    @ExcelProperty("状态")
    private String status;
}
