package com.yidian.easypoints.notification.pojo.dto;

import lombok.Data;

import java.util.List;

// 管理端 outbox 分页查询条件（status/type/employeeId + 部门裁剪）
@Data
public class OutboxAdminQuery {

    // 派发状态筛选（pending/processing/mock_sent/failed）
    private String status;

    // 消息类型筛选（point_changed/order_status/...）
    private String type;

    // 员工 ID 精确筛选
    private Long employeeId;

    // 辖内部门集合（department_admin 裁剪；super/hr 传 null 不裁剪）
    private List<Long> deptIds;

    // 分页偏移（已规范化）
    private int offset;

    // 每页条数（已规范化）
    private int size;
}
