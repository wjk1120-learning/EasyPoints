package com.yidian.easypoints.common.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 部门（departments）：层级仅展示，权限判定一律按员工直属 department_id
@Data
public class DepartmentEntity {

    private Long id;

    // 部门名称
    private String name;

    // 上级部门（NULL=顶级）；仅用于展示树，不参与权限计算
    private Long parentId;

    // 企微部门 ID（拉取通讯录的映射键；NULL=手工创建的部门）
    private Long wecomDepartmentId;

    private Instant createdAt;
}
