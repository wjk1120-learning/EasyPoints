package com.yidian.easypoints.vote.pojo.vo;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 投票详情（员工端）：标题/描述/关联业务说明/选项列表/单多选/截止时间/本人提交结果
@Data
public class VoteDetailVo {

    private Long id;

    // 投票标题
    private String title;

    // 投票描述
    private String description;

    // 关联业务类型（task_claim/point_application，可空）
    private String bizType;

    // 关联业务工单 ID（可空）
    private Long bizId;

    // 投票类型（single/multiple）
    private String voteType;

    // 开始时间
    private Instant startAt;

    // 截止时间
    private Instant endAt;

    // 手动关闭时间（非空即已关闭）
    private Instant closedAt;

    // 派生状态（pending/active/closed）
    private String status;

    // 本人是否已提交
    private boolean submittedByMe;

    // 本人提交的选项 ID（未提交为空）
    private List<Long> myOptionIds;

    // 本人提交时间（未提交为空）
    private Instant mySubmittedAt;

    // 选项列表
    private List<OptionItem> options;

    // 选项
    @Data
    public static class OptionItem {

        // 选项 ID
        private Long id;

        // 选项文本
        private String content;

        // 显示顺序
        private Integer sort;
    }
}
