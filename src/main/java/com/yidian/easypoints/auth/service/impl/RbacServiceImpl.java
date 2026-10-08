package com.yidian.easypoints.auth.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import org.springframework.stereotype.Service;

import java.util.List;

// RBAC 校验实现：super/hr 全局；department_admin 按 admin_departments 辖内判定
@Service
public class RbacServiceImpl implements RbacService {

    // 写操作辖属校验（越权写 403）
    @Override
    public void requireManageEmployee(AdminIdentity admin, EmployeeEntity employee) {
        if (admin.isGlobal()) {
            return;
        }
        if (employee == null || admin.departmentIds() == null
                || !admin.departmentIds().contains(employee.getDepartmentId())) {
            throw BusinessException.forbidden("无权操作该员工");
        }
    }

    // 读裁剪集合（null=不裁剪；空辖内返回哨兵 -1：Mapper 的 in () 空集合是非法 SQL）
    @Override
    public List<Long> scopedDeptIds(AdminIdentity admin) {
        if (admin.isGlobal()) {
            return null;
        }
        List<Long> ids = admin.departmentIds();
        return ids == null || ids.isEmpty() ? List.of(-1L) : List.copyOf(ids);
    }
}
