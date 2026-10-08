package com.yidian.easypoints.wecom.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.wecom.pojo.dto.ContactSyncDto;

import java.util.List;
import java.util.Map;

// 企微管理端能力：通讯录同步（upsert）+ 手动触发一次消息派发
public interface WeComAdminService {

    // 通讯录同步（按 wecom_user_id upsert；部门不存在 400；不在名单内的员工不自动置 inactive）
    List<EmployeeEntity> syncContacts(AdminIdentity admin, ContactSyncDto dto);

    // 手动触发一次派发（复用 outbox 认领-派发主流程）→ {sent:[...], failed:[{id,error}]}
    Map<String, Object> dispatchMessages(AdminIdentity admin);
}
