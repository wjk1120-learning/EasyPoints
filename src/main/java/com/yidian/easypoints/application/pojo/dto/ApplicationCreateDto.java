package com.yidian.easypoints.application.pojo.dto;

import lombok.Data;

import java.util.List;

// 积分申请入参（幂等锁防双击产生重复 pending）
@Data
public class ApplicationCreateDto {

    // 申请分值（必填、正数）
    private Integer points;

    // 贡献描述（必填）
    private String description;

    // 佐证图片 URL 列表（选填 ≤9 张，url 来自 POST /miniapp/uploads）
    private List<String> evidenceImages;
}
