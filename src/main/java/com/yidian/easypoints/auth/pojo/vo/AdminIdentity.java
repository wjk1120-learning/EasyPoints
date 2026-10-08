package com.yidian.easypoints.auth.pojo.vo;

import java.util.List;

// 管理端请求身份（令牌 + 辖内部门解析结果；请求内缓存于 request attribute）
// name 供台账/日志的操作人快照（operator_name 审计留档，不随人员异动变化）
public record AdminIdentity(Long id, String name, String role, List<Long> departmentIds) {

    // 是否全局角色（super/hr 不做辖内裁剪）
    public boolean isGlobal() {
        return "super_admin".equals(role) || "hr_admin".equals(role);
    }
}
