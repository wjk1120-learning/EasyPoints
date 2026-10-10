package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.DepartmentEntity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.DepartmentMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.notification.service.OutboxService;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.pojo.dto.ContactSyncDto;
import com.yidian.easypoints.wecom.pojo.vo.ContactPullReportVo;
import com.yidian.easypoints.wecom.service.WeComAdminService;
import com.yidian.easypoints.wecom.service.WeComClient;
import com.yidian.easypoints.wecom.service.WeComTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

// 企微管理端能力实现：推送同步日志 wecom.contacts_synced；拉取同步日志 wecom.contacts_pulled；手动派发日志 wecom.messages_dispatched
@Service
@RequiredArgsConstructor
public class WeComAdminServiceImpl implements WeComAdminService {

    // 企微通讯录根部门固定 ID
    private static final long WECOM_ROOT_DEPARTMENT_ID = 1L;

    private final EmployeeMapper employeeMapper;

    private final DepartmentMapper departmentMapper;

    private final WeComClient weComClient;

    private final WeComTokenService weComTokenService;

    private final WeComProperties props;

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

    // 从企微拉取通讯录一键同步：部门树 upsert → 员工 upsert → 计数报告与日志
    @Override
    @Transactional
    public ContactPullReportVo pullContacts(AdminIdentity admin) {
        if (!props.configured()) {
            throw new BusinessException(503, "企微凭据未配置，无法拉取通讯录");
        }
        String accessToken = weComTokenService.accessToken();
        if (accessToken == null) {
            throw new BusinessException(502, "获取企微 access_token 失败");
        }
        List<WeComClient.WecomDepartment> departments = weComClient.listDepartments(accessToken);
        // department/list 正常必含根部门，空列表视同拉取失败
        if (departments == null || departments.isEmpty()) {
            throw new BusinessException(502, "拉取企微部门失败");
        }
        DepartmentSyncOutcome deptOutcome = upsertDepartments(departments);
        List<WeComClient.WecomUser> users = weComClient.listDepartmentUsers(accessToken);
        if (users == null) {
            throw new BusinessException(502, "拉取企微成员失败");
        }
        EmployeeSyncOutcome empOutcome = upsertEmployees(users, deptOutcome.idMap());
        OperationLogEntity logRow = new OperationLogEntity();
        logRow.setActorId(String.valueOf(admin.id()));
        logRow.setAction("wecom.contacts_pulled");
        logRow.setPayload(JsonUtil.toJson(Map.of(
                "departmentsCreated", deptOutcome.created(),
                "departmentsUpdated", deptOutcome.updated(),
                "employeesCreated", empOutcome.created(),
                "employeesUpdated", empOutcome.updated())));
        operationLogMapper.insert(logRow);
        return new ContactPullReportVo(deptOutcome.created(), deptOutcome.updated(),
                empOutcome.created(), empOutcome.updated());
    }

    // 部门两阶段 upsert：一阶段按 wecom_department_id 新建（暂挂 NULL 父）；
    // 二阶段待全部本地 ID 就绪后统一挂父（新建部门补挂父不计入 updated）；名称缺失条目跳过
    private DepartmentSyncOutcome upsertDepartments(List<WeComClient.WecomDepartment> departments) {
        Map<Long, DepartmentEntity> snapshots = new LinkedHashMap<>();
        Set<Long> createdWecomIds = new HashSet<>();
        for (WeComClient.WecomDepartment dept : departments) {
            if (dept.name() == null || dept.name().isBlank()) {
                continue;
            }
            DepartmentEntity existing = departmentMapper.selectByWecomDepartmentId(dept.id());
            if (existing == null) {
                DepartmentEntity fresh = new DepartmentEntity();
                fresh.setName(dept.name());
                fresh.setWecomDepartmentId(dept.id());
                departmentMapper.insertDepartment(fresh);
                snapshots.put(dept.id(), fresh);
                createdWecomIds.add(dept.id());
            } else {
                snapshots.put(dept.id(), existing);
            }
        }
        long updated = 0;
        for (WeComClient.WecomDepartment dept : departments) {
            DepartmentEntity snapshot = snapshots.get(dept.id());
            if (snapshot == null) {
                continue;
            }
            // 根部门（parentid<=0）与父不在本次名单内的孤儿部门都挂 NULL
            Long targetParent = dept.parentId() > 0 && dept.parentId() != dept.id()
                    ? snapshots.containsKey(dept.parentId()) ? snapshots.get(dept.parentId()).getId() : null
                    : null;
            boolean nameChanged = !dept.name().equals(snapshot.getName());
            boolean parentChanged = !Objects.equals(snapshot.getParentId(), targetParent);
            if (nameChanged || parentChanged) {
                departmentMapper.updateContact(snapshot.getId(), dept.name(), targetParent);
                if (!createdWecomIds.contains(dept.id())) {
                    updated++;
                }
            }
        }
        Map<Long, Long> idMap = new HashMap<>();
        snapshots.forEach((wecomId, entity) -> idMap.put(wecomId, entity.getId()));
        return new DepartmentSyncOutcome(idMap, createdWecomIds.size(), updated);
    }

    // 员工 upsert：按 wecom_user_id 去重（多部门成员会重复返回）后新建/更新
    // 主部门映射不到本地时回退首个可映射的所属部门，仍无则挂根部门；姓名缺失以 userid 兜底
    private EmployeeSyncOutcome upsertEmployees(List<WeComClient.WecomUser> users, Map<Long, Long> deptIdMap) {
        Long fallbackDeptId = deptIdMap.get(WECOM_ROOT_DEPARTMENT_ID);
        if (fallbackDeptId == null && !deptIdMap.isEmpty()) {
            fallbackDeptId = deptIdMap.values().iterator().next();
        }
        Map<String, WeComClient.WecomUser> unique = new LinkedHashMap<>();
        for (WeComClient.WecomUser user : users) {
            if (user.userid() != null && !user.userid().isBlank()) {
                unique.putIfAbsent(user.userid(), user);
            }
        }
        long created = 0;
        long updated = 0;
        for (WeComClient.WecomUser user : unique.values()) {
            Long localDeptId = deptIdMap.get(user.mainDepartment());
            if (localDeptId == null) {
                for (Long wecomDeptId : user.departments()) {
                    localDeptId = deptIdMap.get(wecomDeptId);
                    if (localDeptId != null) {
                        break;
                    }
                }
            }
            if (localDeptId == null) {
                localDeptId = fallbackDeptId;
            }
            if (localDeptId == null) {
                // 部门映射全线失败：employees.department_id 非空，宁可整轮失败也不落脏数据
                throw BusinessException.internal("企微部门映射失败");
            }
            String name = user.name() == null || user.name().isBlank() ? user.userid() : user.name();
            EmployeeEntity employee = employeeMapper.selectByWecomUserId(user.userid());
            if (employee == null) {
                EmployeeEntity fresh = new EmployeeEntity();
                fresh.setWecomUserId(user.userid());
                fresh.setName(name);
                fresh.setDepartmentId(localDeptId);
                employeeMapper.insertEmployee(fresh);
                created++;
            } else {
                employeeMapper.updateContact(employee.getId(), name, localDeptId);
                updated++;
            }
        }
        return new EmployeeSyncOutcome(created, updated);
    }

    // 部门同步结果：企微部门 ID → 本地部门 ID 映射与新建/更新计数
    private record DepartmentSyncOutcome(Map<Long, Long> idMap, long created, long updated) {
    }

    // 员工同步结果：新建/更新计数
    private record EmployeeSyncOutcome(long created, long updated) {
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
