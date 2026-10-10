package com.yidian.easypoints.application.service.impl;

import com.yidian.easypoints.application.enums.ApplicationStatus;
import com.yidian.easypoints.application.pojo.dto.ApplicationAdminQuery;
import com.yidian.easypoints.application.pojo.dto.ApplicationCreateDto;
import com.yidian.easypoints.application.pojo.dto.ApplicationReviewDto;
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.application.pojo.vo.ApplicationVo;
import com.yidian.easypoints.application.service.PointApplicationService;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.service.PointsLedgerService;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

// 积分申请实现：申请无唯一键，幂等锁防双击；通过后台账双积分入账（备注自动生成：积分申请通过：{描述前50字}）
@Service
@RequiredArgsConstructor
public class PointApplicationServiceImpl implements PointApplicationService {

    // 佐证图片上限
    private static final int MAX_EVIDENCE = 9;

    // 申请通过备注的描述截断长度
    private static final int REMARK_DESC_LIMIT = 50;

    private final PointApplicationMapper pointApplicationMapper;

    private final EmployeeMapper employeeMapper;

    private final PointsLedgerService pointsLedgerService;

    private final OperationLogMapper operationLogMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    private final RedisLockService redisLockService;

    private final RbacService rbacService;

    // 提交申请（幂等锁 + 分值/描述校验）
    @Override
    @Transactional
    public PointApplicationEntity create(long employeeId, ApplicationCreateDto dto) {
        // 前置幂等锁（同员工 10s 窗口）；Redis 故障放行退化
        if (!redisLockService.tryAcquire("easypoints:idem:application:" + employeeId, 10)) {
            throw BusinessException.badRequest("操作过于频繁，请勿重复提交");
        }
        if (dto == null || dto.getPoints() == null || dto.getPoints() <= 0) {
            throw BusinessException.badRequest("申请分值必须为正数");
        }
        if (dto.getDescription() == null || dto.getDescription().isBlank()) {
            throw BusinessException.badRequest("贡献描述不能为空");
        }
        List<String> evidence = dto.getEvidenceImages();
        if (evidence != null && evidence.size() > MAX_EVIDENCE) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        PointApplicationEntity application = new PointApplicationEntity();
        application.setEmployeeId(employeeId);
        application.setPoints(dto.getPoints());
        application.setDescription(dto.getDescription().trim());
        application.setEvidenceImages(evidence == null || evidence.isEmpty() ? null : JsonUtil.toJson(evidence));
        application.setStatus(ApplicationStatus.PENDING_REVIEW.getCode());
        pointApplicationMapper.insert(application);
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(employeeId));
        log.setAction("application.created");
        log.setPayload(JsonUtil.toJson(Map.of("application", application)));
        operationLogMapper.insert(log);
        return application;
    }

    // 我的申请分页
    @Override
    public PageResult<PointApplicationEntity> myList(long employeeId, String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        return PageResult.of(pointApplicationMapper.countByEmployee(employeeId, status),
                pointApplicationMapper.selectByEmployeePage(employeeId, status, window.offset(), window.pageSize()));
    }

    // 管理端申请分页
    @Override
    public PageResult<ApplicationVo> adminPage(AdminIdentity admin, String status, Long employeeId,
                                               Instant createdAfter, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        ApplicationAdminQuery query = new ApplicationAdminQuery();
        query.setStatus(status);
        query.setEmployeeId(employeeId);
        query.setCreatedAfter(createdAfter);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        return PageResult.of(pointApplicationMapper.countPageAdmin(query),
                pointApplicationMapper.selectPageAdmin(query));
    }

    // 审核主流程（通过 → 双积分入账 + 通知）
    @Override
    @Transactional
    public PointApplicationEntity review(AdminIdentity admin, long id, ApplicationReviewDto dto) {
        PointApplicationEntity application = pointApplicationMapper.selectByIdForUpdate(id);
        if (application == null) {
            throw BusinessException.notFound("申请不存在");
        }
        EmployeeEntity employee = employeeMapper.selectById(application.getEmployeeId());
        rbacService.requireManageEmployee(admin, employee);
        ApplicationStatus result = ApplicationStatus.APPROVED.getCode().equals(dto == null ? null : dto.getStatus())
                ? ApplicationStatus.APPROVED
                : ApplicationStatus.REJECTED.getCode().equals(dto == null ? null : dto.getStatus())
                ? ApplicationStatus.REJECTED : null;
        if (result == null) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        String remark = dto.getRemark();
        if (result == ApplicationStatus.REJECTED && (remark == null || remark.isBlank())) {
            throw BusinessException.badRequest("处理备注不能为空");
        }
        // 非 pending_review 不可审核（重复审核）
        if (!ApplicationStatus.PENDING_REVIEW.getCode().equals(application.getStatus())) {
            throw BusinessException.badRequest("该申请当前状态不可审核");
        }
        pointApplicationMapper.updateReview(id, result.getCode(), remark, admin.id(), Instant.now());
        if (result == ApplicationStatus.APPROVED) {
            // 通过 → 双积分同加（备注自动：积分申请通过：{描述前50字}）
            pointsLedgerService.post(LedgerInput.builder()
                    .employeeId(application.getEmployeeId())
                    .pointsDelta(application.getPoints())
                    .sourceType("point_application")
                    .sourceId(String.valueOf(id))
                    .operatorId(admin.id())
                    .operatorName(admin.name())
                    .remark("积分申请通过：" + truncate(application.getDescription()))
                    .build());
        }
        // Map.of 不接受 null 值：通过路径 remark 可为空，统一归一化防 NPE
        String safeRemark = remark == null ? "" : remark;
        String safeEmployeeName = employee == null ? "" : employee.getName();
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("application.reviewed");
        log.setPayload(JsonUtil.toJson(Map.of(
                "applicationId", id,
                "points", application.getPoints(),
                "status", result.getCode(),
                "reviewRemark", safeRemark,
                "employeeName", safeEmployeeName)));
        operationLogMapper.insert(log);
        MessageOutboxEntity outbox = new MessageOutboxEntity();
        outbox.setEmployeeId(application.getEmployeeId());
        outbox.setType("application_review");
        outbox.setPayload(JsonUtil.toJson(Map.of(
                "applicationId", id,
                "points", application.getPoints(),
                "status", result.getCode(),
                "reviewRemark", safeRemark)));
        outbox.setStatus("pending");
        outbox.setRetryCount(0);
        messageOutboxMapper.insert(outbox);
        return pointApplicationMapper.selectById(id);
    }

    // 描述截断（前 50 字）
    private String truncate(String description) {
        return description.length() <= REMARK_DESC_LIMIT ? description
                : description.substring(0, REMARK_DESC_LIMIT);
    }
}
