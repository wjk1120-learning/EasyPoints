package com.yidian.easypoints.mapper;

import com.yidian.easypoints.rule.pojo.entity.PointRuleEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 规则中心（point_rules）Mapper
@Mapper
public interface PointRuleMapper {

    // 新增规则（主键回填；version 起始 1）
    int insert(PointRuleEntity entity);

    // 修改规则（动态更新非空传入字段；version 递增由服务层计算后传入）
    int update(PointRuleEntity entity);

    // 修改规则状态（draft/published；publish 不递增 version）
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    // 按主键查询规则
    PointRuleEntity selectById(@Param("id") Long id);

    // 查询全部规则（管理端含 draft，更新时间倒序）
    List<PointRuleEntity> selectAll();

    // 查询已发布规则（员工端仅 published，更新时间倒序）
    List<PointRuleEntity> selectPublished();
}
