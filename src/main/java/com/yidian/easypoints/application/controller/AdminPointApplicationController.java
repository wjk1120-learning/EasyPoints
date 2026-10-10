package com.yidian.easypoints.application.controller;

import com.yidian.easypoints.application.pojo.dto.ApplicationReviewDto;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.application.pojo.vo.ApplicationVo;
import com.yidian.easypoints.application.service.PointApplicationService;
import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.common.util.TimeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

// 管理端积分申请审核（部门裁剪；待办口径 pending_review；路由为管理端文档契约）
@RestController
@RequestMapping("/admin/applications")
@RequiredArgsConstructor
public class AdminPointApplicationController {

    private final PointApplicationService pointApplicationService;

    // 申请分页（status/employeeId/createdAfter）
    @GetMapping
    public BaseResult<PageResult<ApplicationVo>> page(@CurrentAdmin AdminIdentity admin,
                                                      @RequestParam(required = false) String status,
                                                      @RequestParam(required = false) Long employeeId,
                                                      @RequestParam(required = false) String createdAfter,
                                                      @RequestParam(required = false) Integer page,
                                                      @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(
                pointApplicationService.adminPage(admin, status, employeeId, parseInstant(createdAfter), page, pageSize));
    }

    // 审核（通过=双积分入账；驳回必填备注）
    @PostMapping("/{id}/review")
    public BaseResult<PointApplicationEntity> review(@CurrentAdmin AdminIdentity admin, @PathVariable long id,
                                                     @RequestBody ApplicationReviewDto dto) {
        return BaseResult.success(pointApplicationService.review(admin, id, dto));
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
