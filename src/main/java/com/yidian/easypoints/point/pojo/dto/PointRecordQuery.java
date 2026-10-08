package com.yidian.easypoints.point.pojo.dto;

import lombok.Data;

import java.time.Instant;

// 员工积分明细查询条件（month 可选；category 映射为 direction/manualOnly）
@Data
public class PointRecordQuery {

    // 员工 ID（本人明细）
    private Long employeeId;

    // 月份区间起（含），month=YYYY-MM 解析为当月 1 日 0 点 UTC；null=不限
    private Instant monthStart;

    // 月份区间止（不含，次月 1 日）；null=不限
    private Instant monthEnd;

    // 方向筛选（1=增加 points_delta>0 / -1=减少 / null=全部；兼容旧参 pointsDirection）
    private Integer direction;

    // 仅人工奖惩（source_type='manual_adjustment'，需求 4.4 筛选）
    private boolean manualOnly;
}
