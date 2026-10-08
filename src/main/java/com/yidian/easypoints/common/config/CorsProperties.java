package com.yidian.easypoints.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

// 跨域白名单配置（easypoints.cors）
// 默认空=同源部署不开跨域；分离部署时按白名单放行且预检在鉴权拦截器之前放行
@Data
@ConfigurationProperties("easypoints.cors")
public class CorsProperties {

    // 跨域白名单（逗号分隔；空=同源部署）
    private String allowedOrigins = "";
}
