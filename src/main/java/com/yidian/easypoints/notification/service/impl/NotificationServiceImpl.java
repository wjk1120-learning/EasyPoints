package com.yidian.easypoints.notification.service.impl;

import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.notification.pojo.vo.MessageVo;
import com.yidian.easypoints.notification.service.NotificationService;
import com.yidian.easypoints.notification.util.MessageFormatter;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

// 员工通知中心实现：列表展示含 failed（statusText=发送失败）；未读数口径 = read_at IS NULL 且 status≠failed
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final MessageOutboxMapper messageOutboxMapper;

    // 我的消息分页
    @Override
    public PageResult<MessageVo> myList(long employeeId, boolean unreadOnly, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        List<MessageVo> rows = messageOutboxMapper
                .selectByEmployeePage(employeeId, unreadOnly, window.offset(), window.pageSize())
                .stream().map(MessageFormatter::format).toList();
        return PageResult.of(messageOutboxMapper.countByEmployee(employeeId, unreadOnly), rows);
    }

    // 单条已读
    @Override
    public MessageVo markRead(long employeeId, long messageId) {
        if (messageOutboxMapper.markRead(messageId, employeeId, Instant.now()) == 0) {
            throw BusinessException.notFound("消息不存在");
        }
        return MessageFormatter.format(messageOutboxMapper.selectById(messageId));
    }

    // 全部已读
    @Override
    public long markAllRead(long employeeId) {
        return messageOutboxMapper.markAllRead(employeeId, Instant.now());
    }
}
