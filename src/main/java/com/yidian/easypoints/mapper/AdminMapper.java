package com.yidian.easypoints.mapper;

import com.yidian.easypoints.auth.pojo.entity.AdminEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 管理员（admins）Mapper：登录与身份解析只读
@Mapper
public interface AdminMapper {

    // 按用户名查询管理员（登录）
    AdminEntity selectByUsername(@Param("username") String username);

    // 按主键查询管理员（令牌身份回查）
    AdminEntity selectById(@Param("id") Long id);

    // 按主键批量查询管理员（日志富化用）
    List<AdminEntity> selectByIds(@Param("ids") List<Long> ids);
}
