package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.DepartmentMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.notification.service.OutboxService;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.wecom.pojo.dto.ContactSyncDto;
import com.yidian.easypoints.wecom.service.WeComAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 企微管理端能力实现：同步日志 wecom.contacts_synced；手动派发日志 wecom.messages_dispatched
@Service
@RequiredArgsConstructor
public class WeComAdminServiceImpl implements WeComAdminService {

    private final EmployeeMapper employeeMapper;

    private final DepartmentMapper departmentMapper;

    private final OutboxService outboxService;

    private final OperationLogMapper operationLogMapper;

    // 通讯录同步（upsert：存在更新姓名/部门，不存在新建 active 双积分 0）
    @Override
    @Transactional
    public List<EmployeeEntity> syncContacts(AdminIdentity admin, ContactSyncDto dto) {
        if (dto == null || dto.getContacts() == null || dto.getContacts().isEmpty()) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        // 一次 IN 查询校验全部部门存在
        Set<Long> deptIds = new HashSet<>();
        for (ContactSyncDto.Item item : dto.getContacts()) {
            if (item.getWecomUserId() == null || item.getWecomUserId().isBlank()
                    || item.getName() == null || item.getName().isBlank() || item.getDepartmentId() == null) {
                throw BusinessException.badRequest("参数格式不合法");
            }
            deptIds.add(item.getDepartmentId());
        }
        Set<Long> existing = new HashSet<>(departmentMapper.selectExistingIds(deptIds));
        if (!existing.containsAll(deptIds)) {
            throw BusinessException.badRequest("部门不存在");
        }
        List<EmployeeEntity> result = new ArrayList<>(dto.getContacts().size());
        for (ContactSyncDto.Item item : dto.getContacts()) {
            EmployeeEntity employee = employeeMapper.selectByWecomUserId(item.getWecomUserId().trim());
            if (employee == null) {
                EmployeeEntity fresh = new EmployeeEntity();
                fresh.setWecomUserId(item.getWecomUserId().trim());
                fresh.setName(item.getName().trim());
                fresh.setDepartmentId(item.getDepartmentId());
                employeeMapper.insertEmployee(fresh);
                result.add(employeeMapper.selectById(fresh.getId()));
            } else {
                employeeMapper.updateContact(employee.getId(), item.getName().trim(), item.getDepartmentId());
                employee.setName(item.getName().trim());
                employee.setDepartmentId(item.getDepartmentId());
                result.add(employee);
            }
        }
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("wecom.contacts_synced");
        log.setPayload(JsonUtil.toJson(Map.of("count", result.size())));
        operationLogMapper.insert(log);
        return result;
    }

    // 手动触发一次派发（复用认领-派发主流程）
    @Override
    public Map<String, Object> dispatchMessages(AdminIdentity admin) {
        OutboxService.DispatchReport report = outboxService.dispatchOnce();
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("wecom.messages_dispatched");
        log.setPayload(JsonUtil.toJson(Map.of(
                "sent", report.sent().size(), "failed", report.failed().size())));
        operationLogMapper.insert(log);
        return Map.of("sent", report.sent(), "failed", report.failed());
    }
}
