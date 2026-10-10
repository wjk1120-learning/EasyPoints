package com.yidian.easypoints.system.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.auth.service.RbacService;
import com.yidian.easypoints.common.pojo.dto.EmployeePageQuery;
import com.yidian.easypoints.common.pojo.vo.EmployeeVo;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.service.EmployeeAdminService;
import com.yidian.easypoints.common.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 员工管理实现：department_admin 仅返回辖内（静默裁剪，不 403）
@Service
@RequiredArgsConstructor
public class EmployeeAdminServiceImpl implements EmployeeAdminService {

    private final EmployeeMapper employeeMapper;

    private final RbacService rbacService;

    // 员工分页（page/pageSize 均不传时返回全量——小表口径，管理端文档契约；行补 availablePoints）
    @Override
    public PageResult<EmployeeVo> page(AdminIdentity admin, String keyword, Long departmentId, String status,
                                       Integer page, Integer pageSize) {
        EmployeePageQuery query = new EmployeePageQuery();
        query.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
        query.setDepartmentId(departmentId);
        query.setStatus(status);
        query.setDeptIds(rbacService.scopedDeptIds(admin));
        if (page != null || pageSize != null) {
            PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
            query.setOffset(window.offset());
            query.setSize(window.pageSize());
        }
        PageResult<EmployeeVo> result =
                PageResult.of(employeeMapper.countPage(query), employeeMapper.selectPage(query));
        result.getRows().forEach(vo -> vo.setAvailablePoints(vo.getPointsBalance()));
        return result;
    }
}
