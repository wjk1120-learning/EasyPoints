package com.yidian.easypoints.auth.config;

import com.yidian.easypoints.auth.interceptor.AdminAuthInterceptor;
import com.yidian.easypoints.auth.interceptor.CurrentAdminArgumentResolver;
import com.yidian.easypoints.auth.interceptor.CurrentEmployeeArgumentResolver;
import com.yidian.easypoints.auth.interceptor.EmployeeAuthInterceptor;
import com.yidian.easypoints.common.config.CorsProperties;
import com.yidian.easypoints.common.interceptor.AccessLogInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

// Web 装配：双端鉴权拦截器 + 身份参数解析器 + CORS 白名单
// 拦截范围保持 /admin/** 与 /miniapp/** 前缀制，禁止改成 /**——/error 转发不带 token，通配拦截会把无 token 的 404 污染成 401
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final AdminAuthInterceptor adminAuthInterceptor;

    private final EmployeeAuthInterceptor employeeAuthInterceptor;

    private final CurrentAdminArgumentResolver currentAdminArgumentResolver;

    private final CurrentEmployeeArgumentResolver currentEmployeeArgumentResolver;

    private final CorsProperties corsProperties;

    private final AccessLogInterceptor accessLogInterceptor;

    // 注册拦截器（访问日志最先：鉴权拒绝路径同样输出访问日志；排除各端 login/refresh；OPTIONS 预检在拦截器内部放行）
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(accessLogInterceptor)
                .addPathPatterns("/admin/**", "/miniapp/**");
        registry.addInterceptor(adminAuthInterceptor)
                .addPathPatterns("/admin/**")
                .excludePathPatterns("/admin/auth/login", "/admin/auth/refresh");
        registry.addInterceptor(employeeAuthInterceptor)
                .addPathPatterns("/miniapp/**")
                .excludePathPatterns("/miniapp/auth/login", "/miniapp/auth/refresh");
    }

    // 注册身份参数解析器
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(currentAdminArgumentResolver);
        resolvers.add(currentEmployeeArgumentResolver);
    }

    // CORS：默认同源部署不开跨域；分离部署时按白名单放行（预检由 Spring CORS 处理，先于拦截器）
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String origins = corsProperties.getAllowedOrigins();
        if (origins == null || origins.isBlank()) {
            return;
        }
        List<String> originList = Arrays.stream(origins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        if (originList.isEmpty()) {
            return;
        }
        registry.addMapping("/**")
                .allowedOrigins(originList.toArray(new String[0]))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("content-type", "authorization", "x-admin-id", "x-employee-id");
    }
}
