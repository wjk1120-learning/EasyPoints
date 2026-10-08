package com.yidian.easypoints.rule.pojo.vo;

import lombok.Data;

import java.time.Instant;

// 员工端规则行（仅 published；后台发布后下次进入即拉新，无需发版）
@Data
public class RuleVo {

    private Long id;

    // 规则标题
    private String title;

    // 富文本 HTML 内容
    private String content;

    // 版本号
    private Integer version;

    // 最近发布/编辑时间
    private Instant updatedAt;
}
