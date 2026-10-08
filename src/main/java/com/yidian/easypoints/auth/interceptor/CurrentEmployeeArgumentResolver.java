package com.yidian.easypoints.auth.interceptor;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.stereotype.Component;

// @CurrentEmployee 参数解析：从 request attribute 取出拦截器装载的员工身份
@Component
public class CurrentEmployeeArgumentResolver implements HandlerMethodArgumentResolver {

    // 支持标注 @CurrentEmployee 的 EmployeeIdentity 参数
    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentEmployee.class)
                && EmployeeIdentity.class.isAssignableFrom(parameter.getParameterType());
    }

    // 取出拦截器装载的身份
    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        return webRequest.getAttribute(EmployeeAuthInterceptor.ATTR_CURRENT_EMPLOYEE, NativeWebRequest.SCOPE_REQUEST);
    }
}
