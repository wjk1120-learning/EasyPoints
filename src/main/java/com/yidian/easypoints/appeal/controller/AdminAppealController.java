package com.yidian.easypoints.appeal.controller;

import com.yidian.easypoints.appeal.pojo.dto.AppealReviewDto;
import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.appeal.pojo.vo.AppealVo;
import com.yidian.easypoints.appeal.service.AppealService;
import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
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

import java.time.Instant;

// 管理端申诉：列表 + 两阶段审核（hr 阶段仅 super/hr）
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
        Instant after = createdAfter == null || createdAfter.isBlank() ? null : Instant.parse(createdAfter);
        return BaseResult.success(appealService.adminPage(admin, status, employeeId, after, page, pageSize));
    }

    // 两阶段审核（stage=department|hr；每次审核均写日志与通知）
    @PostMapping("/{id}/review")
    public BaseResult<AppealEntity> review(@CurrentAdmin AdminIdentity admin, @PathVariable long id,
                                           @RequestBody AppealReviewDto dto) {
        return BaseResult.success(appealService.review(admin, id, dto));
    }
}
