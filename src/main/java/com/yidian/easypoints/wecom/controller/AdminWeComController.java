package com.yidian.easypoints.wecom.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.wecom.pojo.vo.ContactPullReportVo;
import com.yidian.easypoints.wecom.pojo.vo.ContactSyncReportVo;
import com.yidian.easypoints.wecom.service.WeComAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// 管理端企微能力：通讯录一键拉取同步（含旧口径拉取）+ 手动派发
@RestController
@RequestMapping("/admin/wecom")
@RequiredArgsConstructor
public class AdminWeComController {

    private final WeComAdminService weComAdminService;

    // 通讯录一键拉取同步（管理端文档契约）：拉企微 → upsert → 离职自动置 inactive → {created,updated,disabled,total}
    // 同步进行中重复触发 400「同步进行中，请稍候」
    @PostMapping("/sync-contacts")
    public BaseResult<ContactSyncReportVo> syncContacts(@CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(weComAdminService.syncContacts(admin));
    }

    // 从企微拉取通讯录（旧口径，保留兼容：不自动置 inactive）→ 新建/更新计数
    @PostMapping("/pull-contacts")
    public BaseResult<ContactPullReportVo> pullContacts(@CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(weComAdminService.pullContacts(admin));
    }

    // 手动触发一次派发 → {sent:[Message], failed:[{id,error}]}
    @PostMapping("/dispatch-messages")
    public BaseResult<Map<String, Object>> dispatchMessages(@CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(weComAdminService.dispatchMessages(admin));
    }
}
