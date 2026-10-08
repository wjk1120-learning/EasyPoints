package com.yidian.easypoints.vote.pojo.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;

// 投票编辑入参（仅派生状态=未开始可编辑；voteType 不可改——入参不含该字段即契约约束）
@Data
public class VoteUpdateDto {

    // 投票标题
    private String title;

    // 投票描述
    private String description;

    // 开始时间
    private Instant startAt;

    // 截止时间
    private Instant endAt;

    // 选项列表（增删改排序——vote_options 物理 DELETE 的全库唯一业务例外，仅此场景）
    private List<VoteCreateDto.Option> options;

    // 参与人员工 ID 列表（可增减）
    private List<Long> participantIds;
}
