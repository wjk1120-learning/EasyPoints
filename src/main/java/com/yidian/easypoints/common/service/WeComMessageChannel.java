package com.yidian.easypoints.common.service;

// 企微消息派发通道（跨模块解耦接口：Notification 依赖本接口，实现留在 WeCom 模块）
public interface WeComMessageChannel {

    // 派发结果（errcode=0 即成功；errcode=-1 表示本地前置失败/异常，非企微返回；errmsg 原始信息）
    record SendResult(boolean ok, int errcode, String errmsg) {

        public static SendResult success() {
            return new SendResult(true, 0, "");
        }

        public static SendResult fail(int errcode, String errmsg) {
            return new SendResult(false, errcode, errmsg);
        }
    }

    // 派发一条应用消息；返回结果含错误码/错误信息（供 outbox 死信归因落库）
    SendResult send(long employeeId, String type, String payloadJson);
}
