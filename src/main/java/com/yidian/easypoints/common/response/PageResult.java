package com.yidian.easypoints.common.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

// 统一分页结构（结构恒定）：data 恒为 { total, rows }
// v3.0 取消"不传分页返回全量数组"怪癖：列表接口一律返回分页结构，全量场景由导出接口承接
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PageResult<T> {

    // 总条数
    private Long total;

    // 当前页数据
    private List<T> rows;

    // 构造分页结果
    public static <T> PageResult<T> of(long total, List<T> rows) {
        return new PageResult<>(total, rows);
    }
}
