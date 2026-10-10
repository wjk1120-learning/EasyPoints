package com.yidian.easypoints.task.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.TaskMapper;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.task.enums.ClaimStatus;
import com.yidian.easypoints.task.enums.TaskStatus;
import com.yidian.easypoints.task.pojo.dto.TaskSaveDto;
import com.yidian.easypoints.task.pojo.dto.TaskSubmitDto;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import com.yidian.easypoints.task.pojo.vo.TaskVo;
import com.yidian.easypoints.task.service.TaskService;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 任务模块实现：员工动作（领取/提交）日志 actor=员工 ID；管理动作 actor=管理员 ID
@Service
@RequiredArgsConstructor
public class TaskServiceImpl implements TaskService {

    // 佐证图片上限（需求 4.3）
    private static final int MAX_EVIDENCE = 9;

    private final TaskMapper taskMapper;

    private final TaskClaimMapper taskClaimMapper;

    private final OperationLogMapper operationLogMapper;

    // 管理端任务分页
    @Override
    public PageResult<TaskEntity> adminPage(String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        return PageResult.of(taskMapper.countPageAdmin(status),
                taskMapper.selectPageAdmin(status, window.offset(), window.pageSize()));
    }

    // 新建任务（文档契约：默认已下架）
    @Override
    @Transactional
    public TaskEntity create(TaskSaveDto dto, AdminIdentity admin) {
        validate(dto);
        TaskEntity task = new TaskEntity();
        applySave(task, dto);
        task.setStatus(dto.getStatus() == null ? TaskStatus.UNPUBLISHED.getCode() : dto.getStatus());
        task.setCreatedBy(admin.id());
        taskMapper.insert(task);
        log("task.created", String.valueOf(admin.id()), Map.of("task", task));
        return task;
    }

    // 编辑任务
    @Override
    @Transactional
    public TaskEntity update(long id, TaskSaveDto dto, AdminIdentity admin) {
        TaskEntity task = requireTask(id);
        validate(dto);
        applySave(task, dto);
        taskMapper.update(task);
        log("task.updated", String.valueOf(admin.id()), Map.of("task", task));
        return taskMapper.selectById(id);
    }

    // 上架
    @Override
    @Transactional
    public TaskEntity publish(long id, AdminIdentity admin) {
        requireTask(id);
        taskMapper.updateStatus(id, TaskStatus.PUBLISHED.getCode());
        log("task.published", String.valueOf(admin.id()), Map.of("taskId", id));
        return taskMapper.selectById(id);
    }

    // 下架
    @Override
    @Transactional
    public TaskEntity unpublish(long id, AdminIdentity admin) {
        requireTask(id);
        taskMapper.updateStatus(id, TaskStatus.UNPUBLISHED.getCode());
        log("task.unpublished", String.valueOf(admin.id()), Map.of("taskId", id));
        return taskMapper.selectById(id);
    }

    // 软删除（历史领取保留）
    @Override
    @Transactional
    public TaskEntity delete(long id, AdminIdentity admin) {
        requireTask(id);
        taskMapper.updateStatus(id, TaskStatus.DELETED.getCode());
        log("task.deleted", String.valueOf(admin.id()), Map.of("taskId", id));
        return taskMapper.selectById(id);
    }

    // 员工端任务大厅（active + 有效期内 + claimedByMe）
    @Override
    public PageResult<TaskVo> miniappList(long employeeId, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        Instant now = Instant.now();
        List<TaskEntity> tasks = taskMapper.selectActiveInWindow(now, window.offset(), window.pageSize());
        Set<Long> claimed = tasks.isEmpty() ? Set.of()
                : new HashSet<>(taskClaimMapper.selectClaimedTaskIds(employeeId,
                        tasks.stream().map(TaskEntity::getId).toList()));
        List<TaskVo> rows = tasks.stream().map(task -> {
            TaskVo vo = new TaskVo();
            vo.setId(task.getId());
            vo.setName(task.getName());
            vo.setDescription(task.getDescription());
            vo.setRewardPoints(task.getRewardPoints());
            vo.setRequirement(task.getRequirement());
            vo.setValidFrom(task.getValidFrom());
            vo.setValidUntil(task.getValidUntil());
            vo.setStatus(task.getStatus());
            vo.setCreatedBy(task.getCreatedBy());
            vo.setCreatedAt(task.getCreatedAt());
            vo.setUpdatedAt(task.getUpdatedAt());
            vo.setClaimedByMe(claimed.contains(task.getId()));
            return vo;
        }).toList();
        return PageResult.of(taskMapper.countActiveInWindow(now), rows);
    }

    // 领取任务（uk 冲突兜底转 400）
    @Override
    @Transactional
    public TaskClaimEntity claim(long employeeId, long taskId) {
        TaskEntity task = taskMapper.selectById(taskId);
        // 不可领取（非 published/过期/不存在）统一 404
        if (task == null || !TaskStatus.PUBLISHED.getCode().equals(task.getStatus())) {
            throw BusinessException.notFound("任务不存在或已下架");
        }
        Instant now = Instant.now();
        if ((task.getValidFrom() != null && task.getValidFrom().isAfter(now))
                || (task.getValidUntil() != null && task.getValidUntil().isBefore(now))) {
            throw BusinessException.notFound("任务不存在或已下架");
        }
        TaskClaimEntity claim = new TaskClaimEntity();
        claim.setTaskId(taskId);
        claim.setEmployeeId(employeeId);
        claim.setStatus(ClaimStatus.IN_PROGRESS.getCode());
        try {
            taskClaimMapper.insert(claim);
        } catch (DuplicateKeyException e) {
            // uk_claim_task_employee 冲突兜底（并发双击）
            throw BusinessException.badRequest("已领取过该任务");
        }
        log("task.claimed", String.valueOf(employeeId), Map.of("claim", claim, "taskName", task.getName()));
        return claim;
    }

    // 我的任务分页
    @Override
    public PageResult<TaskClaimVo> myClaims(long employeeId, String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        return PageResult.of(taskClaimMapper.countByEmployee(employeeId, status),
                taskClaimMapper.selectByEmployeePage(employeeId, status, window.offset(), window.pageSize()));
    }

    // 提交成果（仅本人且 in_progress 状态；截止日后不可提交）
    @Override
    @Transactional
    public TaskClaimEntity submit(long employeeId, long claimId, TaskSubmitDto dto) {
        TaskClaimEntity claim = taskClaimMapper.selectByIdAndEmployee(claimId, employeeId);
        // 非本人或不存在或状态不可提交，统一 400
        if (claim == null || !ClaimStatus.IN_PROGRESS.getCode().equals(claim.getStatus())) {
            throw BusinessException.badRequest("当前状态不可提交");
        }
        // 截止日校验（文档契约：deadline 过后员工不可领取/提交）
        TaskEntity task = taskMapper.selectById(claim.getTaskId());
        if (task != null && task.getValidUntil() != null && task.getValidUntil().isBefore(Instant.now())) {
            throw BusinessException.badRequest("任务已过截止时间，不可提交成果");
        }
        List<String> evidence = dto == null ? null : dto.getEvidenceImages();
        if (evidence != null && evidence.size() > MAX_EVIDENCE) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        taskClaimMapper.updateSubmit(claimId,
                dto == null ? null : dto.getText(),
                evidence == null || evidence.isEmpty() ? null : JsonUtil.toJson(evidence));
        log("task.submitted", String.valueOf(employeeId),
                Map.of("claimId", claimId, "taskId", claim.getTaskId()));
        return taskClaimMapper.selectById(claimId);
    }

    // 任务参数校验（奖励必须为正；deadline/有效期起止有序）
    private void validate(TaskSaveDto dto) {
        if (dto == null || dto.getName() == null || dto.getName().isBlank()
                || dto.getRewardPoints() == null || dto.getRewardPoints() <= 0
                || (dto.getStatus() != null && TaskStatus.fromCode(dto.getStatus()) == null)
                || (dto.getValidFrom() != null && dto.getValidUntil() != null
                    && dto.getValidFrom().isAfter(dto.getValidUntil()))) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        if (dto.getDeadline() != null && !dto.getDeadline().isBlank()) {
            try {
                LocalDate.parse(dto.getDeadline().trim());
            } catch (Exception e) {
                throw BusinessException.badRequest("参数格式不合法");
            }
        }
    }

    // 保存字段拷贝（deadline → validUntil=当日 23:59:59 业务时区，优先于 validUntil 入参）
    private void applySave(TaskEntity task, TaskSaveDto dto) {
        task.setName(dto.getName().trim());
        task.setDescription(dto.getDescription());
        task.setRewardPoints(dto.getRewardPoints());
        task.setRequirement(dto.getRequirement());
        task.setValidFrom(dto.getValidFrom());
        if (dto.getDeadline() != null && !dto.getDeadline().isBlank()) {
            task.setValidUntil(LocalDate.parse(dto.getDeadline().trim())
                    .atTime(23, 59, 59).atZone(TimeUtil.BUSINESS_ZONE).toInstant());
        } else {
            task.setValidUntil(dto.getValidUntil());
        }
    }

    // 任务存在性校验
    private TaskEntity requireTask(long id) {
        TaskEntity task = taskMapper.selectById(id);
        if (task == null) {
            throw BusinessException.notFound("任务不存在");
        }
        return task;
    }

    // 写操作日志
    private void log(String action, String actorId, Object payload) {
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(actorId);
        log.setAction(action);
        log.setPayload(JsonUtil.toJson(payload));
        operationLogMapper.insert(log);
    }
}
