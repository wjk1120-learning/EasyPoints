package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.DepartmentEntity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.mapper.DepartmentMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.notification.service.OutboxService;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.pojo.vo.ContactPullReportVo;
import com.yidian.easypoints.wecom.pojo.vo.ContactSyncReportVo;
import com.yidian.easypoints.wecom.service.WeComApiException;
import com.yidian.easypoints.wecom.service.WeComClient;
import com.yidian.easypoints.wecom.service.WeComTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 企微通讯录同步单测：一键同步（锁互斥/差异禁用/回归激活）、拉取同步（凭据门控、部门两阶段 upsert、员工去重回退）
class WeComAdminServiceImplTest {

    private static final AdminIdentity ADMIN = new AdminIdentity(1L, "管理员", "super_admin", null);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final DepartmentMapper departmentMapper = mock(DepartmentMapper.class);

    private final WeComClient weComClient = mock(WeComClient.class);

    private final WeComTokenService weComTokenService = mock(WeComTokenService.class);

    private final WeComProperties props = new WeComProperties();

    private final OutboxService outboxService = mock(OutboxService.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final RedisLockService redisLockService = mock(RedisLockService.class);

    private WeComAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new WeComAdminServiceImpl(employeeMapper, departmentMapper, weComClient,
                weComTokenService, props, outboxService, operationLogMapper, redisLockService);
        props.setCorpId("ww123");
        props.setAgentId("1000001");
        props.setCorpSecret("secret");
        lenient().when(weComTokenService.accessToken()).thenReturn("token");
        lenient().when(redisLockService.tryLock(anyString(), anyLong()))
                .thenReturn(RedisLockService.LockResult.ACQUIRED);
    }

    // 企微部门条目：根部门 parentid=0
    private static WeComClient.WecomDepartment dept(long id, String name, long parentId) {
        return new WeComClient.WecomDepartment(id, name, parentId);
    }

    // 企微成员条目
    private static WeComClient.WecomUser user(String userid, String name, long mainDept, Long... depts) {
        return new WeComClient.WecomUser(userid, name, mainDept, List.of(depts));
    }

    // insertDepartment 回填自增 id（模拟 useGeneratedKeys）
    private void mockDepartmentInsert(long generatedId) {
        lenient().doAnswer(invocation -> {
            DepartmentEntity entity = invocation.getArgument(0);
            entity.setId(generatedId);
            return 1;
        }).when(departmentMapper).insertDepartment(any());
    }

    @Test
    void pullContacts_rejectedWhenNotConfigured_withoutTokenCall() {
        props.setCorpSecret("");
        BusinessException e = assertThrows(BusinessException.class, () -> service.pullContacts(ADMIN));
        assertEquals(503, e.getHttpStatus());
        verify(weComTokenService, never()).accessToken();
    }

    @Test
    void pullContacts_failsWhenDepartmentPullFails() {
        when(weComClient.listDepartments("token")).thenReturn(null);
        BusinessException e = assertThrows(BusinessException.class, () -> service.pullContacts(ADMIN));
        assertEquals(502, e.getHttpStatus());
        verify(weComClient, never()).listDepartmentUsers(anyString(), anyLong());
    }

    @Test
    void pullContacts_createsDepartmentsWithParentAndEmployees() {
        when(weComClient.listDepartments("token")).thenReturn(List.of(
                dept(1L, "易点公司", 0L),
                dept(10L, "技术部", 1L)));
        when(departmentMapper.selectByWecomDepartmentId(anyLong())).thenReturn(null);
        mockDepartmentInsert(100L);
        when(employeeMapper.selectByWecomUserId(anyString())).thenReturn(null);
        when(weComClient.listDepartmentUsers("token", 1L)).thenReturn(List.of(
                user("zhangsan", "张三", 10L, 10L),
                user("lisi", "李四", 1L, 1L, 10L),
                // 多部门成员重复返回：按 userid 去重
                user("lisi", "李四", 1L, 1L, 10L)));

        ContactPullReportVo report = service.pullContacts(ADMIN);

        assertEquals(2L, report.getDepartmentsCreated());
        assertEquals(0L, report.getDepartmentsUpdated());
        assertEquals(2L, report.getEmployeesCreated());
        assertEquals(0L, report.getEmployeesUpdated());
        // 技术部二阶段挂到根部门的本地 ID 下；根部门（顶级）插入即定型，无需二次更新
        verify(departmentMapper).updateContact(eq(100L), eq("技术部"), eq(100L));
        verify(departmentMapper, never()).updateContact(eq(100L), eq("易点公司"), any());
        // 张三主部门=技术部、李四主部门=根部门
        verify(employeeMapper).insertEmployee(argThat(e ->
                "zhangsan".equals(e.getWecomUserId()) && "张三".equals(e.getName()) && Long.valueOf(100L).equals(e.getDepartmentId())));
        verify(employeeMapper).insertEmployee(argThat(e ->
                "lisi".equals(e.getWecomUserId()) && "李四".equals(e.getName()) && Long.valueOf(100L).equals(e.getDepartmentId())));
        verify(operationLogMapper).insert(any());
    }

    @Test
    void pullContacts_updatesExistingDepartmentRenameAndEmployeeMove() {
        DepartmentEntity root = new DepartmentEntity();
        root.setId(7L);
        root.setName("易点公司（旧名）");
        root.setWecomDepartmentId(1L);
        DepartmentEntity tech = new DepartmentEntity();
        tech.setId(8L);
        tech.setName("技术部");
        tech.setWecomDepartmentId(10L);
        tech.setParentId(7L);
        when(departmentMapper.selectByWecomDepartmentId(1L)).thenReturn(root);
        when(departmentMapper.selectByWecomDepartmentId(10L)).thenReturn(tech);
        when(weComClient.listDepartments("token")).thenReturn(List.of(
                dept(1L, "易点公司", 0L),
                dept(10L, "技术部", 1L)));
        EmployeeEntity existing = new EmployeeEntity();
        existing.setId(66L);
        existing.setWecomUserId("zhangsan");
        existing.setName("张三");
        existing.setDepartmentId(7L);
        when(employeeMapper.selectByWecomUserId("zhangsan")).thenReturn(existing);
        when(weComClient.listDepartmentUsers("token", 1L)).thenReturn(List.of(
                user("zhangsan", "张三三", 10L, 10L)));

        ContactPullReportVo report = service.pullContacts(ADMIN);

        // 根部门改名计一次更新；技术部名称与父均未变不计
        assertEquals(0L, report.getDepartmentsCreated());
        assertEquals(1L, report.getDepartmentsUpdated());
        assertEquals(0L, report.getEmployeesCreated());
        assertEquals(1L, report.getEmployeesUpdated());
        verify(departmentMapper).updateContact(7L, "易点公司", null);
        verify(departmentMapper, never()).insertDepartment(any());
        verify(employeeMapper).updateContact(66L, "张三三", 8L);
    }

    @Test
    void pullContacts_fallsBackToRootWhenMainDepartmentUnresolvable() {
        when(weComClient.listDepartments("token")).thenReturn(List.of(dept(1L, "易点公司", 0L)));
        when(departmentMapper.selectByWecomDepartmentId(1L)).thenReturn(null);
        mockDepartmentInsert(55L);
        when(employeeMapper.selectByWecomUserId(anyString())).thenReturn(null);
        // 主部门 99 不在部门树内，所属部门也映射不到 → 回退根部门
        when(weComClient.listDepartmentUsers("token", 1L)).thenReturn(List.of(
                user("wangwu", "王五", 99L, 99L)));

        ContactPullReportVo report = service.pullContacts(ADMIN);

        assertEquals(1L, report.getEmployeesCreated());
        verify(employeeMapper).insertEmployee(argThat(e -> Long.valueOf(55L).equals(e.getDepartmentId())));
    }

    @Test
    void pullContacts_fallsBackToUseridWhenNameMissing() {
        when(weComClient.listDepartments("token")).thenReturn(List.of(dept(1L, "易点公司", 0L)));
        when(departmentMapper.selectByWecomDepartmentId(1L)).thenReturn(null);
        mockDepartmentInsert(55L);
        when(employeeMapper.selectByWecomUserId(anyString())).thenReturn(null);
        when(weComClient.listDepartmentUsers("token", 1L)).thenReturn(List.of(
                user("wangwu", null, 1L, 1L)));

        service.pullContacts(ADMIN);

        verify(employeeMapper).insertEmployee(argThat(e -> "wangwu".equals(e.getName())));
    }

    @Test
    void pullContacts_failsWhenMemberPullFails() {
        when(weComClient.listDepartments("token")).thenReturn(List.of(dept(1L, "易点公司", 0L)));
        when(departmentMapper.selectByWecomDepartmentId(1L)).thenReturn(null);
        mockDepartmentInsert(55L);
        when(weComClient.listDepartmentUsers("token", 1L)).thenReturn(null);

        BusinessException e = assertThrows(BusinessException.class, () -> service.pullContacts(ADMIN));
        assertEquals(502, e.getHttpStatus());
    }

    @Test
    void syncContacts_rejectedWhenSyncInProgress() {
        when(redisLockService.tryLock(anyString(), anyLong())).thenReturn(RedisLockService.LockResult.CONFLICT);
        BusinessException e = assertThrows(BusinessException.class, () -> service.syncContacts(ADMIN));
        assertEquals(400, e.getHttpStatus());
        assertEquals("同步进行中，请稍候", e.getMessage());
        verify(weComClient, never()).listDepartments(anyString());
    }

    @Test
    void syncContacts_disablesAbsentReactivatesReturned_andReportsCounts() {
        DepartmentEntity root = new DepartmentEntity();
        root.setId(7L);
        root.setName("易点公司");
        root.setWecomDepartmentId(1L);
        when(departmentMapper.selectByWecomDepartmentId(1L)).thenReturn(root);
        when(weComClient.listDepartments("token")).thenReturn(List.of(dept(1L, "易点公司", 0L)));
        // 名单内：张三在职（更新）、王五曾 inactive（回归激活）
        EmployeeEntity zhang = employee(66L, "zhangsan", "active");
        EmployeeEntity wang = employee(67L, "wangwu", "inactive");
        when(employeeMapper.selectByWecomUserId("zhangsan")).thenReturn(zhang);
        when(employeeMapper.selectByWecomUserId("wangwu")).thenReturn(wang);
        when(weComClient.listDepartmentUsers("token", 1L)).thenReturn(List.of(
                user("zhangsan", "张三", 1L, 1L),
                user("wangwu", "王五", 1L, 1L)));
        // 名单外：李四在职（置 inactive）、赵六已 inactive（不动）
        EmployeeEntity li = employee(68L, "lisi", "active");
        EmployeeEntity zhao = employee(69L, "zhaoliu", "inactive");
        when(employeeMapper.selectAllContacts()).thenReturn(List.of(zhang, wang, li, zhao));

        ContactSyncReportVo report = service.syncContacts(ADMIN);

        assertEquals(0L, report.getCreated());
        assertEquals(2L, report.getUpdated());
        assertEquals(1L, report.getDisabled());
        assertEquals(2L, report.getTotal());
        verify(employeeMapper).updateStatus(68L, "inactive");
        verify(employeeMapper).updateStatus(67L, "active");
        verify(employeeMapper, never()).updateStatus(eq(69L), anyString());
        ArgumentCaptor<OperationLogEntity> logCaptor = ArgumentCaptor.forClass(OperationLogEntity.class);
        verify(operationLogMapper).insert(logCaptor.capture());
        assertEquals("wecom.contacts_synced", logCaptor.getValue().getAction());
        verify(redisLockService).unlock(anyString());
    }

    // 员工实体桩（同步差异计算用）
    private static EmployeeEntity employee(long id, String wecomUserId, String status) {
        EmployeeEntity entity = new EmployeeEntity();
        entity.setId(id);
        entity.setWecomUserId(wecomUserId);
        entity.setName(wecomUserId);
        entity.setDepartmentId(7L);
        entity.setStatus(status);
        return entity;
    }

    @Test
    void pullContacts_pullsFromVisibleTopDepartments_insteadOfHardcodedRoot() {
        // 可见范围仅含子部门（无根部门）：顶层=23（parentid=0），不应请求写死的根部门 1
        when(weComClient.listDepartments("token")).thenReturn(List.of(
                dept(23L, "商务部", 0L),
                dept(24L, "商务部一组", 23L)));
        when(departmentMapper.selectByWecomDepartmentId(anyLong())).thenReturn(null);
        mockDepartmentInsert(300L);
        when(employeeMapper.selectByWecomUserId(anyString())).thenReturn(null);
        when(weComClient.listDepartmentUsers("token", 23L)).thenReturn(List.of(
                user("huang", "黄英洁", 23L, 23L)));

        ContactPullReportVo report = service.pullContacts(ADMIN);

        assertEquals(2L, report.getDepartmentsCreated());
        assertEquals(1L, report.getEmployeesCreated());
        verify(weComClient).listDepartmentUsers("token", 23L);
        verify(weComClient, never()).listDepartmentUsers("token", 1L);
        // 商务部一组二阶段挂到商务部本地 ID 下
        verify(departmentMapper).updateContact(eq(300L), eq("商务部一组"), eq(300L));
    }

    @Test
    void syncContacts_emptyRoster_rejectedAndDisableSkipped() {
        when(weComClient.listDepartments("token")).thenReturn(List.of(dept(1L, "易点公司", 0L)));
        when(departmentMapper.selectByWecomDepartmentId(1L)).thenReturn(null);
        mockDepartmentInsert(55L);
        when(weComClient.listDepartmentUsers("token", 1L)).thenReturn(List.of());

        BusinessException e = assertThrows(BusinessException.class, () -> service.syncContacts(ADMIN));

        assertEquals(502, e.getHttpStatus());
        // 防御生效：名单为空时绝不触碰存量员工状态
        verify(employeeMapper, never()).updateStatus(anyLong(), anyString());
        verify(employeeMapper, never()).selectAllContacts();
    }

    @Test
    void pullContacts_tokenInvalidError_invalidatesCacheAndRetriesWithFreshToken() {
        // 可信IP等配置变更致旧 token 被企微作废（60020）：作废缓存 → 重取新 token → 重试成功
        when(weComTokenService.accessToken()).thenReturn("stale-token", "fresh-token");
        when(weComClient.listDepartments("stale-token"))
                .thenThrow(new WeComApiException(60020, "拉取企微部门失败：errcode=60020 x"));
        when(weComClient.listDepartments("fresh-token"))
                .thenReturn(List.of(dept(1L, "易点公司", 0L)));
        when(weComClient.listDepartmentUsers("fresh-token", 1L))
                .thenReturn(List.of(user("a", "甲", 1L, 1L)));
        mockDepartmentInsert(10L);
        when(employeeMapper.selectByWecomUserId("a")).thenReturn(null);

        ContactPullReportVo report = service.pullContacts(ADMIN);

        verify(weComTokenService).invalidate();
        // 重试用的是新 token，而非作废的旧缓存
        verify(weComClient).listDepartmentUsers("fresh-token", 1L);
        assertEquals(1L, report.getEmployeesCreated());
    }

    @Test
    void pullContacts_nonTokenError_failFastWithoutRetry() {
        // 非 token 失效类错误（如 81013 可见范围）：不重试、不作废缓存，原样抛出
        when(weComClient.listDepartments("token"))
                .thenThrow(new WeComApiException(81013, "拉取企微部门失败：errcode=81013 x"));

        BusinessException e = assertThrows(BusinessException.class, () -> service.pullContacts(ADMIN));

        assertEquals(502, e.getHttpStatus());
        verify(weComTokenService, never()).invalidate();
        verify(weComClient, never()).listDepartmentUsers(anyString(), anyLong());
    }

    @Test
    void pullContacts_tokenInvalidTwice_retryOnlyOnceThenFail() {
        // 重试后仍失效：只重试一次即停，避免死循环
        when(weComTokenService.accessToken()).thenReturn("stale", "still-stale");
        when(weComClient.listDepartments(anyString()))
                .thenThrow(new WeComApiException(40014, "拉取企微部门失败：errcode=40014 x"))
                .thenThrow(new WeComApiException(40014, "拉取企微部门失败：errcode=40014 x"));

        BusinessException e = assertThrows(BusinessException.class, () -> service.pullContacts(ADMIN));

        assertEquals(502, e.getHttpStatus());
        verify(weComTokenService).invalidate();
    }
}
