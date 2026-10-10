package com.yidian.easypoints.wecom.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.wecom.pojo.vo.ContactPullReportVo;
import com.yidian.easypoints.wecom.pojo.vo.ContactSyncReportVo;

import java.util.Map;

// 企微管理端能力：通讯录一键拉取同步 + 手动触发一次消息派发
public interface WeComAdminService {

    // 一键拉取同步（管理端文档契约）：主动拉企微通讯录 → 部门/员工 upsert →
    // 离职/移出可见范围自动置 inactive、回归名单重新激活 → {created, updated, disabled, total}
    // 互斥锁防重入：同步进行中重复触发 400；企微凭据未配置 503；拉取失败 502
    ContactSyncReportVo syncContacts(AdminIdentity admin);

    // 从企微拉取通讯录（旧口径，保留兼容）：先按 wecom_department_id upsert 部门树，再按 wecom_user_id upsert 员工
    // 企微凭据未配置 503；拉取失败 502；不在企微名单内的员工不自动置 inactive
    ContactPullReportVo pullContacts(AdminIdentity admin);

    // 手动触发一次派发（复用 outbox 认领-派发主流程）→ {sent:[...], failed:[{id,error}]}
    Map<String, Object> dispatchMessages(AdminIdentity admin);
}
