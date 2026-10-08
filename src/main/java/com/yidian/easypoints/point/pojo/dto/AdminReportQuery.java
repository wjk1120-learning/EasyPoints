package com.yidian.easypoints.point.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 管理端积分流水报表查询条件（部门裁剪 + 月份/员工筛选；xlsx 导出复用同条件不分页）
@Data
public class AdminReportQuery {

    // 月份区间起（含）；null=不限
    private Instant monthStart;

    // 月份区间止（不含）；null=不限
    private Instant monthEnd;

    // 员工 ID 精确筛选
    private Long employeeId;

    // 辖内部门集合（department_admin 裁剪；super/hr 传 null 不裁剪）
    private List<Long> deptIds;

    // 分页偏移（导出场景不使用）
    private int offset;

    // 每页条数（导出场景不使用）
    private int size;
}
