package com.yidian.easypoints.mapper;

import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 任务（tasks）Mapper
@Mapper
public interface TaskMapper {

    // 新增任务（主键回填）
    int insert(TaskEntity entity);

    // 修改任务（动态更新非空传入字段；id/status 由专用方法管理）
    int update(TaskEntity entity);

    // 修改任务状态（draft/active/inactive/deleted 软删除）
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    // 按主键查询任务
    TaskEntity selectById(@Param("id") Long id);

    // 按主钥锁行查询任务（领取事务内限员校验前置：锁任务行串行化同任务领取）
    TaskEntity selectByIdForUpdate(@Param("id") Long id);

    // 按主键批量查询任务（员工端"我的任务"行组装用）
    List<TaskEntity> selectByIds(@Param("ids") List<Long> ids);

    // 分页查询管理端任务（含 deleted，创建倒序；status 可选）
    List<TaskEntity> selectPageAdmin(@Param("status") String status, @Param("offset") int offset,
                                     @Param("size") int size);

    // 统计管理端任务总数（同上条件）
    long countPageAdmin(@Param("status") String status);

    // 分页查询员工端可领取任务（status=active 且 now ∈ [valid_from, valid_until]，NULL 边界=不限，创建倒序）
    List<TaskEntity> selectActiveInWindow(@Param("now") Instant now, @Param("offset") int offset,
                                          @Param("size") int size);

    // 统计员工端可领取任务总数（同上条件）
    long countActiveInWindow(@Param("now") Instant now);

    // 统计上架任务总数（dashboard taskCount，全局口径）
    long countActive();
}
