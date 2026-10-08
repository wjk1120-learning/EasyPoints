package com.yidian.easypoints.vote.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 投票创建入参（选项完全自定义；单选/多选创建时选定；参与人定向勾选）
@Data
public class VoteCreateDto {

    // 投票标题（必填）
    private String title;

    // 投票描述/背景说明（选填）
    private String description;

    // 投票类型（single/multiple，创建后不可改）
    private String voteType;

    // 关联业务类型（选填：task_claim/point_application）
    private String bizType;

    // 关联业务工单 ID（选填）
    private Long bizId;

    // 开始时间（必填）
    private Instant startAt;

    // 截止时间（必填，须晚于开始时间）
    private Instant endAt;

    // 选项列表（≥2 条）
    private List<Option> options;

    // 参与人员工 ID 列表（≥1 人，未勾选不可见）
    private List<Long> participantIds;

    // 选项
    @Data
    public static class Option {

        // 选项文本（任意内容：分值/描述等）
        private String content;

        // 显示顺序
        private Integer sort;
    }
}
