package com.yidian.easypoints.vote.pojo.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.Instant;
import java.util.List;

// 投票统计（SQL 聚合完成口径：参与率/选项占比/按人明细）
// JSON 输出字段名对齐管理端文档契约：totalParticipants/submittedCount/participationRate/optionStats[].text|votes/details[].selectedTexts
@Data
public class VoteStatisticsVo {

    // 应参与人数（vote_participants 计数）；输出字段名 totalParticipants
    @JsonProperty("totalParticipants")
    private long total;

    // 已参与人数（vote_submissions 计数）；输出字段名 submittedCount
    @JsonProperty("submittedCount")
    private long submitted;

    // 参与率（0-100 整数，文档契约口径）
    @JsonProperty("participationRate")
    private long rate;

    // 选项统计；输出字段名 optionStats
    @JsonProperty("optionStats")
    private List<OptionStat> options;

    // 按人明细
    private List<Detail> details;

    // 选项统计项
    @Data
    public static class OptionStat {

        // 选项 ID
        private Long optionId;

        // 选项文本；输出字段名 text
        @JsonProperty("text")
        private String content;

        // 被选择次数；输出字段名 votes
        @JsonProperty("votes")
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

        // 所选选项 ID 数组（内部口径；输出隐藏）
        @JsonIgnore
        private List<Long> optionIds;

        // 所选选项文本数组（文档契约字段；服务层回填）
        private List<String> selectedTexts;

        // 提交时间
        private Instant submittedAt;
    }
}
