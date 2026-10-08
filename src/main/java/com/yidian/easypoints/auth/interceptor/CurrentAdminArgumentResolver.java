package com.yidian.easypoints.auth.interceptor;

import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.stereotype.Component;

// @CurrentAdmin 参数解析：从 request attribute 取出拦截器装载的管理端身份
@Component
public class CurrentAdminArgumentResolver implements HandlerMethodArgumentResolver {

    // 支持标注 @CurrentAdmin 的 AdminIdentity 参数
    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentAdmin.class)
                && AdminIdentity.class.isAssignableFrom(parameter.getParameterType());
    }

    // 取出拦截器装载的身份
    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        return webRequest.getAttribute(AdminAuthInterceptor.ATTR_CURRENT_ADMIN, NativeWebRequest.SCOPE_REQUEST);
    }
}
