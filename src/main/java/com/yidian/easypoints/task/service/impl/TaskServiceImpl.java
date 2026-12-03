package com.yidian.easypoints.task.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.DepartmentEntity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.mapper.DepartmentMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.TaskDepartmentMapper;
import com.yidian.easypoints.mapper.TaskMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.task.enums.ClaimStatus;
import com.yidian.easypoints.task.enums.TaskStatus;
import com.yidian.easypoints.task.pojo.dto.TaskSaveDto;
import com.yidian.easypoints.task.pojo.dto.TaskSubmitDto;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.entity.TaskDepartmentEntity;
import com.yidian.easypoints.task.pojo.entity.TaskEntity;
import com.yidian.easypoints.task.pojo.vo.AdminTaskDetailVo;
import com.yidian.easypoints.task.pojo.vo.TaskClaimCountVo;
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
import java.util.ArrayList;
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

    private final TaskDepartmentMapper taskDepartmentMapper;

    private final DepartmentMapper departmentMapper;

    private final OperationLogMapper operationLogMapper;

    private final EmployeeMapper employeeMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    private final RedisLockService redisLockService;

    // 管理端任务分页
    @Override
    public PageResult<TaskEntity> adminPage(String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        return PageResult.of(taskMapper.countPageAdmin(status),
                taskMapper.selectPageAdmin(status, window.offset(), window.pageSize()));
    }

    // 管理端任务详情（编辑回显：Task 行 + 部门范围 ID/名称；空范围=全员可领）
    @Override
    public AdminTaskDetailVo adminDetail(long id) {
        TaskEntity task = requireTask(id);
        AdminTaskDetailVo vo = new AdminTaskDetailVo();
        vo.setId(task.getId());
        vo.setName(task.getName());
        vo.setDescription(task.getDescription());
        vo.setRewardPoints(task.getRewardPoints());
        vo.setRequirement(task.getRequirement());
        vo.setValidFrom(task.getValidFrom());
        vo.setValidUntil(task.getValidUntil());
        vo.setStatus(task.getStatus());
        vo.setMaxClaimers(task.getMaxClaimers());
        vo.setCreatedBy(task.getCreatedBy());
        vo.setCreatedAt(task.getCreatedAt());
        vo.setUpdatedAt(task.getUpdatedAt());
        List<Long> deptIds = taskDepartmentMapper.selectDeptIdsByTaskId(id);
        vo.setDepartmentIds(deptIds);
        vo.setDepartmentNames(deptIds.isEmpty() ? List.of()
                : departmentMapper.selectByIds(deptIds).stream()
                        .map(DepartmentEntity::getName).toList());
        return vo;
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
        List<Long> scopeDeptIds = replaceDepartments(task.getId(), dto.getDepartmentIds());
        log("task.created", String.valueOf(admin.id()), Map.of("task", task, "departmentIds", scopeDeptIds));
        if (TaskStatus.PUBLISHED.getCode().equals(task.getStatus())) {
            broadcastTaskPublished(task);
        }
        return task;
    }

    // 编辑任务（部门范围整体重建；收紧范围/调小上限不追溯已有领取记录）
    @Override
    @Transactional
    public TaskEntity update(long id, TaskSaveDto dto, AdminIdentity admin) {
        TaskEntity task = requireTask(id);
        validate(dto);
        applySave(task, dto);
        taskMapper.update(task);
        List<Long> scopeDeptIds = replaceDepartments(id, dto.getDepartmentIds());
        log("task.updated", String.valueOf(admin.id()), Map.of("task", task, "departmentIds", scopeDeptIds));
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

    // 员工端任务大厅（scope=all 可领取任务+个人视角状态 / mine 我领取提交过的；截止临近在前；
    // 范围外/满员任务对员工可见但标记不可领——与投票裁剪口径不同，保留运营曝光）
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
        List<Long> taskIds = tasks.stream().map(TaskEntity::getId).toList();
        Map<Long, TaskClaimEntity> claimByTask = loadMyClaims(employeeId, taskIds);
        Map<Long, List<Long>> scopeByTask = loadScopes(taskIds);
        Map<Long, Integer> activeCountByTask = loadActiveCounts(taskIds);
        EmployeeEntity employee = employeeMapper.selectById(employeeId);
        Long employeeDeptId = employee == null ? null : employee.getDepartmentId();
        List<TaskVo> rows = tasks.stream()
                .map(task -> buildTaskVo(task, claimByTask.get(task.getId()),
                        scopeByTask.get(task.getId()),
                        activeCountByTask.getOrDefault(task.getId(), 0),
                        employeeDeptId))
                .toList();
        return PageResult.of(taskMapper.countActiveInWindow(now), rows);
    }

    // 领取任务（锁任务行 → 部门范围/限员校验 → uk 冲突兜底转 400）→ 返回任务行（status=in_progress）
    @Override
    @Transactional
    public TaskVo claim(long employeeId, long taskId) {
        // 锁任务行：串行化同任务领取，使限员的普通计数不受并发领取影响（对照下单锁库存行）
        TaskEntity task = taskMapper.selectByIdForUpdate(taskId);
        // 不可领取（非 published/过期/不存在）统一 404
        if (task == null || !TaskStatus.PUBLISHED.getCode().equals(task.getStatus())) {
            throw BusinessException.notFound("任务不存在或已下架");
        }
        Instant now = Instant.now();
        if ((task.getValidFrom() != null && task.getValidFrom().isAfter(now))
                || (task.getValidUntil() != null && task.getValidUntil().isBefore(now))) {
            throw BusinessException.notFound("任务不存在或已下架");
        }
        // 部门范围：指定部门（非空范围）时员工直属部门须在范围内（范围外可见但不可领）
        List<Long> scopeDeptIds = taskDepartmentMapper.selectDeptIdsByTaskId(taskId);
        if (!scopeDeptIds.isEmpty()) {
            EmployeeEntity employee = employeeMapper.selectById(employeeId);
            if (employee == null || !scopeDeptIds.contains(employee.getDepartmentId())) {
                throw BusinessException.badRequest("不在可领取范围内");
            }
        }
        // 限员：占用口径=状态≠rejected（驳回释放名额）；任务行已锁，普通计数即可防超领
        if (task.getMaxClaimers() != null
                && taskClaimMapper.countActiveByTaskId(taskId) >= task.getMaxClaimers()) {
            throw BusinessException.badRequest("名额已满");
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

    // 任务部门范围映射为 taskId → 范围部门 ID（无行=全员开放）
    private Map<Long, List<Long>> loadScopes(List<Long> taskIds) {
        Map<Long, List<Long>> map = new HashMap<>();
        if (!taskIds.isEmpty()) {
            for (TaskDepartmentEntity row : taskDepartmentMapper.selectByTaskIds(taskIds)) {
                map.computeIfAbsent(row.getTaskId(), k -> new ArrayList<>()).add(row.getDepartmentId());
            }
        }
        return map;
    }

    // 任务有效领取数映射为 taskId → 占用名额（无行=0；占用口径=状态≠rejected）
    private Map<Long, Integer> loadActiveCounts(List<Long> taskIds) {
        Map<Long, Integer> map = new HashMap<>();
        if (!taskIds.isEmpty()) {
            for (TaskClaimCountVo row : taskClaimMapper.countActiveByTaskIds(taskIds)) {
                map.put(row.getTaskId(), row.getClaimedCount() == null ? 0 : row.getClaimedCount().intValue());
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
            vo.setMaxClaimers(task.getMaxClaimers());
            vo.setCreatedBy(task.getCreatedBy());
            vo.setCreatedAt(task.getCreatedAt());
            vo.setUpdatedAt(task.getUpdatedAt());
        } else if (claim != null) {
            vo.setId(claim.getTaskId());
        }
        if (claim == null) {
            vo.setStatus("open");
            vo.setStatusText("可领取");
            vo.setClaimable(true);
            vo.setClaimedByMe(false);
        } else {
            vo.setStatus(claim.getStatus());
            vo.setStatusText(claimStatusText(claim.getStatus()));
            vo.setClaimedByMe(true);
        }
        return vo;
    }

    // 任务行组装（scope=all 大厅：叠加范围/名额视角——范围外与满员可见但不可领）
    private TaskVo buildTaskVo(TaskEntity task, TaskClaimEntity claim, List<Long> scopeDeptIds,
                               Integer claimedCount, Long employeeDeptId) {
        TaskVo vo = buildTaskVo(task, claim);
        vo.setClaimedCount(claimedCount == null ? 0 : claimedCount);
        if (claim == null && task != null) {
            boolean inScope = scopeDeptIds == null || scopeDeptIds.isEmpty()
                    || (employeeDeptId != null && scopeDeptIds.contains(employeeDeptId));
            boolean hasQuota = task.getMaxClaimers() == null
                    || claimedCount == null || claimedCount < task.getMaxClaimers();
            if (!inScope || !hasQuota) {
                vo.setStatus("locked");
                vo.setStatusText(inScope ? "名额已满" : "不在可领取范围");
                vo.setClaimDisabledReason(inScope ? "full" : "out_of_scope");
                vo.setClaimable(false);
            }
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

    // 任务参数校验（奖励必须为正；deadline/有效期起止有序；限员非空须 ≥1）
    private void validate(TaskSaveDto dto) {
        if (dto == null || dto.getName() == null || dto.getName().isBlank()
                || dto.getRewardPoints() == null || dto.getRewardPoints() <= 0
                || (dto.getStatus() != null && TaskStatus.fromCode(dto.getStatus()) == null)
                || (dto.getMaxClaimers() != null && dto.getMaxClaimers() < 1)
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
        task.setMaxClaimers(dto.getMaxClaimers());
        if (dto.getDeadline() != null && !dto.getDeadline().isBlank()) {
            task.setValidUntil(LocalDate.parse(dto.getDeadline().trim())
                    .atTime(23, 59, 59).atZone(TimeUtil.BUSINESS_ZONE).toInstant());
        } else {
            task.setValidUntil(dto.getValidUntil());
        }
    }

    // 校验并整体重建部门范围（全删全插，对照投票参与人模式；空=全员开放）；返回规范化 ID 供日志留痕
    private List<Long> replaceDepartments(long taskId, List<Long> departmentIds) {
        List<Long> deptIds = departmentIds == null ? List.of()
                : departmentIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (!deptIds.isEmpty()
                && departmentMapper.selectExistingIds(deptIds).size() != deptIds.size()) {
            throw BusinessException.badRequest("部门不存在");
        }
        taskDepartmentMapper.deleteByTaskId(taskId);
        if (!deptIds.isEmpty()) {
            List<TaskDepartmentEntity> rows = deptIds.stream().map(deptId -> {
                TaskDepartmentEntity row = new TaskDepartmentEntity();
                row.setTaskId(taskId);
                row.setDepartmentId(deptId);
                return row;
            }).toList();
            taskDepartmentMapper.insertBatch(rows);
        }
        return deptIds;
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
    // 幂等锁防双击/重试重复广播（Redis 故障放行退化，重复仅多一轮推送无数据损坏）
    private void broadcastTaskPublished(TaskEntity task) {
        if (!redisLockService.tryAcquire("easypoints:idem:broadcast:task:" + task.getId(), 10)) {
            return;
        }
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
