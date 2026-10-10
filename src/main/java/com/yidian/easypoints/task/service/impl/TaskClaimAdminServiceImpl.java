package com.yidian.easypoints.task.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.TaskMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.service.PointsLedgerService;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.task.enums.ClaimStatus;
import com.yidian.easypoints.task.pojo.dto.ClaimReviewDto;
import com.yidian.easypoints.task.pojo.dto.TaskClaimAdminQuery;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import com.yidian.easypoints.task.service.TaskClaimAdminService;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

// 任务领取审核实现：approved 事务 = 锁 claim → 置 approved → 台账 task_reward（双积分同加）→ 日志 → 通知
@Service
@RequiredArgsConstructor
public class TaskClaimAdminServiceImpl implements TaskClaimAdminService {

    private final TaskClaimMapper taskClaimMapper;

    private final TaskMapper taskMapper;

    private final EmployeeMapper employeeMapper;

    private final PointsLedgerService pointsLedgerService;

    private final OperationLogMapper operationLogMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    private final RbacService rbacService;

    // 管理端任务记录分页
    @Override
    public PageResult<TaskClaimVo> adminPage(AdminIdentity admin, String status, Long employeeId, Long taskId,
                                             Instant createdAfter, Instant createdBefore,
                                             Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        TaskClaimAdminQuery query = new TaskClaimAdminQuery();
        query.setStatus(status);
        query.setEmployeeId(employeeId);
        query.setTaskId(taskId);
        query.setCreatedAfter(createdAfter);
        query.setCreatedBefore(createdBefore);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        return PageResult.of(taskClaimMapper.countPageAdmin(query), taskClaimMapper.selectPageAdmin(query));
    }

    // 审核主流程
    @Override
    @Transactional
    public TaskClaimEntity review(AdminIdentity admin, long claimId, ClaimReviewDto dto) {
        TaskClaimEntity claim = taskClaimMapper.selectByIdForUpdate(claimId);
        if (claim == null) {
            throw BusinessException.notFound("任务领取记录不存在");
        }
        EmployeeEntity employee = employeeMapper.selectById(claim.getEmployeeId());
        rbacService.requireManageEmployee(admin, employee);
        ClaimStatus result = ClaimStatus.APPROVED.getCode().equals(dto == null ? null : dto.getStatus())
                ? ClaimStatus.APPROVED
                : ClaimStatus.REJECTED.getCode().equals(dto == null ? null : dto.getStatus()) ? ClaimStatus.REJECTED : null;
        if (result == null) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        String remark = dto.getRemark();
        if (result == ClaimStatus.REJECTED && (remark == null || remark.isBlank())) {
            throw BusinessException.badRequest("处理备注不能为空");
        }
        // 非 pending_review 不可审核（重复审核/未提交）
        if (!ClaimStatus.PENDING_REVIEW.getCode().equals(claim.getStatus())) {
            throw BusinessException.badRequest("该任务当前状态不可审核");
        }
        TaskEntity task = taskMapper.selectById(claim.getTaskId());
        // 任务被删除也不影响历史审核（快照奖励仍在 claims 行）
        int reward = task == null ? 0 : task.getRewardPoints();
        taskClaimMapper.updateReview(claimId, result.getCode(), remark, admin.id(), Instant.now());
        if (result == ClaimStatus.APPROVED) {
            // 通过 → 双积分同加（备注自动生成：任务奖励：{taskName}）
            pointsLedgerService.post(LedgerInput.builder()
                    .employeeId(claim.getEmployeeId())
                    .pointsDelta(reward)
                    .sourceType("task_reward")
                    .sourceId(String.valueOf(claim.getId()))
                    .operatorId(admin.id())
                    .operatorName(admin.name())
                    .remark("任务奖励：" + (task == null ? "#" + claim.getTaskId() : task.getName()))
                    .build());
        }
        // Map.of 不接受 null 值：通过路径 remark 可为空、任务快照可能缺失，统一归一化防 NPE
        String safeRemark = remark == null ? "" : remark;
        String safeTaskName = task == null ? "#" + claim.getTaskId() : task.getName();
        String safeEmployeeName = employee == null ? "" : employee.getName();
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("task.reviewed");
        log.setPayload(JsonUtil.toJson(Map.of(
                "claimId", claimId,
                "taskId", claim.getTaskId(),
                "taskName", safeTaskName,
                "rewardPoints", reward,
                "status", result.getCode(),
                "reviewRemark", safeRemark,
                "employeeName", safeEmployeeName)));
        operationLogMapper.insert(log);
        MessageOutboxEntity outbox = new MessageOutboxEntity();
        outbox.setEmployeeId(claim.getEmployeeId());
        outbox.setType("task_review");
        outbox.setPayload(JsonUtil.toJson(Map.of(
                "claimId", claimId,
                "taskName", safeTaskName,
                "rewardPoints", reward,
                "status", result.getCode(),
                "reviewRemark", safeRemark)));
        outbox.setStatus("pending");
        outbox.setRetryCount(0);
        messageOutboxMapper.insert(outbox);
        return taskClaimMapper.selectById(claimId);
    }
}
