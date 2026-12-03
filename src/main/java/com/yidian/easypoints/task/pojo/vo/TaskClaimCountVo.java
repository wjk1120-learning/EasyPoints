package com.yidian.easypoints.task.pojo.vo;

import lombok.Data;

// 任务有效领取计数行（countActiveByTaskIds 查询行；占用名额口径=领取状态≠rejected，驳回自动释放）
@Data
public class TaskClaimCountVo {

    // 任务 ID
    private Long taskId;

    // 有效领取数（状态≠rejected）
    private Long claimedCount;
}
