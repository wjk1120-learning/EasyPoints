package com.yidian.easypoints.task.pojo.vo;

import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

// 管理端任务详情（编辑回显）：Task 行 + 部门范围（ID 与名称；空=全员可领）
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminTaskDetailVo extends TaskEntity {

    // 部门范围 ID 列表（空=全员可领；编辑时整体重建）
    private List<Long> departmentIds;

    // 部门范围名称列表（富化展示，顺序与 departmentIds 一致）
    private List<String> departmentNames;
}
