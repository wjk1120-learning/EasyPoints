package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 兑换订单导出行（员工、礼品、积分、状态、审核备注、创建时间）
@Data
@ColumnWidth(20)
public class OrderExportRow {

    // 员工
    @ExcelProperty("员工")
    private String employeeName;

    // 礼品
    @ExcelProperty("礼品")
    private String giftName;

    // 积分
    @ExcelProperty("积分")
    private Integer pointsCost;

    // 状态（中文）
    @ExcelProperty("状态")
    private String status;

    // 审核备注
    @ExcelProperty("审核备注")
    private String reviewRemark;

    // 创建时间（ISO-Z）
    @ExcelProperty("创建时间")
    private String createdAt;
}
