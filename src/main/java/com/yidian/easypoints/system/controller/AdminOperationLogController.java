package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.system.pojo.vo.OpLogVo;
import com.yidian.easypoints.system.service.OperationLogQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

// 管理端操作日志（append-only 只读；action/actorId/时间范围筛选）
@RestController
@RequestMapping("/admin/operation-logs")
@RequiredArgsConstructor
public class AdminOperationLogController {

    private final OperationLogQueryService operationLogQueryService;

    // 日志分页（行内富化：actionText/actorText/businessSummary/targetLabel/remark/traceId；
    // type 六类分类 points/review/appeal/gift_task/vote/system；startTime/endTime 为文档契约参数（createdAfter/Before 兼容））
    @GetMapping
    public BaseResult<PageResult<OpLogVo>> page(@RequestParam(required = false) String action,
                                                @RequestParam(required = false) String actorId,
                                                @RequestParam(required = false) String type,
                                                @RequestParam(required = false) String startTime,
                                                @RequestParam(required = false) String endTime,
                                                @RequestParam(required = false) String createdAfter,
                                                @RequestParam(required = false) String createdBefore,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer pageSize) {
        String after = startTime != null && !startTime.isBlank() ? startTime : createdAfter;
        String before = endTime != null && !endTime.isBlank() ? endTime : createdBefore;
        return BaseResult.success(operationLogQueryService.page(action, actorId, type,
                parseInstant(after), parseInstant(before), page, pageSize));
    }

    // 时间参数解析（ISO-Z 或 yyyy-MM-dd HH:mm[:ss]；空串放行；非法值 400 而非 500）
    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return TimeUtil.parseInstant(value);
        } catch (Exception e) {
            throw BusinessException.badRequest("参数格式不合法");
        }
    }
}
