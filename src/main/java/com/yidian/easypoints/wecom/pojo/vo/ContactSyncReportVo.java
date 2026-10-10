package com.yidian.easypoints.wecom.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// 通讯录一键同步报告（管理端文档契约）：新增/更新/禁用计数与企微名单总人数
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ContactSyncReportVo {

    // 新建员工数
    private long created;

    // 更新员工数（含离职回归名单的重新激活）
    private long updated;

    // 离职/移出可见范围自动禁用数
    private long disabled;

    // 企微名单总人数
    private long total;
}
