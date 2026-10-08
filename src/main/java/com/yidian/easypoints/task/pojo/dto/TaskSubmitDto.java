package com.yidian.easypoints.task.pojo.dto;

import lombok.Data;

import java.util.List;

// 任务成果提交入参
@Data
public class TaskSubmitDto {

    // 成果说明文字
    private String text;

    // 佐证图片 URL 列表（选填 ≤9 张，url 来自 POST /miniapp/uploads）
    private List<String> evidenceImages;
}
