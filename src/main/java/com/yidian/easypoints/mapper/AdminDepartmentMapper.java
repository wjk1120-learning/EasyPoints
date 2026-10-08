package com.yidian.easypoints.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 管理员-部门管辖（admin_departments）Mapper：department_admin 辖内范围只读；super/hr 全局不依赖本表
@Mapper
public interface AdminDepartmentMapper {

    // 查询管理员辖内部门 ID 列表（RBAC 裁剪依据）
    List<Long> selectDepartmentIdsByAdminId(@Param("adminId") Long adminId);
}
