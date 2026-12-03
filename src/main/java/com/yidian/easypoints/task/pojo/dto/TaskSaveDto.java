package com.yidian.easypoints.task.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 任务新建/编辑入参（管理端文档契约口径：deadline 截止日；validFrom/validUntil 为兼容入参）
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

    // 截止日（yyyy-MM-dd，文档契约入参；映射 validUntil=当日 23:59:59，优先于 validUntil）
    private String deadline;

    // 有效期起（NULL=立即生效；兼容入参）
    private Instant validFrom;

    // 有效期止（NULL=长期有效；兼容入参，deadline 非空时以 deadline 为准）
    private Instant validUntil;

    // 状态（published/unpublished；可空默认 unpublished）
    private String status;

    // 部门范围（可多选；空/缺省=全员可领；范围外员工可见但不可领）
    private List<Long> departmentIds;

    // 领取人数上限（可空=不限；非空须 ≥1；先到先得，驳回释放名额）
    private Integer maxClaimers;
}
