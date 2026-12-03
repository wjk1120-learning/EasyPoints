package com.yidian.easypoints.task.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.TaskMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 任务模块实现：员工动作（领取/提交）日志 actor=员工 ID；管理动作 actor=管理员 ID
@Service
@RequiredArgsConstructor
public class TaskServiceImpl implements TaskService {

    // 佐证图片上限（需求 4.3）
    private static final int MAX_EVIDENCE = 9;

    private final TaskMapper taskMapper;

    private final TaskClaimMapper taskClaimMapper;

    private final OperationLogMapper operationLogMapper;

    private final EmployeeMapper employeeMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    // 管理端任务分页
    @Override
    public PageResult<TaskEntity> adminPage(String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        return PageResult.of(taskMapper.countPageAdmin(status),
                taskMapper.selectPageAdmin(status, window.offset(), window.pageSize()));
    }

    // 新建任务（文档契约：默认已下架；直接以 published 创建时同步全员广播）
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
        if (TaskStatus.PUBLISHED.getCode().equals(task.getStatus())) {
            broadcastTaskPublished(task);
        }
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
        TaskEntity task = requireTask(id);
        taskMapper.updateStatus(id, TaskStatus.PUBLISHED.getCode());
        log("task.published", String.valueOf(admin.id()), Map.of("taskId", id));
        broadcastTaskPublished(task);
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

    // 员工端任务大厅（scope=all 可领取任务+个人视角状态 / mine 我领取提交过的；截止临近在前）
    @Override
    public PageResult<TaskVo> miniappList(long employeeId, String scope, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        if ("mine".equals(scope)) {
            List<com.yidian.easypoints.task.pojo.vo.TaskClaimVo> claims =
                    taskClaimMapper.selectByEmployeePage(employeeId, null, window.offset(), window.pageSize());
            Map<Long, TaskClaimEntity> claimByTask = new HashMap<>();
            for (TaskClaimEntity claim : claims) {
                claimByTask.put(claim.getTaskId(), claim);
            }
            Map<Long, TaskEntity> tasks = loadTasks(claimByTask.keySet());
            List<TaskVo> rows = claims.stream()
                    .map(claim -> buildTaskVo(tasks.get(claim.getTaskId()), claim))
                    .toList();
            return PageResult.of(taskClaimMapper.countByEmployee(employeeId, null), rows);
        }
        Instant now = Instant.now();
        List<TaskEntity> tasks = taskMapper.selectActiveInWindow(now, window.offset(), window.pageSize());
        Map<Long, TaskClaimEntity> claimByTask = loadMyClaims(employeeId,
                tasks.stream().map(TaskEntity::getId).toList());
        List<TaskVo> rows = tasks.stream()
                .map(task -> buildTaskVo(task, claimByTask.get(task.getId())))
                .toList();
        return PageResult.of(taskMapper.countActiveInWindow(now), rows);
    }

    // 领取任务（uk 冲突兜底转 400）→ 返回任务行（status=in_progress）
    @Override
    @Transactional
    public TaskVo claim(long employeeId, long taskId) {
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
        return buildTaskVo(task, claim);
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
        validateAndSubmit(claim, dto == null ? null : dto.effectiveText(),
                dto == null ? null : dto.getEvidenceImages());
        log("task.submitted", String.valueOf(employeeId),
                Map.of("claimId", claimId, "taskId", claim.getTaskId()));
        return taskClaimMapper.selectById(claimId);
    }

    // 按任务 ID 提交成果（小程序契约路由：content 必填非空；定位本人该任务的领取记录）→ 返回任务行
    @Override
    @Transactional
    public TaskVo submitByTask(long employeeId, long taskId, TaskSubmitDto dto) {
        String content = dto == null ? null : dto.effectiveText();
        if (content == null || content.isBlank()) {
            throw BusinessException.badRequest("成果说明不能为空");
        }
        TaskClaimEntity claim = taskClaimMapper.selectByTaskAndEmployee(taskId, employeeId);
        if (claim == null) {
            throw BusinessException.badRequest("请先领取该任务再提交成果");
        }
        validateAndSubmit(claim, content, dto.getEvidenceImages());
        log("task.submitted", String.valueOf(employeeId),
                Map.of("claimId", claim.getId(), "taskId", taskId));
        TaskEntity task = taskMapper.selectById(taskId);
        TaskClaimEntity updated = taskClaimMapper.selectById(claim.getId());
        return buildTaskVo(task, updated);
    }

    // 提交公共校验与落库（状态/截止日/佐证张数；写 submitted_text 与 submitted_at）
    private void validateAndSubmit(TaskClaimEntity claim, String text, List<String> evidence) {
        if (!ClaimStatus.IN_PROGRESS.getCode().equals(claim.getStatus())) {
            throw BusinessException.badRequest("当前状态不可提交");
        }
        // 截止日校验（文档契约：deadline 过后员工不可领取/提交）
        TaskEntity task = taskMapper.selectById(claim.getTaskId());
        if (task != null && task.getValidUntil() != null && task.getValidUntil().isBefore(Instant.now())) {
            throw BusinessException.badRequest("任务已过截止时间，不可提交成果");
        }
        if (evidence != null && evidence.size() > MAX_EVIDENCE) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        taskClaimMapper.updateSubmit(claim.getId(), text,
                evidence == null || evidence.isEmpty() ? null : JsonUtil.toJson(evidence));
    }

    // 我的领取记录映射为 taskId → 记录（一批 IN 查询）
    private Map<Long, TaskClaimEntity> loadMyClaims(long employeeId, List<Long> taskIds) {
        Map<Long, TaskClaimEntity> map = new HashMap<>();
        if (!taskIds.isEmpty()) {
            for (TaskClaimEntity claim : taskClaimMapper.selectByEmployeeAndTaskIds(employeeId, taskIds)) {
                map.put(claim.getTaskId(), claim);
            }
        }
        return map;
    }

    // 批量装载任务实体
    private Map<Long, TaskEntity> loadTasks(java.util.Collection<Long> taskIds) {
        Map<Long, TaskEntity> map = new HashMap<>();
        List<Long> ids = taskIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            for (TaskEntity task : taskMapper.selectByIds(ids)) {
                map.put(task.getId(), task);
            }
        }
        return map;
    }

    // 任务行组装（个人视角：无领取记录=open/可领取；有=记录状态；任务已删时以记录快照兜底）
    private TaskVo buildTaskVo(TaskEntity task, TaskClaimEntity claim) {
        TaskVo vo = new TaskVo();
        if (task != null) {
            vo.setId(task.getId());
            vo.setName(task.getName());
            vo.setDescription(task.getDescription());
            vo.setRewardPoints(task.getRewardPoints());
            vo.setRequirement(task.getRequirement());
            vo.setValidFrom(task.getValidFrom());
            vo.setValidUntil(task.getValidUntil());
            vo.setCreatedBy(task.getCreatedBy());
            vo.setCreatedAt(task.getCreatedAt());
            vo.setUpdatedAt(task.getUpdatedAt());
        } else if (claim != null) {
            vo.setId(claim.getTaskId());
        }
        if (claim == null) {
            vo.setStatus("open");
            vo.setStatusText("可领取");
            vo.setClaimedByMe(false);
        } else {
            vo.setStatus(claim.getStatus());
            vo.setStatusText(claimStatusText(claim.getStatus()));
            vo.setClaimedByMe(true);
        }
        return vo;
    }

    // 记录状态中文
    private String claimStatusText(String status) {
        return switch (status == null ? "" : status) {
            case "in_progress" -> ClaimStatus.IN_PROGRESS.getText();
            case "pending_review" -> ClaimStatus.PENDING_REVIEW.getText();
            case "approved" -> ClaimStatus.APPROVED.getText();
            case "rejected" -> ClaimStatus.REJECTED.getText();
            default -> status;
        };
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

    // 任务发布全员广播：全体在职员工逐人入队 outbox（调用方事务内提交；派发由 outbox worker 异步进行）
    private void broadcastTaskPublished(TaskEntity task) {
        String payload = JsonUtil.toJson(Map.of(
                "taskId", task.getId(),
                "taskName", task.getName(),
                "rewardPoints", task.getRewardPoints()));
        for (Long employeeId : employeeMapper.selectActiveIds()) {
            MessageOutboxEntity outbox = new MessageOutboxEntity();
            outbox.setEmployeeId(employeeId);
            outbox.setType("task_published");
            outbox.setPayload(payload);
            outbox.setStatus("pending");
            outbox.setRetryCount(0);
            messageOutboxMapper.insert(outbox);
        }
    }
}
