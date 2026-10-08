package com.yidian.easypoints.auth.service;

public interface EmployeeAuthService {

    // 员工端登录：生产 code 免登（企微 code2user），联调 employeeId/wecomUserId 直登
    // 无记录或 inactive → 401 员工不存在（同码同文案，不泄露在职状态；不自动创建）
    com.yidian.easypoints.auth.pojo.vo.EmployeeLoginVo login(com.yidian.easypoints.auth.pojo.dto.EmployeeLoginDto dto, String ip);
}
