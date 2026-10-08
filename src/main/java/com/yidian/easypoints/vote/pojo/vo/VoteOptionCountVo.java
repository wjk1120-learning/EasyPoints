package com.yidian.easypoints.vote.pojo.vo;

import lombok.Data;

// 投票选项计数行（JSON_TABLE 展开提交的 option_ids 后 GROUP BY，统计口径在 SQL 完成）
@Data
public class VoteOptionCountVo {

    // 选项 ID
    private Long optionId;

    // 该选项被选择次数
    private long count;
}
