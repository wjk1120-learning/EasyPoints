package com.yidian.easypoints.point.pojo.dto;

import lombok.Data;

import java.time.Instant;

// 积分大厅分页查询条件（仅 source_type ∈ manual_adjustment/monthly_performance/reversal）
@Data
public class HallQuery {

    // 方向筛选（1=增加 / -1=减少 / null=全部）
    private Integer direction;

    // 月份区间起（含）；null=不限
    private Instant monthStart;

    // 月份区间止（不含）；null=不限
    private Instant monthEnd;

    // 关键字（备注/员工名模糊）
    private String keyword;

    // 分页偏移（已规范化）
    private int offset;

    // 每页条数（已规范化）
    private int size;
}
