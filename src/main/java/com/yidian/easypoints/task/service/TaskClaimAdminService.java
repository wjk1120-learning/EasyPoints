package com.yidian.easypoints.task.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.task.pojo.dto.ClaimReviewDto;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import com.yidian.easypoints.common.response.PageResult;

import java.time.Instant;

// 管理端任务记录审核：待办列表 + 通过/驳回（通过即双积分入账）
public interface TaskClaimAdminService {

    // 管理端任务记录分页（status/employeeId/taskId/时间开区间 (after,before) + 辖内裁剪；待办口径 status=pending_review）
    PageResult<TaskClaimVo> adminPage(AdminIdentity admin, String status, Long employeeId, Long taskId,
                                      Instant createdAfter, Instant createdBefore, Integer page, Integer pageSize);

    // 审核（approved → 锁行 → 置 approved → 台账 task_reward 双积分入账 → 日志 → 通知；rejected 必填备注）
    TaskClaimEntity review(AdminIdentity admin, long claimId, ClaimReviewDto dto);
}
