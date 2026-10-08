package com.yidian.easypoints.notification.service;

import com.yidian.easypoints.notification.pojo.vo.MessageVo;
import com.yidian.easypoints.common.response.PageResult;

// 员工通知中心：列表（含 failed 展示）、单条已读、全部已读
public interface NotificationService {

    // 我的消息分页（id 倒序；unreadOnly=true 仅未读且排除 failed）
    PageResult<MessageVo> myList(long employeeId, boolean unreadOnly, Integer page, Integer pageSize);

    // 标记单条已读（非本人/不存在 → 404 消息不存在）
    MessageVo markRead(long employeeId, long messageId);

    // 全部已读（返回更新条数）
    long markAllRead(long employeeId);
}
