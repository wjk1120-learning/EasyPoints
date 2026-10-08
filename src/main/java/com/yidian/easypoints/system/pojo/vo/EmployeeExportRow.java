package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 员工导出行（姓名、部门、实时积分、实际积分、状态）
@Data
@ColumnWidth(20)
public class EmployeeExportRow {

    // 姓名
    @ExcelProperty("姓名")
    private String name;

    // 部门
    @ExcelProperty("部门")
    private String departmentName;

    // 实时积分
    @ExcelProperty("实时积分")
    private Integer pointsBalance;

    // 实际积分
    @ExcelProperty("实际积分")
    private Integer cumulativePoints;

    // 状态（active=在职/inactive=离职）
    @ExcelProperty("状态")
    private String status;
}
