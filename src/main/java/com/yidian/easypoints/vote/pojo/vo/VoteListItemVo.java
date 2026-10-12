package com.yidian.easypoints.vote.pojo.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.yidian.easypoints.common.util.TimeUtil;
import lombok.Data;

import java.time.Instant;
import java.util.List;

// 投票列表行（管理端/员工端共用）：参与数与提交数为 SQL 子查询聚合，submittedByMe 为 EXISTS 派生
// JSON 输出附管理端文档契约字段：relatedType/relatedId/relatedLabel/startTime/endTime/closed/status/options/participantNames
@Data
public class VoteListItemVo {

    private Long id;

    // 投票标题
    private String title;

    // 投票描述/背景说明
    private String description;

    // 投票类型（single/multiple）
    private String voteType;

    // 关联业务类型（task_claim/point_application，可空）；输出映射为文档 relatedType
    @JsonIgnore
    private String bizType;

    // 关联业务工单 ID（可空）
    @JsonIgnore
    private Long bizId;

    // 开始时间
    @JsonIgnore
    private Instant startAt;

    // 截止时间
    @JsonIgnore
    private Instant endAt;

    // 手动关闭时间（非空即已关闭）
    @JsonIgnore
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

    // 派生状态（文档契约：not_started/in_progress/ended；服务层计算回填）
    private String status;

    // 是否已截止（小程序契约字段：手动关闭或到期；服务层回填）
    private boolean expired;

    // 选项列表（文档契约 {id, text}；服务层批量回填）
    private List<OptionItem> options;

    // 参与人 ID 列表（编辑投票回填选人框用；服务层批量回填）
    private List<Long> participantIds;

    // 参与人姓名列表（文档契约可选字段；服务层批量回填）
    private List<String> participantNames;

    // 关联业务标签（服务层回填友好文本，如「任务 #3 · 整理客户回访文档」；无关联为 null）
    private String relatedLabel;

    // 选项条目（文档契约字段名 text）
    @Data
    public static class OptionItem {

        private Long id;

        // 选项文本
        private String text;
    }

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

    // 是否已手动关闭（文档契约布尔口径）
    @JsonProperty("closed")
    public boolean closed() {
        return closedAt != null;
    }

    // 投票模式（小程序契约字段，=voteType：single/multiple）
    @JsonProperty("mode")
    public String mode() {
        return voteType;
    }

    // 本人是否已提交（小程序契约字段，=submittedByMe；员工端列表行有效）
    @JsonProperty("submitted")
    public boolean submitted() {
        return submittedByMe;
    }

    // 截止时间（小程序契约字段，yyyy-MM-dd HH:mm）
    @JsonProperty("deadline")
    public String deadline() {
        return TimeUtil.formatMinute(endAt);
    }
}
