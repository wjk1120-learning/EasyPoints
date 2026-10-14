package com.yidian.easypoints.common.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// 分页参数规范化单测（v3.0 分页契约：page 默认 1、pageSize 默认 50 上限 200）
class PageUtilTest {

    @Test
    void normalize_shouldApplyDefaults() {
        // 缺省/非正数回退默认值
        PageUtil.PageWindow w1 = PageUtil.normalize(null, null);
        assertEquals(1, w1.page());
        assertEquals(50, w1.pageSize());
        assertEquals(0, w1.offset());
        PageUtil.PageWindow w2 = PageUtil.normalize(0, -5);
        assertEquals(1, w2.page());
        assertEquals(50, w2.pageSize());
    }

    @Test
    void normalize_shouldClampPageSizeTo200() {
        // 超出钳制为 200
        PageUtil.PageWindow w = PageUtil.normalize(3, 500);
        assertEquals(200, w.pageSize());
        assertEquals(400, w.offset());
        // 正常值直通
        assertEquals(20, PageUtil.normalize(2, 20).pageSize());
        assertEquals(20, PageUtil.normalize(2, 20).offset());
    }
}
