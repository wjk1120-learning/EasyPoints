package com.yidian.easypoints.notification.pojo.vo;

import lombok.Data;

// outbox 消息类型计数行（meta 接口的 types 聚合，GROUP BY 在 SQL 完成）
@Data
public class OutboxTypeCountVo {

    // 消息类型
    private String type;

    // 该类型当前条数
    private long count;
}
