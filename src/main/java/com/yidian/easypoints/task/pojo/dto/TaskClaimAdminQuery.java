package com.yidian.easypoints.task.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 管理端任务领取分页/导出查询条件（status/employeeId/时间开区间 (after,before) + 部门裁剪）
@Data
public class TaskClaimAdminQuery {

    // 领取状态筛选（claimed/submitted/approved/rejected；待办口径 submitted）
    private String status;

    // 员工 ID 精确筛选
    private Long employeeId;

    // 创建时间下界（过滤 created_at >；角标增量口径）
    private Instant createdAfter;

    // 创建时间上界（过滤 created_at <；导出/列表时间范围口径）
    private Instant createdBefore;

    // 辖内部门集合（department_admin 裁剪；super/hr 传 null 不裁剪）
    private List<Long> deptIds;

    // 分页偏移（已规范化）
    private int offset;

    // 每页条数（已规范化）
    private int size;
}
