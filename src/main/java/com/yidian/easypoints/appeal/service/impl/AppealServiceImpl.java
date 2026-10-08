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
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.task.enums.ClaimStatus;
import com.yidian.easypoints.task.pojo.entity.TaskClaimEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 申诉实现：四类目标合法性校验 + 一次性（uk 兜底）+ 两阶段审核（department → hr）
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
        appeal.setStatus(AppealStatus.PENDING_DEPARTMENT_REVIEW.getCode());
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
        return PageResult.of(appealMapper.countPage(query), rows);
    }

    // 两阶段审核
    @Override
    @Transactional
    public AppealEntity review(AdminIdentity admin, long id, AppealReviewDto dto) {
        AppealEntity appeal = appealMapper.selectByIdForUpdate(id);
        if (appeal == null) {
            throw BusinessException.notFound("申诉不存在");
        }
        if (dto == null || dto.getResultRemark() == null || dto.getResultRemark().isBlank()) {
            throw BusinessException.badRequest("处理备注不能为空");
        }
        boolean approved = "approved".equals(dto.getStatus());
        boolean rejected = "rejected".equals(dto.getStatus());
        if (!approved && !rejected) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        EmployeeEntity employee = employeeMapper.selectById(appeal.getEmployeeId());
        AppealStatus current = AppealStatus.fromCode(appeal.getStatus());
        // stage=hr 仅 super/hr（department_admin 403）
        if ("hr".equals(dto.getStage())) {
            if (!admin.isGlobal()) {
                throw BusinessException.forbidden("无权操作");
            }
            if (current != AppealStatus.PENDING_HR_REVIEW) {
                throw BusinessException.badRequest("该申诉已处理完毕");
            }
            appealMapper.updateHrReview(id,
                    approved ? AppealStatus.HR_APPROVED.getCode() : AppealStatus.HR_REJECTED.getCode(),
                    admin.id(), dto.getResultRemark());
        } else if ("department".equals(dto.getStage())) {
            // 部门初审：申请人辖内 department_admin 或 super/hr
            rbacService.requireManageEmployee(admin, employee);
            if (current != AppealStatus.PENDING_DEPARTMENT_REVIEW) {
                throw BusinessException.badRequest("该申诉已处理完毕");
            }
            if (approved) {
                // 初审通过：一步进入待人事复审（department_approved 不作停留态，备注与初审人同语句落库）
                appealMapper.updateDepartmentApproved(id, admin.id(), dto.getResultRemark());
            } else {
                appealMapper.updateDepartmentReview(id, AppealStatus.DEPARTMENT_REJECTED.getCode(),
                        admin.id(), dto.getResultRemark());
            }
        } else {
            throw BusinessException.badRequest("参数格式不合法");
        }
        AppealEntity updated = appealMapper.selectById(id);
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("appeal.reviewed");
        log.setPayload(JsonUtil.toJson(Map.of(
                "appealId", id,
                "stage", dto.getStage(),
                "status", updated.getStatus(),
                "resultRemark", dto.getResultRemark(),
                "employeeName", employee == null ? null : employee.getName())));
        operationLogMapper.insert(log);
        MessageOutboxEntity outbox = new MessageOutboxEntity();
        outbox.setEmployeeId(appeal.getEmployeeId());
        outbox.setType("appeal_result");
        outbox.setPayload(JsonUtil.toJson(Map.of(
                "reason", appeal.getReason(),
                "status", updated.getStatus(),
                "resultRemark", dto.getResultRemark())));
        outbox.setStatus("pending");
        outbox.setRetryCount(0);
        messageOutboxMapper.insert(outbox);
        return updated;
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

    // point_record 目标批量附带完整流水对象（联表带出语义由二次批量查询实现）
    private void attachPointRecords(List<AppealVo> rows) {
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
