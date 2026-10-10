package com.yidian.easypoints.auth.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

// 管理端登录响应（含管理员档案与辖内部门，供前端做入口裁剪）
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AdminLoginVo {

    // 访问令牌（管理端文档契约字段，=accessToken；前端可直接只用本字段）
    private String token;

    // 访问令牌
    private String accessToken;

    // 刷新令牌
    private String refreshToken;

    // 令牌类型（固定 Bearer）
    private String tokenType;

    // access 有效期（秒）
    private long expiresIn;

    // 管理员档案
    private AdminBriefVo admin;

    // 管理员档案（登录响应内嵌）
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class AdminBriefVo {

        // 管理员 ID
        private Long id;

        // 登录名
        private String username;

        // 展示姓名
        private String name;

        // 角色（super_admin/hr_admin/department_admin）
        private String role;

        // 辖内部门 ID 列表（super/hr 为空列表，不参与裁剪）
        private List<Long> departmentIds;
    }
}
