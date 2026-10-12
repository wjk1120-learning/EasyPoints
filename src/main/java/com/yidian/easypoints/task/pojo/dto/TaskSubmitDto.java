package com.yidian.easypoints.task.pojo.dto;

import lombok.Data;

import java.util.List;

// 任务成果提交入参（小程序契约字段 content；text 为兼容入参，content 优先）
@Data
public class TaskSubmitDto {

    // 成果说明文字（小程序契约字段名）
    private String content;

    // 兼容入参：成果说明文字（content 缺省时使用）
    private String text;

    // 佐证图片 URL 列表（选填 ≤9 张，url 来自 POST /miniapp/uploads）
    private List<String> evidenceImages;

    // 有效成果说明（content 优先，其次 text）
    public String effectiveText() {
        return content != null && !content.isBlank() ? content : text;
    }
}
