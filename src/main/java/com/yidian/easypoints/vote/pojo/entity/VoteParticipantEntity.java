package com.yidian.easypoints.vote.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 投票参与人（vote_participants）：定向勾选范围，员工端所有投票接口的读裁剪依据（未勾选 → 404 投票不存在）
@Data
public class VoteParticipantEntity {

    // 投票 ID（联合主键）
    private Long voteId;

    // 员工 ID（联合主键）
    private Long employeeId;

    // 勾选时间
    private Instant createdAt;
}
