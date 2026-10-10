package com.yidian.easypoints.vote.pojo.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.yidian.easypoints.common.util.TimeUtil;
import lombok.Data;

import java.time.Instant;

// 投票定义（votes）：状态为派生值不落列（未开始/进行中/已结束，按 start_at/end_at/closed_at 计算）
// Vote 模块不触碰积分台账：结果仅参考，不自动产生积分、不自动完成审核
// JSON 输出附管理端文档契约字段：relatedType/relatedId/relatedLabel/startTime/endTime/closed
@Data
public class VoteEntity {

    private Long id;

    // 投票标题
    private String title;

    // 投票描述/背景说明
    private String description;

    // 投票类型（single=单选 / multiple=多选，创建时选定不可改）
    private String voteType;

    // 关联业务类型（选填：task_claim / point_application）；输出映射为文档 relatedType（task/application/空）
    @JsonIgnore
    private String bizType;

    // 关联业务工单 ID（选填；标注本次投票针对的评审对象）
    @JsonIgnore
    private Long bizId;

    // 开始时间
    @JsonIgnore
    private Instant startAt;

    // 截止时间（到期自动结束）
    @JsonIgnore
    private Instant endAt;

    // 手动关闭时间（管理员提前关闭；非空即关闭）
    @JsonIgnore
    private Instant closedAt;

    // 到点通知标记（VoteNotifyTask 推送邀请后回填，防重复推送）
    @JsonIgnore
    private Instant notifiedAt;

    // 创建管理员（审计快照，不建外键）
    private Long createdBy;

    private Instant createdAt;

    private Instant updatedAt;

    // 关联业务类型（文档契约：""=普通调研 / task=任务记录 / application=积分申请）
    @JsonProperty("relatedType")
    public String relatedType() {
        if (bizType == null || bizType.isBlank()) {
            return "";
        }
        return "task_claim".equals(bizType) ? "task" : "point_application".equals(bizType) ? "application" : bizType;
    }

    // 关联业务 ID（文档契约字段）
    @JsonProperty("relatedId")
    public Long relatedId() {
        return bizId;
    }

    // 关联业务标签（文档契约可选字段；当前无快照，恒 null）
    @JsonProperty("relatedLabel")
    public String relatedLabel() {
        return null;
    }

    // 开始时间（文档契约：yyyy-MM-dd HH:mm）
    @JsonProperty("startTime")
    public String startTime() {
        return TimeUtil.formatMinute(startAt);
    }

    // 截止时间（文档契约：yyyy-MM-dd HH:mm）
    @JsonProperty("endTime")
    public String endTime() {
        return TimeUtil.formatMinute(endAt);
    }

    // 是否已手动关闭（文档契约布尔口径；到期结束不置位，由派生状态表达）
    @JsonProperty("closed")
    public boolean closed() {
        return closedAt != null;
    }
}
