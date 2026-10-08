package com.yidian.easypoints.task.pojo.vo;

import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 任务领取视图对象（join tasks + employees 带出任务快照与员工名，含已下架/删除任务的历史）
@Data
@EqualsAndHashCode(callSuper = true)
public class TaskClaimVo extends TaskClaimEntity {

    // 员工姓名（join employees 带出）
    private String employeeName;

    // 任务名称快照（join tasks 带出）
    private String taskName;

    // 任务奖励积分快照（join tasks 带出）
    private Integer rewardPoints;
}
