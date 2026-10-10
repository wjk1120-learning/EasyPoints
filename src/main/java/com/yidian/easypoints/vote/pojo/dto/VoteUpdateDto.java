package com.yidian.easypoints.vote.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 投票编辑入参（仅派生状态=未开始可编辑；voteType 不可改——入参不含该字段即契约约束）
// 文档契约入参：options 可传纯字符串数组；startTime/endTime 为文档字段名
@Data
public class VoteUpdateDto {

    // 投票标题
    private String title;

    // 投票描述
    private String description;

    // 兼容入参：开始时间
    private Instant startAt;

    // 兼容入参：截止时间
    private Instant endAt;

    // 开始时间（文档契约：yyyy-MM-dd HH:mm）
    private Instant startTime;

    // 截止时间（文档契约：yyyy-MM-dd HH:mm）
    private Instant endTime;

    // 选项列表（增删改排序——vote_options 物理 DELETE 的全库唯一业务例外，仅此场景；纯字符串或对象）
    private List<Object> options;

    // 参与人员工 ID 列表（可增减）
    private List<Long> participantIds;

    // 归一化选项（String→content；Map→content/text + sort）
    public List<VoteCreateDto.Option> normalizedOptions() {
        if (options == null) {
            return null;
        }
        List<VoteCreateDto.Option> result = new ArrayList<>(options.size());
        for (Object raw : options) {
            VoteCreateDto.Option option = new VoteCreateDto.Option();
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
}
