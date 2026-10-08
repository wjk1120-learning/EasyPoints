package com.yidian.easypoints.notification.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.notification.service.OutboxService;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// 管理端 outbox 运维面板（查询/meta/单条重试/批量重试）
@RestController
@RequestMapping("/admin/outbox")
@RequiredArgsConstructor
public class AdminOutboxController {

    private final OutboxService outboxService;

    // outbox 分页（status/type/employeeId；辖内裁剪）
    @GetMapping
    public BaseResult<PageResult<MessageOutboxEntity>> page(@CurrentAdmin AdminIdentity admin,
                                                            @RequestParam(required = false) String status,
                                                            @RequestParam(required = false) String type,
                                                            @RequestParam(required = false) Long employeeId,
                                                            @RequestParam(required = false) Integer page,
                                                            @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(outboxService.adminPage(admin, status, type, employeeId, page, pageSize));
    }

    // outbox 元信息（types 计数 + worker 配置）
    @GetMapping("/meta")
    public BaseResult<Map<String, Object>> meta() {
        return BaseResult.success(outboxService.meta());
    }

    // 单条重试（仅辖内员工的消息）
    @PostMapping("/{id}/retry")
    public BaseResult<MessageOutboxEntity> retryOne(@CurrentAdmin AdminIdentity admin, @PathVariable long id) {
        return BaseResult.success(outboxService.retryOne(admin, id));
    }

    // 批量重试 failed（可选 type/employeeId 过滤；返回更新条数）
    @PostMapping("/retry-failed")
    public BaseResult<Map<String, Long>> retryFailed(@CurrentAdmin AdminIdentity admin,
                                                     @RequestBody(required = false) Map<String, Object> body) {
        String type = body == null || body.get("type") == null ? null : String.valueOf(body.get("type"));
        Long employeeId = null;
        if (body != null && body.get("employeeId") instanceof Number number) {
            employeeId = number.longValue();
        }
        return BaseResult.success(Map.of("count", outboxService.retryFailed(admin, type, employeeId)));
    }
}
