package com.yidian.easypoints.task.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.task.pojo.dto.ClaimReviewDto;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import com.yidian.easypoints.task.service.TaskClaimAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

// 管理端任务记录审核（部门裁剪；待办口径 status=pending_review；路由为管理端文档契约）
@RestController
@RequestMapping("/admin/task-records")
@RequiredArgsConstructor
public class AdminTaskClaimController {

    private final TaskClaimAdminService taskClaimAdminService;

    // 记录分页（status/employeeId/taskId/时间开区间 createdAfter/createdBefore；待审置顶）
    @GetMapping
    public BaseResult<PageResult<TaskClaimVo>> page(@CurrentAdmin AdminIdentity admin,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) Long employeeId,
                                                    @RequestParam(required = false) Long taskId,
                                                    @RequestParam(required = false) String createdAfter,
                                                    @RequestParam(required = false) String createdBefore,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(taskClaimAdminService.adminPage(admin, status, employeeId, taskId,
                parseInstant(createdAfter), parseInstant(createdBefore), page, pageSize));
    }

    // 审核（通过=双积分入账；驳回必填备注）
    @PostMapping("/{id}/review")
    public BaseResult<TaskClaimEntity> review(@CurrentAdmin AdminIdentity admin, @PathVariable long id,
                                              @RequestBody ClaimReviewDto dto) {
        return BaseResult.success(taskClaimAdminService.review(admin, id, dto));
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
