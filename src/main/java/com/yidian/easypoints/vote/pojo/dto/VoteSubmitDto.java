package com.yidian.easypoints.vote.pojo.dto;

import lombok.Data;

import java.util.List;

// 投票提交入参（一人一票，提交后不可修改）
@Data
public class VoteSubmitDto {

    // 所选选项 ID 列表（单选恰 1 项，多选 ≥1 项）
    private List<Long> optionIds;
}
