package com.yidian.easypoints.vote.pojo.vo;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 投票统计（SQL 聚合完成口径：参与率/选项占比/按人明细）
@Data
public class VoteStatisticsVo {

    // 应参与人数（vote_participants 计数）
    private long total;

    // 已参与人数（vote_submissions 计数）
    private long submitted;

    // 参与率（百分比，两位小数，如 66.67）
    private double rate;

    // 选项统计
    private List<OptionStat> options;

    // 按人明细
    private List<Detail> details;

    // 选项统计项
    @Data
    public static class OptionStat {

        // 选项 ID
        private Long optionId;

        // 选项文本
        private String content;

        // 被选择次数
        private long count;

        // 占比（已参与人数为分母的百分比，两位小数）
        private double percent;
    }

    // 按人明细项
    @Data
    public static class Detail {

        // 员工 ID
        private Long employeeId;

        // 员工姓名
        private String employeeName;

        // 所选选项 ID 数组
        private List<Long> optionIds;

        // 提交时间
        private Instant submittedAt;
    }
}
