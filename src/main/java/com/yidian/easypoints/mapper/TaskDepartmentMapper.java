package com.yidian.easypoints.mapper;

import com.yidian.easypoints.task.pojo.entity.TaskDepartmentEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 任务部门范围（task_departments）Mapper：任务领取范围（空=全员开放；范围外可见但不可领）
@Mapper
public interface TaskDepartmentMapper {

    // 批量新增任务部门范围（创建/编辑时整体重建）
    int insertBatch(@Param("list") List<TaskDepartmentEntity> list);

    // 删除任务全部部门范围（编辑时整体重建）
    int deleteByTaskId(@Param("taskId") Long taskId);

    // 查询任务的部门范围 ID 列表（详情回显 / 领取范围校验）
    List<Long> selectDeptIdsByTaskId(@Param("taskId") Long taskId);

    // 批量查询多个任务的部门范围行（员工端大厅 claimable 组装）
    List<TaskDepartmentEntity> selectByTaskIds(@Param("taskIds") List<Long> taskIds);
}
