package com.yidian.easypoints.system.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.pojo.vo.EmployeeVo;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.service.EmployeeAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 管理端员工管理（department_admin 仅返回辖内，静默裁剪）
@RestController
@RequestMapping("/admin/employees")
@RequiredArgsConstructor
public class AdminEmployeeController {

    private final EmployeeAdminService employeeAdminService;

    // 员工分页（keyword 姓名/departmentId/status 筛选，创建倒序）
    @GetMapping
    public BaseResult<PageResult<EmployeeVo>> page(@CurrentAdmin AdminIdentity admin,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) Long departmentId,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(employeeAdminService.page(admin, keyword, departmentId, status, page, pageSize));
    }
}
