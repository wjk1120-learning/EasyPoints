package com.yidian.easypoints.wecom.controller;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.wecom.pojo.dto.ContactSyncDto;
import com.yidian.easypoints.wecom.pojo.vo.ContactPullReportVo;
import com.yidian.easypoints.wecom.service.WeComAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

// 管理端企微能力：通讯录同步（推送/拉取）+ 手动派发
@RestController
@RequestMapping("/admin/wecom")
@RequiredArgsConstructor
public class AdminWeComController {

    private final WeComAdminService weComAdminService;

    // 通讯录同步（按 wecom_user_id upsert；不自动置 inactive）
    @PostMapping("/sync-contacts")
    public BaseResult<List<EmployeeEntity>> syncContacts(@CurrentAdmin AdminIdentity admin,
                                                         @RequestBody ContactSyncDto dto) {
        return BaseResult.success(weComAdminService.syncContacts(admin, dto));
    }

    // 一键从企微拉取通讯录（先部门树后员工 upsert；不自动置 inactive）→ 新建/更新计数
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
