package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.vo.OpLogVo;
import com.yidian.easypoints.system.service.OperationLogQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 管理端操作日志（append-only 只读；action/actorId 筛选）
@RestController
@RequestMapping("/admin/operation-logs")
@RequiredArgsConstructor
public class AdminOperationLogController {

    private final OperationLogQueryService operationLogQueryService;

    // 日志分页（行内富化：actionText/actorText/businessSummary/traceId）
    @GetMapping
    public BaseResult<PageResult<OpLogVo>> page(@RequestParam(required = false) String action,
                                                @RequestParam(required = false) String actorId,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(operationLogQueryService.page(action, actorId, page, pageSize));
    }
}
