package com.yidian.easypoints.application.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 管理端积分申请分页查询条件（status/employeeId/createdAfter + 部门裁剪）
@Data
public class ApplicationAdminQuery {

    // 申请状态筛选（pending/approved/rejected；待办口径 pending）
    private String status;

    // 员工 ID 精确筛选
    private Long employeeId;

    // 创建时间下界（过滤 created_at >；角标增量口径）
    private Instant createdAfter;

    // 辖内部门集合（department_admin 裁剪；super/hr 传 null 不裁剪）
    private List<Long> deptIds;

    // 分页偏移（已规范化）
    private int offset;

    // 每页条数（已规范化）
    private int size;
}
