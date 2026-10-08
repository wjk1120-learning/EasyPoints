package com.yidian.easypoints.common.service;

// 企微消息派发通道（跨模块解耦接口：Notification 依赖本接口，实现留在 WeCom 模块）
public interface WeComMessageChannel {

    // 派发一条应用消息；返回是否成功（当前实现为 mock_sent，真实接入替换实现类即可）
    boolean send(long employeeId, String type, String payloadJson);
}
