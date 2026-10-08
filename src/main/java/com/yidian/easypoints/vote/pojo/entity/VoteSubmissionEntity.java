package com.yidian.easypoints.vote.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 投票提交（vote_submissions）：一人一票（uk）+ 双触发器禁改删——提交后不可修改、永久留存
@Data
public class VoteSubmissionEntity {

    private Long id;

    // 投票 ID（关联 votes.id）
    private Long voteId;

    // 员工 ID（关联 employees.id）
    private Long employeeId;

    // 所选选项 ID 数组 JSON 字符串（单选恒 1 个，多选 ≥1）
    private String optionIds;

    // 提交时间（统计明细展示）
    private Instant submittedAt;
}
