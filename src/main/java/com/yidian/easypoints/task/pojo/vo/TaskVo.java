package com.yidian.easypoints.task.pojo.vo;

import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

// 任务大厅行（claimedByMe 仅 GET /miniapp/tasks 返回：当前员工是否已领取）
@Data
@EqualsAndHashCode(callSuper = true)
public class TaskVo extends TaskEntity {

    // 当前员工是否已领取（查 task_claims，含已提交/已审核）
    private boolean claimedByMe;
}
