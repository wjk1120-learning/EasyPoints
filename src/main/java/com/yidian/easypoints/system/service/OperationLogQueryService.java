package com.yidian.easypoints.system.service;

import com.yidian.easypoints.system.pojo.vo.OpLogVo;
import com.yidian.easypoints.common.response.PageResult;

import java.time.Instant;

// 操作日志查询：分页 + 行内富化（actionText/actorText/businessSummary/traceId/resultText）
public interface OperationLogQueryService {

    // 日志分页（action/actorId/创建时间开区间 (after,before) 可选筛选，id 倒序=创建倒序）
    PageResult<OpLogVo> page(String action, String actorId, Instant createdAfter, Instant createdBefore,
                             Integer page, Integer pageSize);
}
