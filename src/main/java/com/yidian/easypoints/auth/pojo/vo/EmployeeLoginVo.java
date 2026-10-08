package com.yidian.easypoints.auth.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// 员工端登录响应（员工档案 + 令牌对）
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EmployeeLoginVo {

    // 访问令牌
    private String accessToken;

    // 刷新令牌
    private String refreshToken;

    // 令牌类型（固定 Bearer）
    private String tokenType;

    // access 有效期（秒）
    private long expiresIn;

    // 员工档案
    private EmployeeBriefVo employee;

    // 员工档案（登录响应内嵌）
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class EmployeeBriefVo {

        // 员工 ID
        private Long id;

        // 姓名
        private String name;

        // 企微 UserId
        private String wecomUserId;

        // 直属部门 ID
        private Long departmentId;

        // 在职状态
        private String status;
    }
}
