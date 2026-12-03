package com.yidian.easypoints.wecom.service.impl;

import com.yidian.easypoints.common.pojo.entity.EmployeeEntity;
import com.yidian.easypoints.common.service.WeComMessageChannel;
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
// 派发语义：未配置凭据=mock 直接成功（联调链路）；WECOM_MOCK_FAIL=恒失败（联调重试链路）；已配置=真实发送
@Slf4j
@Primary
@Service
@RequiredArgsConstructor
public class WeComMessageChannelImpl implements WeComMessageChannel {

    private final WeComClient weComClient;

    private final WeComTokenService weComTokenService;

    private final EmployeeMapper employeeMapper;

    private final WeComProperties props;

    // 派发一条应用消息（内容=格式化后的标题+摘要）；结果含 errcode/errmsg 供死信归因
    @Override
    public SendResult send(long employeeId, String type, String payloadJson) {
        if (props.isMockFail()) {
            return SendResult.fail(-1, "WECOM_MOCK_FAIL=true 模拟派发失败");
        }
        if (!props.configured()) {
            // mock 链路：未配置真实凭据视为派发成功（联调环境）
            return SendResult.success();
        }
        EmployeeEntity employee = employeeMapper.selectById(employeeId);
        if (employee == null) {
            log.warn("消息派发目标员工不存在: employeeId={}", employeeId);
            return SendResult.fail(-1, "目标员工不存在: employeeId=" + employeeId);
        }
        String accessToken = weComTokenService.accessToken();
        if (accessToken == null) {
            return SendResult.fail(-1, "获取 access_token 失败（凭据无效或企微接口异常）");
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
