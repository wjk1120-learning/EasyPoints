package com.yidian.easypoints.vote.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 投票创建入参（选项完全自定义；单选/多选创建时选定；参与人定向勾选）
// 文档契约入参：options 可传纯字符串数组；relatedType/relatedId/startTime/endTime 与内部字段二选一（文档字段优先于留空的内部字段）
@Data
public class VoteCreateDto {

    // 投票标题（必填）
    private String title;

    // 投票描述/背景说明（选填）
    private String description;

    // 投票类型（single/multiple，创建后不可改）
    private String voteType;

    // 关联业务类型（文档契约：""/task/application）
    private String relatedType;

    // 关联业务 ID（文档契约字段）
    private Long relatedId;

    // 兼容入参：关联业务类型（task_claim/point_application）
    private String bizType;

    // 兼容入参：关联业务工单 ID
    private Long bizId;

    // 兼容入参：开始时间
    private Instant startAt;

    // 兼容入参：截止时间
    private Instant endAt;

    // 开始时间（文档契约：yyyy-MM-dd HH:mm）
    private Instant startTime;

    // 截止时间（文档契约：yyyy-MM-dd HH:mm）
    private Instant endTime;

    // 选项列表（≥2 条；纯字符串或 {content, sort} / {text} 对象）
    private List<Object> options;

    // 参与人员工 ID 列表（≥1 人，未勾选不可见）
    private List<Long> participantIds;

    // 归一化选项（String→content；Map→content/text + sort）
    public List<Option> normalizedOptions() {
        if (options == null) {
            return null;
        }
        List<Option> result = new ArrayList<>(options.size());
        for (Object raw : options) {
            Option option = new Option();
            if (raw instanceof String text) {
                option.setContent(text);
            } else if (raw instanceof Map<?, ?> map) {
                Object content = map.get("content") != null ? map.get("content") : map.get("text");
                option.setContent(content == null ? null : String.valueOf(content));
                if (map.get("sort") instanceof Number number) {
                    option.setSort(number.intValue());
                }
            }
            result.add(option);
        }
        return result;
    }

    // 有效开始时间（文档 startTime 优先，其次兼容 startAt）
    public Instant effectiveStartAt() {
        return startTime != null ? startTime : startAt;
    }

    // 有效截止时间（文档 endTime 优先，其次兼容 endAt）
    public Instant effectiveEndAt() {
        return endTime != null ? endTime : endAt;
    }

    // 有效关联业务类型（文档 relatedType 映射内部口径；task→task_claim、application→point_application）
    public String effectiveBizType() {
        if (bizType != null && !bizType.isBlank()) {
            return bizType;
        }
        if (relatedType == null || relatedType.isBlank()) {
            return null;
        }
        return "task".equals(relatedType) ? "task_claim"
                : "application".equals(relatedType) ? "point_application" : relatedType;
    }

    // 有效关联业务 ID
    public Long effectiveBizId() {
        return bizId != null ? bizId : relatedId;
    }

    // 选项
    @Data
    public static class Option {

        // 选项文本（任意内容：分值/描述等）
        private String content;

        // 显示顺序
        private Integer sort;
    }
}
