package com.yidian.easypoints.vote.pojo.entity;

import lombok.Data;

import java.time.Instant;

// 投票定义（votes）：状态为派生值不落列（未开始/进行中/已结束，按 start_at/end_at/closed_at 计算）
// Vote 模块不触碰积分台账：结果仅参考，不自动产生积分、不自动完成审核
@Data
public class VoteEntity {

    private Long id;

    // 投票标题
    private String title;

    // 投票描述/背景说明
    private String description;

    // 投票类型（single=单选 / multiple=多选，创建时选定不可改）
    private String voteType;

    // 关联业务类型（选填：task_claim / point_application）
    private String bizType;

    // 关联业务工单 ID（选填；标注本次投票针对的评审对象）
    private Long bizId;

    // 开始时间
    private Instant startAt;

    // 截止时间（到期自动结束）
    private Instant endAt;

    // 手动关闭时间（管理员提前关闭；非空即关闭）
    private Instant closedAt;

    // 到点通知标记（VoteNotifyTask 推送邀请后回填，防重复推送）
    private Instant notifiedAt;

    // 创建管理员（审计快照，不建外键）
    private Long createdBy;

    private Instant createdAt;

    private Instant updatedAt;
}
