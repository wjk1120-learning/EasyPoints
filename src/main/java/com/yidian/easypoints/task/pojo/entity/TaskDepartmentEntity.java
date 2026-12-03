package com.yidian.easypoints.task.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 任务部门范围（task_departments）：指定部门才可领取，空集=全员开放（范围外任务员工端可见但不可领）
// 创建/编辑时整体重建（全删全插），员工按直属 department_id 判定是否在范围内
@Data
public class TaskDepartmentEntity {

    // 任务 ID（联合主键）
    private Long taskId;

    // 部门 ID（联合主键）
    private Long departmentId;

    // 保存时间
    private Instant createdAt;
}
