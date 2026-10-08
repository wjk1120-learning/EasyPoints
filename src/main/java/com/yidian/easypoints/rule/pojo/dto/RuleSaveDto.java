package com.yidian.easypoints.rule.pojo.dto;

import lombok.Data;

// 规则新建/编辑入参
@Data
public class RuleSaveDto {

    // 规则标题（必填）
    private String title;

    // 富文本 HTML 内容（必填）
    private String content;

    // 状态（draft/published；可空默认 draft）
    private String status;
}
