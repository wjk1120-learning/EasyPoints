package com.yidian.easypoints.auth.config;

import com.yidian.easypoints.auth.filter.DevHeaderIdentityFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

// dev 专属 Web 装配：注册 header 冒充过滤器（prod 类路径不加载，杜绝后门进入生产）
@Profile("dev")
@Configuration
public class DevAuthConfig {

    // 冒充过滤器仅挂 /admin/* 与 /miniapp/*（拦截器按属性识别 dev 身份）
    @Bean
    public FilterRegistrationBean<DevHeaderIdentityFilter> devHeaderIdentityFilter() {
        FilterRegistrationBean<DevHeaderIdentityFilter> registration = new FilterRegistrationBean<>(new DevHeaderIdentityFilter());
        registration.addUrlPatterns("/admin/*", "/miniapp/*");
        registration.setOrder(Integer.MIN_VALUE);
        return registration;
    }
}
