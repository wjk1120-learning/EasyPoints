package com.yidian.easypoints.appeal.controller;

import com.yidian.easypoints.appeal.pojo.dto.AppealReviewDto;
import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.appeal.pojo.vo.AppealVo;
import com.yidian.easypoints.appeal.service.AppealService;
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

// 管理端申诉：列表 + 一级审核（文档契约三态；部门管理员仅辖内）
@RestController
@RequestMapping("/admin/appeals")
@RequiredArgsConstructor
public class AdminAppealController {

    private final AppealService appealService;

    // 申诉分页（status/employeeId/createdAfter；行内含员工名与目标详情）
    @GetMapping
    public BaseResult<PageResult<AppealVo>> page(@CurrentAdmin AdminIdentity admin,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) Long employeeId,
                                                 @RequestParam(required = false) String createdAfter,
                                                 @RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(appealService.adminPage(admin, status, employeeId,
                parseInstant(createdAfter), page, pageSize));
    }

    // 一级审核（{status: approved|rejected, resultRemark 必填}；通过且目标为扣分流水自动补分；写日志与通知）
    @PostMapping("/{id}/review")
    public BaseResult<AppealEntity> review(@CurrentAdmin AdminIdentity admin, @PathVariable long id,
                                           @RequestBody AppealReviewDto dto) {
        return BaseResult.success(appealService.review(admin, id, dto));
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
