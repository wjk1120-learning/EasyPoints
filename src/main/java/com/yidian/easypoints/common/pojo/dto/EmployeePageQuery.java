package com.yidian.easypoints.common.pojo.dto;

import lombok.Data;

import java.util.List;

// 员工分页查询条件（管理端列表：keyword 姓名/部门/状态筛选 + 部门管理员辖内裁剪）
@Data
public class EmployeePageQuery {

    // 姓名模糊（LIKE）
    private String keyword;

    // 直属部门精确筛选
    private Long departmentId;

    // 在职状态（active/inactive）
    private String status;

    // 辖内部门集合（department_admin 裁剪用；super/hr 传 null 不裁剪）
    private List<Long> deptIds;

    // 分页偏移（已规范化；size 为 null 时全量不生效）
    private Integer offset;

    // 每页条数（已规范化；null=全量，小表专用口径）
    private Integer size;
}
