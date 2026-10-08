package com.yidian.easypoints.auth.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;

import java.util.List;

// 三级 RBAC 校验：写操作统一走 requireManageEmployee；读裁剪返回 scopedDeptIds 注入 SQL 条件
// 语义：裁剪是静默缩小结果集（super/hr 不加条件），越权写才 403
public interface RbacService {

    // 写操作辖属校验：department_admin 操作非辖内员工 → 403 无权操作该员工
    void requireManageEmployee(AdminIdentity admin, EmployeeEntity employee);

    // 读裁剪部门集合：super/hr 返回 null（不裁剪）；department_admin 返回辖内集合（空列表=无任何辖内）
    List<Long> scopedDeptIds(AdminIdentity admin);
}
