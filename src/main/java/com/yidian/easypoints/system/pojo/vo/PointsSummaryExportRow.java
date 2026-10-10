package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 全员积分汇总导出行（定稿口径：姓名、可用积分、累计积分——当前积分汇总，非流水）
@Data
@ColumnWidth(20)
public class PointsSummaryExportRow {

    // 姓名
    @ExcelProperty("姓名")
    private String name;

    // 可用积分（当前可兑换余额）
    @ExcelProperty("可用积分")
    private Integer pointsBalance;

    // 累计积分（终身累计荣誉分）
    @ExcelProperty("累计积分")
    private Integer cumulativePoints;
}
