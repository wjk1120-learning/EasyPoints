package com.yidian.easypoints.mall.pojo.entity;

import com.yidian.easypoints.common.util.JsonUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 订单实体 JSON 契约单测：审核备注对外字段名为 remark（管理端文档契约），数据库列名不受影响
class OrderEntityJsonTest {

    @Test
    void reviewRemark_shouldSerializeAsRemark() {
        OrderEntity order = new OrderEntity();
        order.setId(1L);
        order.setReviewRemark("礼品损坏，驳回");
        String json = JsonUtil.toJson(order);
        assertTrue(json.contains("\"remark\":\"礼品损坏，驳回\""));
        assertFalse(json.contains("reviewRemark"));
    }
}
