package com.yidian.easypoints.vote.pojo.vo;

import lombok.Data;

import java.time.Instant;

// 投票列表行（管理端/员工端共用）：参与数与提交数为 SQL 子查询聚合，submittedByMe 为 EXISTS 派生
@Data
public class VoteListItemVo {

    private Long id;

    // 投票标题
    private String title;

    // 投票描述/背景说明
    private String description;

    // 投票类型（single/multiple）
    private String voteType;

    // 关联业务类型（task_claim/point_application，可空）
    private String bizType;

    // 关联业务工单 ID（可空）
    private Long bizId;

    // 开始时间
    private Instant startAt;

    // 截止时间
    private Instant endAt;

    // 手动关闭时间（非空即已关闭）
    private Instant closedAt;

    // 参与人总数（SQL 子查询 COUNT）
    private long participantCount;

    // 已提交人数（SQL 子查询 COUNT）
    private long submittedCount;

    // 创建管理员
    private Long createdBy;

    private Instant createdAt;

    // 本人是否已提交（员工端 EXISTS 派生；管理端恒 false）
    private boolean submittedByMe;
}
