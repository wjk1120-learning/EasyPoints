package com.yidian.easypoints.notification.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.common.response.PageResult;

import java.util.List;
import java.util.Map;

// outbox 运维与派发：管理端查询/meta/人工重试 + worker 派发主流程
public interface OutboxService {

    // 单条派发失败项（id + 错误）
    record FailedItem(long id, String error) {}

    // 一轮派发结果（sent=派发成功的消息；failed=派发失败的消息）
    record DispatchReport(List<MessageOutboxEntity> sent, List<FailedItem> failed) {}

    // 派发一轮（事务内：回收超时 → SKIP LOCKED 认领 → 逐条派发 → 状态回写）
    DispatchReport dispatchOnce();

    // 管理端 outbox 分页（辖内裁剪）
    PageResult<MessageOutboxEntity> adminPage(AdminIdentity admin, String status, String type, Long employeeId,
                                              Integer page, Integer pageSize);

    // outbox 元信息（types 计数聚合 + worker 配置）
    Map<String, Object> meta();

    // 人工重试单条（仅辖内员工的消息；404 消息不存在）
    MessageOutboxEntity retryOne(AdminIdentity admin, long id);

    // 批量重试 failed（可选 type/employeeId；辖内裁剪；返回更新条数）
    long retryFailed(AdminIdentity admin, String type, Long employeeId);
}
