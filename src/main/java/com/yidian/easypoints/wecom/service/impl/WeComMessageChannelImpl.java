package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.notification.util.MessageFormatter;
import com.yidian.easypoints.wecom.config.WeComProperties;
import com.yidian.easypoints.wecom.service.WeComClient;
import com.yidian.easypoints.wecom.service.WeComTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

// 企微消息派发通道（Common 解耦接口的实现，@Primary 供 Notification 注入）
// 派发语义：未配置凭据=mock_sent 直接成功；WECOM_MOCK_FAIL=恒失败（联调重试链路）；已配置=真实发送
@Slf4j
@Primary
@Service
@RequiredArgsConstructor
public class WeComMessageChannelImpl implements com.yidian.easypoints.common.service.WeComMessageChannel {

    private final WeComClient weComClient;

    private final WeComTokenService weComTokenService;

    private final EmployeeMapper employeeMapper;

    private final WeComProperties props;

    // 派发一条应用消息（内容=格式化后的标题+摘要）
    @Override
    public boolean send(long employeeId, String type, String payloadJson) {
        if (props.isMockFail()) {
            return false;
        }
        if (!props.configured()) {
            // mock_sent：未配置真实凭据视为派发成功
            return true;
        }
        EmployeeEntity employee = employeeMapper.selectById(employeeId);
        if (employee == null) {
            log.warn("消息派发目标员工不存在: employeeId={}", employeeId);
            return false;
        }
        String accessToken = weComTokenService.accessToken();
        if (accessToken == null) {
            return false;
        }
        // 组装临时消息实体复用统一格式化（标题 + 摘要）
        MessageOutboxEntity temp = new MessageOutboxEntity();
        temp.setId(0L);
        temp.setEmployeeId(employeeId);
        temp.setType(type);
        temp.setPayload(payloadJson);
        temp.setStatus("pending");
        var formatted = MessageFormatter.format(temp);
        String content = formatted.getTitle() + "\n" + formatted.getSummary();
        return weComClient.sendMessage(accessToken, employee.getWecomUserId(), content);
    }
}
