package com.yidian.easypoints.system.service;

import com.yidian.easypoints.system.pojo.vo.OpLogVo;
import com.yidian.easypoints.common.response.PageResult;

// 操作日志查询：分页 + 行内富化（actionText/actorText/businessSummary/traceId/resultText）
public interface OperationLogQueryService {

    // 日志分页（action/actorId 可选筛选，id 倒序=创建倒序）
    PageResult<OpLogVo> page(String action, String actorId, Integer page, Integer pageSize);
}
