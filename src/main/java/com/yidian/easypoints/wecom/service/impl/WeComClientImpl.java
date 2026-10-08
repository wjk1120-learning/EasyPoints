package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.service.WeComClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

// 企微开放接口客户端实现：失败只记 e.getMessage() 级别日志与 errcode，不落凭据
@Slf4j
@Service
@RequiredArgsConstructor
public class WeComClientImpl implements WeComClient {

    // 企微 API 基址
    private static final String BASE_URL = "https://qyapi.weixin.qq.com/cgi-bin";

    private final WeComProperties props;

    private final RestClient restClient = RestClient.create();

    // 直调 gettoken（真实凭据未配置时直接返回 null）
    @Override
    public String fetchAccessToken() {
        if (!props.configured()) {
            return null;
        }
        try {
            String body = restClient.get()
                    .uri(BASE_URL + "/gettoken?corpid={corpId}&corpsecret={secret}",
                            props.getCorpId(), props.getCorpSecret())
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            if (result.get("access_token") != null) {
                return String.valueOf(result.get("access_token"));
            }
            log.warn("企微 gettoken 失败: errcode={}, errmsg={}", result.get("errcode"), result.get("errmsg"));
            return null;
        } catch (Exception e) {
            log.warn("企微 gettoken 异常: {}", e.getMessage());
            return null;
        }
    }

    // 免登 code 换 userid（/cgi-bin/auth/getuserinfo）
    @Override
    public String code2user(String accessToken, String code) {
        try {
            String body = restClient.get()
                    .uri(BASE_URL + "/auth/getuserinfo?access_token={token}&code={code}", accessToken, code)
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            Object userid = result.get("userid");
            if (userid != null) {
                return String.valueOf(userid);
            }
            log.warn("企微 code2user 失败: errcode={}, errmsg={}", result.get("errcode"), result.get("errmsg"));
            return null;
        } catch (Exception e) {
            log.warn("企微 code2user 异常: {}", e.getMessage());
            return null;
        }
    }

    // 发送应用文本消息（msgtype=text）
    @Override
    public boolean sendMessage(String accessToken, String toWecomUserId, String content) {
        try {
            String body = restClient.post()
                    .uri(BASE_URL + "/message/send?access_token={token}", accessToken)
                    .body(Map.of(
                            "touser", toWecomUserId,
                            "msgtype", "text",
                            "agentid", props.getAgentId(),
                            "text", Map.of("content", content)))
                    .retrieve()
                    .body(String.class);
            Map<String, Object> result = JsonUtil.readMap(body == null ? "{}" : body);
            Object errcode = result.get("errcode");
            boolean ok = errcode instanceof Number number && number.intValue() == 0;
            if (!ok) {
                log.warn("企微消息发送失败: errcode={}, errmsg={}", errcode, result.get("errmsg"));
            }
            return ok;
        } catch (Exception e) {
            log.warn("企微消息发送异常: {}", e.getMessage());
            return false;
        }
    }
}
