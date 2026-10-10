package com.yidian.easypoints.system.pojo.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

// 兑换订单导出行（定稿口径：姓名、兑换商品、兑换时间）
@Data
@ColumnWidth(20)
public class OrderExportRow {

    // 姓名
    @ExcelProperty("姓名")
    private String employeeName;

    // 兑换商品
    @ExcelProperty("兑换商品")
    private String giftName;

    // 兑换时间（yyyy-MM-dd HH:mm:ss）
    @ExcelProperty("兑换时间")
    private String createdAt;
}
