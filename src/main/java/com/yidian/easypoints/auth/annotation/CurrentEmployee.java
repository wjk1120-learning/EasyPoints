package com.yidian.easypoints.auth.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 员工端当前身份注入：参数类型 EmployeeIdentity，由参数解析器从请求属性取出（拦截器已校验令牌与在职状态）
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentEmployee {
}
