package com.yidian.easypoints.task.pojo.dto;

import lombok.Data;

import java.time.Instant;

// 任务新建/编辑入参
@Data
public class TaskSaveDto {

    // 任务名称（必填）
    private String name;

    // 任务描述/简介
    private String description;

    // 奖励积分（必填、>0；审核通过后双积分同加）
    private Integer rewardPoints;

    // 完成要求
    private String requirement;

    // 有效期起（NULL=立即生效）
    private Instant validFrom;

    // 有效期止（NULL=长期有效）
    private Instant validUntil;

    // 状态（draft/active/inactive；可空默认 draft）
    private String status;
}
