package com.yidian.easypoints.application.controller;

import com.yidian.easypoints.application.pojo.dto.ApplicationReviewDto;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.application.pojo.vo.ApplicationVo;
import com.yidian.easypoints.application.service.PointApplicationService;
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

// 管理端积分申请审核（部门裁剪；待办口径 pending）
@RestController
@RequestMapping("/admin/point-applications")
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
        Instant after = createdAfter == null || createdAfter.isBlank() ? null : Instant.parse(createdAfter);
        return BaseResult.success(
                pointApplicationService.adminPage(admin, status, employeeId, after, page, pageSize));
    }

    // 审核（通过=双积分入账；驳回必填备注）
    @PostMapping("/{id}/review")
    public BaseResult<PointApplicationEntity> review(@CurrentAdmin AdminIdentity admin, @PathVariable long id,
                                                     @RequestBody ApplicationReviewDto dto) {
        return BaseResult.success(pointApplicationService.review(admin, id, dto));
    }
}
