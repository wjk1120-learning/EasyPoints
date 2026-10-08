package com.yidian.easypoints.vote.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 投票选项（vote_options）：≥2 条由应用层校验；增删改排序仅限投票未开始（全库唯一物理 DELETE 业务例外）
@Data
public class VoteOptionEntity {

    private Long id;

    // 投票 ID（关联 votes.id）
    private Long voteId;

    // 选项文本（任意内容：分值/描述等，如 A、100 分）
    private String content;

    // 显示顺序
    private Integer sort;

    private Instant createdAt;
}
