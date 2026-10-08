package com.yidian.easypoints.point.pojo.vo;

import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 员工明细行（PointRecord + 月份归组键，供前端按月分组渲染）
@Data
@EqualsAndHashCode(callSuper = true)
public class PointRecordItemVo extends PointRecordEntity {

    // 归组月份（occurredAt 前 7 位 YYYY-MM，UTC 口径）
    private String month;
}
