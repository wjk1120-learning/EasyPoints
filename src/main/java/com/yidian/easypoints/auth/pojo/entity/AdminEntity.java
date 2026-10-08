package com.yidian.easypoints.auth.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 管理员（admins）：三级 RBAC（super_admin/hr_admin/department_admin）
@Data
public class AdminEntity {

    private Long id;

    // 登录名（唯一）
    private String username;

    // BCrypt 哈希（$2a$10$...，常量时间比较）
    private String passwordHash;

    // 展示姓名
    private String name;

    // 角色（super_admin=全局 / hr_admin=全局 / department_admin=仅 admin_departments 范围）
    private String role;

    private Instant createdAt;
}
