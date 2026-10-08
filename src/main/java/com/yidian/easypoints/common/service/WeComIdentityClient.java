package com.yidian.easypoints.common.service;

// 企微身份客户端（跨模块解耦接口：Auth 依赖本接口，实现留在 WeCom 模块）
public interface WeComIdentityClient {

    // 免登 code 换企微 userid（gettoken + code2user）；失败统一抛 401 员工不存在（不自动创建）
    String code2user(String code);
}
