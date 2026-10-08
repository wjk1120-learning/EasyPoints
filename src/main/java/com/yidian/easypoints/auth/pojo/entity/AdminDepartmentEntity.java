package com.yidian.easypoints.auth.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 管理员-部门管辖范围（admin_departments）：department_admin 读写裁剪依据；super/hr 全局不依赖本表
@Data
public class AdminDepartmentEntity {

    // 管理员 ID（联合主键）
    private Long adminId;

    // 部门 ID（联合主键）
    private Long departmentId;

    private Instant createdAt;
}
