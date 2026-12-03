package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.DepartmentEntity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.DepartmentMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.notification.service.OutboxService;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.pojo.vo.ContactPullReportVo;
import com.yidian.easypoints.wecom.pojo.vo.ContactSyncReportVo;
import com.yidian.easypoints.wecom.service.WeComAdminService;
import com.yidian.easypoints.wecom.service.WeComApiException;
import com.yidian.easypoints.wecom.service.WeComClient;
import com.yidian.easypoints.wecom.service.WeComErrcodeHints;
import com.yidian.easypoints.wecom.service.WeComTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

// 企微管理端能力实现：一键同步日志 wecom.contacts_synced；拉取同步日志 wecom.contacts_pulled；手动派发日志 wecom.messages_dispatched
@Service
@RequiredArgsConstructor
public class WeComAdminServiceImpl implements WeComAdminService {

    // 企微通讯录根部门固定 ID
    private static final long WECOM_ROOT_DEPARTMENT_ID = 1L;

    // 同步互斥锁 TTL（秒）：覆盖 部门树+成员 两次全量拉取与落库的耗时上限，超时自动释放兜底
    private static final long SYNC_LOCK_TTL_SECONDS = 600;

    // 同步互斥锁 key
    private static final String SYNC_LOCK_KEY = "easypoints:wecom:contacts-sync-lock";

    private final EmployeeMapper employeeMapper;

    private final DepartmentMapper departmentMapper;

    private final WeComClient weComClient;

    private final WeComTokenService weComTokenService;

    private final WeComProperties props;

    private final OutboxService outboxService;

    private final OperationLogMapper operationLogMapper;

    private final RedisLockService redisLockService;

    // 一键拉取同步（管理端文档契约）：拉取 → upsert → 差异禁用 → 四计数
    // 互斥锁防重入（进行中 400「同步进行中，请稍候」）；Redis 故障放行退化（upsert 幂等兜底）
    @Override
    @Transactional
    public ContactSyncReportVo syncContacts(AdminIdentity admin) {
        RedisLockService.LockResult lock = redisLockService.tryLock(SYNC_LOCK_KEY, SYNC_LOCK_TTL_SECONDS);
        if (lock == RedisLockService.LockResult.CONFLICT) {
            throw BusinessException.badRequest("同步进行中，请稍候");
        }
        try {
            PullOutcome outcome = pullAndUpsert();
            // total=0 防御：名单为空多为可见范围配置异常，拒绝执行禁用，防止误配置停用全库员工
            if (outcome.rosterUserIds().isEmpty()) {
                throw new BusinessException(502, "拉取到 0 名成员，疑似可见范围配置异常，已拒绝同步");
            }
            long disabled = disableAbsentEmployees(outcome.rosterUserIds());
            OperationLogEntity logRow = new OperationLogEntity();
            logRow.setActorId(String.valueOf(admin.id()));
            logRow.setAction("wecom.contacts_synced");
            logRow.setPayload(JsonUtil.toJson(Map.of(
                    "created", outcome.employees().created(),
                    "updated", outcome.employees().updated(),
                    "disabled", disabled,
                    "total", outcome.rosterUserIds().size())));
            operationLogMapper.insert(logRow);
            return new ContactSyncReportVo(outcome.employees().created(), outcome.employees().updated(),
                    disabled, outcome.rosterUserIds().size());
        } finally {
            if (lock == RedisLockService.LockResult.ACQUIRED) {
                redisLockService.unlock(SYNC_LOCK_KEY);
            }
        }
    }

    // 从企微拉取通讯录（旧口径，保留兼容）：部门树 upsert → 员工 upsert → 计数报告与日志
    @Override
    @Transactional
    public ContactPullReportVo pullContacts(AdminIdentity admin) {
        PullOutcome outcome = pullAndUpsert();
        OperationLogEntity logRow = new OperationLogEntity();
        logRow.setActorId(String.valueOf(admin.id()));
        logRow.setAction("wecom.contacts_pulled");
        logRow.setPayload(JsonUtil.toJson(Map.of(
                "departmentsCreated", outcome.departments().created(),
                "departmentsUpdated", outcome.departments().updated(),
                "employeesCreated", outcome.employees().created(),
                "employeesUpdated", outcome.employees().updated())));
        operationLogMapper.insert(logRow);
        return new ContactPullReportVo(outcome.departments().created(), outcome.departments().updated(),
                outcome.employees().created(), outcome.employees().updated());
    }

    // 拉取并落库（syncContacts/pullContacts 共用）：凭据门控 → 部门树 → 成员 upsert（含回归激活）
    private PullOutcome pullAndUpsert() {
        if (!props.configured()) {
            throw new BusinessException(503, "企微凭据未配置，无法拉取通讯录");
        }
        List<WeComClient.WecomDepartment> departments = callWithTokenRetry(weComClient::listDepartments);
        // department/list 正常必含根部门，空列表视同拉取失败
        if (departments == null || departments.isEmpty()) {
            throw new BusinessException(502, "拉取企微部门失败");
        }
        DepartmentSyncOutcome deptOutcome = upsertDepartments(departments);
        // 成员拉取起点=本次返回部门中的顶层部门（父不在名单内者；根部门 parentid=0 天然入选）
        // 可见范围=全公司时顶层仅根部门（一次请求）；可见范围=部分部门时逐顶层拉取后合并
        List<WeComClient.WecomUser> users = new ArrayList<>();
        for (Long topDeptId : topLevelDepartmentIds(departments)) {
            List<WeComClient.WecomUser> part = callWithTokenRetry(token -> weComClient.listDepartmentUsers(token, topDeptId));
            if (part == null) {
                throw new BusinessException(502, "拉取企微成员失败");
            }
            users.addAll(part);
        }
        EmployeeSyncOutcome empOutcome = upsertEmployees(users, deptOutcome.idMap());
        return new PullOutcome(deptOutcome, empOutcome, rosterUserIds(users));
    }

    // 企微 API 调用兜底：token 失效类错误（40014/42001/60020，如可信IP配置变更致旧 token 被企微作废）时
    // 作废缓存重取 token 重试一次，其他错误原样抛出
    private <T> T callWithTokenRetry(Function<String, T> api) {
        try {
            return api.apply(requireToken());
        } catch (WeComApiException e) {
            if (!WeComErrcodeHints.isTokenInvalid(e.getErrcode())) {
                throw e;
            }
            weComTokenService.invalidate();
            return api.apply(requireToken());
        }
    }

    // 取 token；null 仅在获取失败时出现（配置缺失已在门控拦截，获取异常由 client 抛出），兜底校验
    private String requireToken() {
        String token = weComTokenService.accessToken();
        if (token == null) {
            throw new BusinessException(502, "获取企微 access_token 失败");
        }
        return token;
    }

    // 顶层部门 ID 集合：parentId 不在本次部门名单内的部门（含 parentid=0 的根部门）
    private List<Long> topLevelDepartmentIds(List<WeComClient.WecomDepartment> departments) {
        Set<Long> ids = new HashSet<>();
        for (WeComClient.WecomDepartment dept : departments) {
            ids.add(dept.id());
        }
        List<Long> topLevel = new ArrayList<>();
        for (WeComClient.WecomDepartment dept : departments) {
            if (!ids.contains(dept.parentId())) {
                topLevel.add(dept.id());
            }
        }
        return topLevel;
    }

    // 不在企微名单内的在职员工（含 wecom_user_id 的同步入库员工）自动置 inactive
    private long disableAbsentEmployees(Set<String> rosterUserIds) {
        long disabled = 0;
        for (EmployeeEntity employee : employeeMapper.selectAllContacts()) {
            if (employee.getWecomUserId() != null && !employee.getWecomUserId().isBlank()
                    && !"inactive".equals(employee.getStatus())
                    && !rosterUserIds.contains(employee.getWecomUserId())) {
                employeeMapper.updateStatus(employee.getId(), "inactive");
                disabled++;
            }
        }
        return disabled;
    }

    // 企微成员名单 userid 去重集合（总人数口径）
    private Set<String> rosterUserIds(List<WeComClient.WecomUser> users) {
        Set<String> ids = new LinkedHashSet<>();
        for (WeComClient.WecomUser user : users) {
            if (user.userid() != null && !user.userid().isBlank()) {
                ids.add(user.userid());
            }
        }
        return ids;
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
                // 曾被同步置 inactive 的员工回到名单：重新激活（计为更新）
                if ("inactive".equals(employee.getStatus())) {
                    employeeMapper.updateStatus(employee.getId(), "active");
                }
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

    // 一次拉取落库结果：部门/员工 upsert 计数 + 企微名单 userid 集合
    private record PullOutcome(DepartmentSyncOutcome departments, EmployeeSyncOutcome employees,
                               Set<String> rosterUserIds) {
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
