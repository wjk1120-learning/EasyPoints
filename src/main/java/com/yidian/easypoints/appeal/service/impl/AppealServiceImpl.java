package com.yidian.easypoints.appeal.service.impl;

import com.yidian.easypoints.appeal.enums.AppealStatus;
import com.yidian.easypoints.appeal.enums.AppealTargetType;
import com.yidian.easypoints.appeal.pojo.dto.AppealAdminQuery;
import com.yidian.easypoints.appeal.pojo.dto.AppealCreateDto;
import com.yidian.easypoints.appeal.pojo.dto.AppealReviewDto;
import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.appeal.pojo.vo.AppealVo;
import com.yidian.easypoints.appeal.service.AppealService;
import com.yidian.easypoints.application.enums.ApplicationStatus;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mapper.AppealMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.mapper.OrderMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mall.enums.OrderStatus;
import com.yidian.easypoints.mall.pojo.entity.OrderEntity;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.service.PointsLedgerService;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.task.enums.ClaimStatus;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 申诉实现：四类目标合法性校验 + 一次性（uk 兜底）+ 一级审核（文档契约三态，通过扣分流水自动补分）
@Service
@RequiredArgsConstructor
public class AppealServiceImpl implements AppealService {

    // 佐证图片上限
    private static final int MAX_EVIDENCE = 9;

    private final AppealMapper appealMapper;

    private final EmployeeMapper employeeMapper;

    private final PointRecordMapper pointRecordMapper;

    private final TaskClaimMapper taskClaimMapper;

    private final OrderMapper orderMapper;

    private final PointApplicationMapper pointApplicationMapper;

    private final PointsLedgerService pointsLedgerService;

    private final OperationLogMapper operationLogMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    private final RbacService rbacService;

    // 提交申诉（目标合法性/状态/重复校验）
    @Override
    @Transactional
    public AppealEntity create(long employeeId, AppealCreateDto dto) {
        if (dto == null || dto.getReason() == null || dto.getReason().isBlank()) {
            throw BusinessException.badRequest("申诉原因不能为空");
        }
        List<String> evidence = dto.getEvidenceImages();
        if (evidence != null && evidence.size() > MAX_EVIDENCE) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        AppealTargetType targetType = AppealTargetType.fromCode(dto.getTargetType());
        if (dto.getTargetId() == null || targetType == null) {
            throw BusinessException.badRequest("只能申诉本人的该类记录");
        }
        // 四类目标的本人/存在性/可申诉状态校验
        validateTarget(employeeId, targetType, dto.getTargetId());
        // 一次性前置校验（uk_appeal_target 兜底）
        if (appealMapper.countByTarget(dto.getTargetType(), dto.getTargetId()) > 0) {
            throw BusinessException.badRequest("该记录已申诉过，不能重复申诉");
        }
        AppealEntity appeal = new AppealEntity();
        appeal.setTargetType(dto.getTargetType());
        appeal.setTargetId(dto.getTargetId());
        appeal.setEmployeeId(employeeId);
        appeal.setReason(dto.getReason().trim());
        appeal.setEvidenceImages(evidence == null || evidence.isEmpty() ? null : JsonUtil.toJson(evidence));
        appeal.setStatus(AppealStatus.PENDING_REVIEW.getCode());
        try {
            appealMapper.insert(appeal);
        } catch (DuplicateKeyException e) {
            // 并发双击撞唯一键兜底
            throw BusinessException.badRequest("该记录已申诉过，不能重复申诉");
        }
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(employeeId));
        log.setAction("appeal.created");
        log.setPayload(JsonUtil.toJson(Map.of("appeal", appeal)));
        operationLogMapper.insert(log);
        return appeal;
    }

    // 我的申诉分页
    @Override
    public PageResult<AppealEntity> myList(long employeeId, String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        return PageResult.of(appealMapper.countByEmployee(employeeId, status),
                appealMapper.selectByEmployee(employeeId, status, window.offset(), window.pageSize()));
    }

    // 管理端申诉分页（point_record 目标批量附带流水对象）
    @Override
    public PageResult<AppealVo> adminPage(AdminIdentity admin, String status, Long employeeId,
                                          Instant createdAfter, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        AppealAdminQuery query = new AppealAdminQuery();
        query.setStatus(status);
        query.setEmployeeId(employeeId);
        query.setCreatedAfter(createdAfter);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        List<AppealVo> rows = appealMapper.selectPage(query);
        attachPointRecords(rows);
        attachTargetSummaries(rows);
        return PageResult.of(appealMapper.countPage(query), rows);
    }

    // 一级审核（文档契约：{status: approved|rejected, resultRemark}，备注必填；部门管理员仅辖内）
    // 通过且目标为未冲正的扣分流水 → 同事务生成补分流水（type=reward 双积分同加）
    @Override
    @Transactional
    public AppealEntity review(AdminIdentity admin, long id, AppealReviewDto dto) {
        if (dto == null || dto.getResultRemark() == null || dto.getResultRemark().isBlank()) {
            throw BusinessException.badRequest("处理备注不能为空");
        }
        boolean approved = "approved".equals(dto.getStatus());
        if (!approved && !"rejected".equals(dto.getStatus())) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        AppealEntity appeal = appealMapper.selectByIdForUpdate(id);
        if (appeal == null) {
            throw BusinessException.notFound("申诉不存在");
        }
        if (!AppealStatus.PENDING_REVIEW.getCode().equals(appeal.getStatus())) {
            throw BusinessException.badRequest("该申诉已处理完毕");
        }
        EmployeeEntity employee = employeeMapper.selectById(appeal.getEmployeeId());
        rbacService.requireManageEmployee(admin, employee);
        String resultRemark = dto.getResultRemark().trim();
        appealMapper.updateReview(id, approved ? AppealStatus.APPROVED.getCode() : AppealStatus.REJECTED.getCode(),
                admin.id(), resultRemark);
        if (approved) {
            compensatePenaltyRecord(admin, appeal, resultRemark);
        }
        AppealEntity updated = appealMapper.selectById(id);
        // Map.of 不接受 null 值：员工缺失/姓名异常统一归空串
        String safeEmployeeName = employee == null || employee.getName() == null ? "" : employee.getName();
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("appeal.reviewed");
        log.setPayload(JsonUtil.toJson(Map.of(
                "appealId", id,
                "status", updated.getStatus(),
                "resultRemark", resultRemark,
                "employeeName", safeEmployeeName)));
        operationLogMapper.insert(log);
        MessageOutboxEntity outbox = new MessageOutboxEntity();
        outbox.setEmployeeId(appeal.getEmployeeId());
        outbox.setType("appeal_result");
        outbox.setPayload(JsonUtil.toJson(Map.of(
                "reason", appeal.getReason(),
                "status", updated.getStatus(),
                "resultRemark", resultRemark)));
        outbox.setStatus("pending");
        outbox.setRetryCount(0);
        messageOutboxMapper.insert(outbox);
        return updated;
    }

    // 申诉通过补分：目标为扣分流水且未被冲正 → 生成 appeal_compensation 流水（sourceType→type=reward，双积分同加）
    // 已冲正的原流水跳过（冲正已纠正，防双重补偿）；非扣分流水跳过
    private void compensatePenaltyRecord(AdminIdentity admin, AppealEntity appeal, String resultRemark) {
        if (!AppealTargetType.POINT_RECORD.getCode().equals(appeal.getTargetType())) {
            return;
        }
        PointRecordEntity record = pointRecordMapper.selectById(appeal.getTargetId());
        if (record == null || record.getPointsDelta() >= 0) {
            return;
        }
        if (pointRecordMapper.countReversalOf(record.getId()) > 0) {
            return;
        }
        pointsLedgerService.post(LedgerInput.builder()
                .employeeId(record.getEmployeeId())
                .pointsDelta(-record.getPointsDelta())
                .sourceType("appeal_compensation")
                .sourceId(String.valueOf(appeal.getId()))
                .operatorId(admin.id())
                .operatorName(admin.name())
                .remark("申诉审核通过补回积分（申诉ID:" + appeal.getId() + "）：" + resultRemark)
                .build());
    }

    // 四类目标校验（本人/存在性/可申诉状态）
    private void validateTarget(long employeeId, AppealTargetType targetType, long targetId) {
        switch (targetType) {
            case POINT_RECORD -> {
                PointRecordEntity record = pointRecordMapper.selectById(targetId);
                if (record == null || record.getEmployeeId() != employeeId) {
                    throw BusinessException.badRequest("只能申诉本人存在的积分流水");
                }
            }
            case TASK_CLAIM -> {
                TaskClaimEntity claim = taskClaimMapper.selectById(targetId);
                if (claim == null || claim.getEmployeeId() != employeeId) {
                    throw BusinessException.badRequest("只能申诉本人的该类记录");
                }
                if (!ClaimStatus.REJECTED.getCode().equals(claim.getStatus())) {
                    throw BusinessException.badRequest("该记录当前状态不支持申诉");
                }
            }
            case ORDER -> {
                OrderEntity order = orderMapper.selectById(targetId);
                if (order == null || order.getEmployeeId() != employeeId) {
                    throw BusinessException.badRequest("只能申诉本人的该类记录");
                }
                OrderStatus status = OrderStatus.fromCode(order.getStatus());
                if (status == null || !status.isRefund()) {
                    throw BusinessException.badRequest("该记录当前状态不支持申诉");
                }
            }
            case POINT_APPLICATION -> {
                PointApplicationEntity application = pointApplicationMapper.selectById(targetId);
                if (application == null || application.getEmployeeId() != employeeId) {
                    throw BusinessException.badRequest("只能申诉本人的该类记录");
                }
                if (!ApplicationStatus.REJECTED.getCode().equals(application.getStatus())) {
                    throw BusinessException.badRequest("该记录当前状态不支持申诉");
                }
            }
        }
    }

    // 四类目标摘要组装（审核申诉的上下文；三类批量装载无 N+1，point_record 复用行内已附流水）
    private void attachTargetSummaries(List<AppealVo> rows) {
        Map<Long, TaskClaimVo> claims = loadByIds(targetIds(rows, AppealTargetType.TASK_CLAIM),
                ids -> taskClaimMapper.selectVoByIds(ids), TaskClaimVo::getId);
        Map<Long, OrderEntity> orders = loadByIds(targetIds(rows, AppealTargetType.ORDER),
                ids -> orderMapper.selectByIds(ids), OrderEntity::getId);
        Map<Long, PointApplicationEntity> applications = loadByIds(targetIds(rows, AppealTargetType.POINT_APPLICATION),
                ids -> pointApplicationMapper.selectByIds(ids), PointApplicationEntity::getId);
        for (AppealVo row : rows) {
            AppealTargetType type = AppealTargetType.fromCode(row.getTargetType());
            if (type == null) {
                continue;
            }
            AppealVo.TargetSummaryVo summary = new AppealVo.TargetSummaryVo();
            switch (type) {
                case POINT_RECORD -> {
                    PointRecordEntity record = row.getPointRecord();
                    if (record != null) {
                        summary.setTitle("积分流水 #" + record.getId());
                        summary.setContent(record.getRemark());
                    }
                }
                case TASK_CLAIM -> {
                    TaskClaimVo claim = claims.get(row.getTargetId());
                    if (claim != null) {
                        summary.setTitle(claim.getTaskName());
                        summary.setContent(claim.getSubmittedText());
                        summary.setReviewRemark(claim.getReviewRemark());
                    }
                }
                case ORDER -> {
                    OrderEntity order = orders.get(row.getTargetId());
                    if (order != null) {
                        summary.setTitle(order.getGiftName());
                        summary.setContent("兑换积分 " + order.getPointsCost() + " 分");
                        summary.setReviewRemark(order.getReviewRemark());
                    }
                }
                case POINT_APPLICATION -> {
                    PointApplicationEntity application = applications.get(row.getTargetId());
                    if (application != null) {
                        summary.setTitle(application.getDescription());
                        summary.setContent("申请分值 " + application.getPoints() + " 分");
                        summary.setReviewRemark(application.getReviewRemark());
                    }
                }
            }
            row.setTargetSummary(summary);
        }
    }

    // 按目标类型收集去重 ID
    private List<Long> targetIds(List<AppealVo> rows, AppealTargetType type) {
        return rows.stream()
                .filter(row -> type.getCode().equals(row.getTargetType()))
                .map(AppealVo::getTargetId).distinct().toList();
    }

    // 批量装载为 ID → 实体映射
    private <T> Map<Long, T> loadByIds(List<Long> ids, java.util.function.Function<List<Long>, List<T>> loader,
                                        java.util.function.Function<T, Long> keyMapper) {
        Map<Long, T> map = new HashMap<>();
        if (!ids.isEmpty()) {
            for (T entity : loader.apply(ids)) {
                map.put(keyMapper.apply(entity), entity);
            }
        }
        return map;
    }

    // point_record 目标批量附带完整流水对象与 pointRecordId（联表带出语义由二次批量查询实现）
    private void attachPointRecords(List<AppealVo> rows) {
        for (AppealVo row : rows) {
            if (AppealTargetType.POINT_RECORD.getCode().equals(row.getTargetType())) {
                row.setPointRecordId(row.getTargetId());
            }
        }
        List<Long> recordIds = rows.stream()
                .filter(row -> AppealTargetType.POINT_RECORD.getCode().equals(row.getTargetType()))
                .map(AppealVo::getTargetId).toList();
        if (recordIds.isEmpty()) {
            return;
        }
        Map<Long, PointRecordEntity> records = new HashMap<>();
        for (PointRecordEntity record : pointRecordMapper.selectByIds(recordIds)) {
            records.put(record.getId(), record);
        }
        for (AppealVo row : rows) {
            if (AppealTargetType.POINT_RECORD.getCode().equals(row.getTargetType())) {
                row.setPointRecord(records.get(row.getTargetId()));
            }
        }
    }
}
