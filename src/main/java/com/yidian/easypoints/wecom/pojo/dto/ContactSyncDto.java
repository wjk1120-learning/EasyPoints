package com.yidian.easypoints.wecom.pojo.dto;

import lombok.Data;

import java.util.List;

// 通讯录同步入参（按 wecom_user_id upsert；不在名单内的员工不自动置 inactive）
@Data
public class ContactSyncDto {

    // 通讯录条目
    private List<Item> contacts;

    // 单条通讯录
    @Data
    public static class Item {

        // 企微 UserId（upsert 外部键）
        private String wecomUserId;

        // 姓名
        private String name;

        // 直属部门 ID（须已存在，否则 400 部门不存在）
        private Long departmentId;
    }
}
