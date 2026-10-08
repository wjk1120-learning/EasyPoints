package com.yidian.easypoints.common.util;

// 分页参数工具：v3.0 分页规范——page 默认 1（非正数回退 1）、pageSize 默认 50 上限 200（超出钳制、向下取整）
// 工具类禁止实例化
public final class PageUtil {

    // pageSize 默认值
    private static final int DEFAULT_PAGE_SIZE = 50;

    // pageSize 上限
    private static final int MAX_PAGE_SIZE = 200;

    private PageUtil() {}

    // 规范化后的分页窗口（page 从 1 起，offset 供 SQL LIMIT 使用）
    public record PageWindow(int page, int pageSize, int offset) {}

    // 规范化分页参数（null/非正数回退默认；pageSize 超 200 钳制为 200）
    public static PageWindow normalize(Integer page, Integer pageSize) {
        int p = (page == null || page < 1) ? 1 : page;
        int size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        return new PageWindow(p, size, (p - 1) * size);
    }
}
