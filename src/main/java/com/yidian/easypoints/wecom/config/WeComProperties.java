package com.yidian.easypoints.wecom.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 企微对接配置（easypoints.wecom）：免登与真实消息派发；未配置时走 mock 链路
@Data
@ConfigurationProperties("easypoints.wecom")
public class WeComProperties {

    // 企业 ID（未配置=联调 mock 模式）
    private String corpId = "";

    // 应用 AgentId
    private String agentId = "";

    // 应用 Secret（只走环境变量，严禁入库/日志）
    private String corpSecret = "";

    // 联调模拟派发失败（true 时消息通道恒返回失败）
    private boolean mockFail = false;

    // 是否已配置真实凭据
    public boolean configured() {
        return corpId != null && !corpId.isBlank()
                && agentId != null && !agentId.isBlank()
                && corpSecret != null && !corpSecret.isBlank();
    }
}
