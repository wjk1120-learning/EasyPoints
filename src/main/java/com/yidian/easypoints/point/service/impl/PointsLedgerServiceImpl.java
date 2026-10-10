package com.yidian.easypoints.point.service.impl;

import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointRecordMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.point.pojo.dto.LedgerInput;
import com.yidian.easypoints.point.pojo.entity.PointRecordEntity;
import com.yidian.easypoints.point.service.PointsLedgerService;
import com.yidian.easypoints.point.util.LedgerPolicyUtil;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

// 台账实现：校验 → 归一化 → 锁行 → 落流水 → 动余额 → 记日志 → 入 outbox，同一事务
// 余额恒等式（余额=Σ流水）由"只此一处动余额"保证；流水表 append-only（触发器兜底）
@Service
@RequiredArgsConstructor
public class PointsLedgerServiceImpl implements PointsLedgerService {

    private final EmployeeMapper employeeMapper;

    private final PointRecordMapper pointRecordMapper;

    private final OperationLogMapper operationLogMapper;

    private final MessageOutboxMapper messageOutboxMapper;

    // 唯一入账口（后端设计 5.1）
    @Override
    @Transactional
    public PointRecordEntity post(LedgerInput input) {
        // 1. 非零校验
        if (input.getPointsDelta() == 0) {
            throw BusinessException.badRequest("积分变动值必须为非零数字");
        }
        // 2. 备注非空（人工路径已在入口用更具体文案校验，此处为系统兜底）
        if (input.getRemark() == null || input.getRemark().isBlank()) {
            throw BusinessException.badRequest("积分备注不能为空");
        }
        // 3. 归一化：方向（reward/penalty）→ 双维度矩阵 → 展示类型
        int pointsDelta = LedgerPolicyUtil.normalizeDelta(input.getType(), input.getPointsDelta());
        int cumulativeDelta = input.getCumulativePointsDelta() != null
                ? input.getCumulativePointsDelta()
                : LedgerPolicyUtil.cumulativeDelta(input.getSourceType(), pointsDelta);
        String type = LedgerPolicyUtil.deriveType(input.getType(), input.getSourceType(), pointsDelta);

        // 4. 锁行（余额更新原子化；员工不存在 404）
        EmployeeEntity employee = employeeMapper.selectByIdForUpdate(input.getEmployeeId());
        if (employee == null) {
            throw BusinessException.notFound("员工不存在");
        }

        // 5. 落流水（部门取锁行员工的当前直属部门做快照，调岗不改写历史报表）
        PointRecordEntity record = new PointRecordEntity();
        record.setEmployeeId(employee.getId());
        record.setDepartmentId(employee.getDepartmentId());
        record.setPointsDelta(pointsDelta);
        record.setCumulativePointsDelta(cumulativeDelta);
        record.setType(type);
        record.setSourceType(input.getSourceType());
        record.setSourceId(input.getSourceId());
        record.setOperatorId(input.getOperatorId());
        record.setOperatorName(input.getOperatorName() == null || input.getOperatorName().isBlank()
                ? "系统" : input.getOperatorName());
        record.setRemark(input.getRemark().trim());
        record.setReversalOfId(input.getReversalOfId());
        record.setOccurredAt(Instant.now());
        pointRecordMapper.insert(record);

        // 6. 双余额同事务累加（恒等式保障：无独立改余额路径）
        employeeMapper.updateBalances(employee.getId(), pointsDelta, cumulativeDelta);

        // 7. 操作日志（payload=流水对象 + 员工姓名，供日志页富化摘要）
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(input.getOperatorId() != null ? String.valueOf(input.getOperatorId()) : "system");
        log.setAction("point_record.created");
        Map<String, Object> logPayload = new LinkedHashMap<>();
        logPayload.put("pointRecord", record);
        logPayload.put("employeeName", employee.getName());
        logPayload.put("employeeId", employee.getId());
        logPayload.put("type", type);
        logPayload.put("sourceType", input.getSourceType());
        log.setPayload(JsonUtil.toJson(logPayload));
        operationLogMapper.insert(log);

        // 8. 通知入队（point_changed；余额为入账后值）
        MessageOutboxEntity outbox = new MessageOutboxEntity();
        outbox.setEmployeeId(employee.getId());
        outbox.setType("point_changed");
        outbox.setPayload(JsonUtil.toJson(Map.of(
                "pointRecordId", record.getId(),
                "pointsDelta", pointsDelta,
                "balance", employee.getPointsBalance() + pointsDelta,
                "cumulativeBalance", employee.getCumulativePoints() + cumulativeDelta,
                "remark", record.getRemark())));
        outbox.setStatus("pending");
        outbox.setRetryCount(0);
        messageOutboxMapper.insert(outbox);

        return record;
    }
}
