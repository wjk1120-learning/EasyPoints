package com.yidian.easypoints.point.pojo.dto;

import lombok.Data;

import java.util.List;

// 月度批量录分入参（统一备注 + 单人覆盖；任一条备注皆空整体 400）
@Data
public class MonthlyBatchDto {

    // 归属月份（YYYY-MM，写入流水 source_id）
    private String month;

    // 统一批注（单人备注缺省时使用）
    private String batchRemark;

    // 逐人明细
    private List<Item> items;

    // 单人明细
    @Data
    public static class Item {

        // 员工 ID
        private Long employeeId;

        // 积分变动（±N，双维度同动）
        private Integer pointsDelta;

        // 单人备注（优先于统一批注）
        private String remark;
    }
}
