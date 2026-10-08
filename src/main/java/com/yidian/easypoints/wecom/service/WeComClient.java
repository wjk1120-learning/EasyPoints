package com.yidian.easypoints.wecom.service;

// 企微开放接口客户端：access_token 获取、免登 code 换 userid、应用消息发送
// 仅负责 HTTP 调用与错误码判定；token 缓存与互斥在 WeComTokenService
public interface WeComClient {

    // 直调 gettoken 获取 access_token（无缓存；失败返回 null，不外抛）
    String fetchAccessToken();

    // 免登 code 换企微 userid（getuserinfo）；失败返回 null
    String code2user(String accessToken, String code);

    // 发送应用文本消息；返回是否成功
    boolean sendMessage(String accessToken, String toWecomUserId, String content);
}
