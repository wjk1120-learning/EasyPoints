package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.service.WeComClient;
import com.yidian.easypoints.wecom.service.WeComTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

// 企微免登身份客户端（Common 解耦接口的实现，@Primary 供 Auth 域注入）
// 未配置真实凭据或换取失败统一 401 员工不存在（不自动创建，提示联系管理员）
@Slf4j
@Primary
@Service
@RequiredArgsConstructor
public class WeComIdentityClientImpl implements com.yidian.easypoints.common.service.WeComIdentityClient {

    private final WeComClient weComClient;

    private final WeComTokenService weComTokenService;

    private final WeComProperties props;

    // code 换企微 userid（gettoken 缓存 + getuserinfo）
    @Override
    public String code2user(String code) {
        if (!props.configured()) {
            // 联调环境未配置企微凭据：无法解析 code，按员工不存在处理
            log.warn("企微凭据未配置，免登 code 无法解析（联调用 employeeId/wecomUserId 直登）");
            throw new BusinessException(401, "员工不存在");
        }
        String accessToken = weComTokenService.accessToken();
        if (accessToken == null) {
            throw new BusinessException(401, "员工不存在");
        }
        String wecomUserId = weComClient.code2user(accessToken, code);
        if (wecomUserId == null || wecomUserId.isBlank()) {
            throw new BusinessException(401, "员工不存在");
        }
        return wecomUserId;
    }
}
