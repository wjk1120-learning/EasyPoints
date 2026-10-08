package com.yidian.easypoints.auth.pojo.dto;

import lombok.Data;

// 员工端登录入参：生产走企微免登（code），联调可直传 employeeId 或 wecomUserId
@Data
public class EmployeeLoginDto {

    // 企微免登授权码（生产链路：code → 企微 gettoken + code2user → wecomUserId）
    private String code;

    // 联调直登：员工 ID
    private Long employeeId;

    // 联调直登：企微 UserId
    private String wecomUserId;
}
