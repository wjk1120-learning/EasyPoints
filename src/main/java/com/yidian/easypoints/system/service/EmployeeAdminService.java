package com.yidian.easypoints.system.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.pojo.dto.EmployeePageQuery;
import com.yidian.easypoints.common.pojo.vo.EmployeeVo;
import com.yidian.easypoints.common.response.PageResult;

// 员工管理：管理端分页查询（keyword/部门/状态 + 辖内裁剪）
public interface EmployeeAdminService {

    // 员工分页（需求 5.3 按姓名、部门搜索筛选员工）
    PageResult<EmployeeVo> page(AdminIdentity admin, String keyword, Long departmentId, String status,
                                Integer page, Integer pageSize);
}
