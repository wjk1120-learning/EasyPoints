package com.yidian.easypoints.mapper;

import com.yidian.easypoints.common.pojo.entity.DepartmentEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

// 部门（departments）Mapper
@Mapper
public interface DepartmentMapper {

    // 按主键查询部门
    DepartmentEntity selectById(@Param("id") Long id);

    // 按主键批量查询部门（列表展示名称富化用）
    List<DepartmentEntity> selectByIds(@Param("ids") Collection<Long> ids);

    // 返回集合中真实存在的部门 ID 子集（通讯录同步前校验 departmentId 是否存在）
    List<Long> selectExistingIds(@Param("ids") Collection<Long> ids);

    // 按企微部门 ID 查询部门（拉取通讯录 upsert 定位）
    DepartmentEntity selectByWecomDepartmentId(@Param("wecomDepartmentId") Long wecomDepartmentId);

    // 新增部门（拉取通讯录插入分支；parent 可为 NULL 先落库再挂父）
    int insertDepartment(DepartmentEntity department);

    // 更新部门名称与上级（拉取通讯录更新分支）
    int updateContact(@Param("id") Long id, @Param("name") String name, @Param("parentId") Long parentId);
}
