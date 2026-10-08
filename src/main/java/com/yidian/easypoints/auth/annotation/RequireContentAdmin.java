package com.yidian.easypoints.auth.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 内容管理类权限（仅 super_admin/hr_admin）：由管理端拦截器读 HandlerMethod 注解校验，不走 AOP（避开切面自调用失效）
// 礼品/任务/规则/投票等管理接口标注；department_admin 命中时按 msg 返回 403
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireContentAdmin {

    // 越权文案（礼品=无权操作礼品；任务/规则/投票=无权操作）
    String msg() default "无权操作";
}
