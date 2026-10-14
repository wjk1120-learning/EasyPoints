package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

// RBAC 辖属校验单测：全局放行、辖内匹配/越权 403、读裁剪集合契约（null=不裁剪、空辖内哨兵）
class RbacServiceImplTest {

    private final RbacServiceImpl service = new RbacServiceImpl();

    private static final AdminIdentity GLOBAL = new AdminIdentity(1L, "root", "super_admin", null);

    private static final AdminIdentity SCOPED = new AdminIdentity(2L, "rd", "department_admin", List.of(2L));

    private static EmployeeEntity employee(long departmentId) {
        EmployeeEntity employee = new EmployeeEntity();
        employee.setId(10L);
        employee.setDepartmentId(departmentId);
        return employee;
    }

    @Test
    void requireManageEmployee_globalAdminPassesAlways() {
        service.requireManageEmployee(GLOBAL, employee(99L));
        service.requireManageEmployee(GLOBAL, null);
    }

    @Test
    void requireManageEmployee_scopedAdmin() {
        service.requireManageEmployee(SCOPED, employee(2L));

        BusinessException denied = assertThrows(BusinessException.class,
                () -> service.requireManageEmployee(SCOPED, employee(3L)));
        assertEquals(403, denied.getHttpStatus());

        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.requireManageEmployee(SCOPED, null)).getHttpStatus());

        AdminIdentity noDepartments = new AdminIdentity(3L, "x", "department_admin", null);
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.requireManageEmployee(noDepartments, employee(2L))).getHttpStatus());
    }

    @Test
    void scopedDeptIds_nullForGlobal_copyForScoped_sentinelForEmpty() {
        assertNull(service.scopedDeptIds(GLOBAL));

        assertEquals(List.of(2L), service.scopedDeptIds(SCOPED));

        // 空辖内返回哨兵：Mapper 的 in () 空集合是非法 SQL，哨兵令其恒空结果
        assertEquals(List.of(-1L), service.scopedDeptIds(new AdminIdentity(4L, "y", "department_admin", List.of())));
    }
}
