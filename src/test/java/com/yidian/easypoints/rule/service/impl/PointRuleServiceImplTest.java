package com.yidian.easypoints.rule.service.impl;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.mapper.AdminMapper;
import com.yidian.easypoints.mapper.EmployeeMapper;
import com.yidian.easypoints.mapper.MessageOutboxMapper;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointRuleMapper;
import com.yidian.easypoints.notification.pojo.entity.MessageOutboxEntity;
import com.yidian.easypoints.rule.pojo.dto.RuleSaveDto;
import com.yidian.easypoints.rule.pojo.entity.PointRuleEntity;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 规则更新通知入队单测：对员工可见的规则变化（发布/已发布内容变更/保存生效内容）→ 全员 rule_update；
// 草稿编辑与内容未变的保存不通知（避免骚扰）。消息派发（通知中心展示 + 企微发送）复用 outbox 链路，此处只验入队。
class PointRuleServiceImplTest {

    private final PointRuleMapper pointRuleMapper = mock(PointRuleMapper.class);

    private final AdminMapper adminMapper = mock(AdminMapper.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final MessageOutboxMapper messageOutboxMapper = mock(MessageOutboxMapper.class);

    private final EmployeeMapper employeeMapper = mock(EmployeeMapper.class);

    private final PointRuleServiceImpl service = new PointRuleServiceImpl(
            pointRuleMapper, adminMapper, operationLogMapper, messageOutboxMapper, employeeMapper);

    private static final AdminIdentity ADMIN = new AdminIdentity(9L, "人事管理员", "hr_admin", null);

    private static PointRuleEntity rule(long id, String title, String content, int version, String status) {
        PointRuleEntity entity = new PointRuleEntity();
        entity.setId(id);
        entity.setTitle(title);
        entity.setContent(content);
        entity.setVersion(version);
        entity.setStatus(status);
        return entity;
    }

    private static RuleSaveDto saveDto(String title, String content, String status) {
        RuleSaveDto dto = new RuleSaveDto();
        dto.setTitle(title);
        dto.setContent(content);
        dto.setStatus(status);
        return dto;
    }

    @Test
    void updatePublishedContentChangeNotifiesAll() {
        PointRuleEntity current = rule(5L, "积分管理制度", "旧内容", 3, "published");
        when(pointRuleMapper.selectById(5L)).thenReturn(current);
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(76L, 77L));

        service.update(5L, saveDto("积分管理制度", "新内容", null), ADMIN);

        ArgumentCaptor<MessageOutboxEntity> captor = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(2)).insert(captor.capture());
        List<MessageOutboxEntity> outboxes = captor.getAllValues();
        assertEquals(List.of(76L, 77L), outboxes.stream().map(MessageOutboxEntity::getEmployeeId).toList());
        for (MessageOutboxEntity outbox : outboxes) {
            assertEquals("rule_update", outbox.getType());
            assertEquals("pending", outbox.getStatus());
            Map<String, Object> payload = JsonUtil.readMap(outbox.getPayload());
            assertEquals(5L, ((Number) payload.get("ruleId")).longValue());
            assertEquals("积分管理制度", payload.get("title"));
            assertEquals(4, ((Number) payload.get("version")).intValue());
            assertEquals("updated", payload.get("action"));
        }
    }

    @Test
    void updateDraftRuleDoesNotNotify() {
        // 草稿编辑对员工不可见：不入队
        PointRuleEntity current = rule(6L, "草稿规则", "旧", 1, "draft");
        when(pointRuleMapper.selectById(6L)).thenReturn(current);
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(76L));

        service.update(6L, saveDto("草稿规则", "新", null), ADMIN);

        verify(messageOutboxMapper, never()).insert(any());
    }

    @Test
    void updateWithoutContentChangeDoesNotNotify() {
        // 仅改状态/重复保存：内容未变不通知
        PointRuleEntity current = rule(5L, "积分管理制度", "内容", 3, "published");
        when(pointRuleMapper.selectById(5L)).thenReturn(current);
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(76L));

        service.update(5L, saveDto("积分管理制度", "内容", "published"), ADMIN);

        verify(messageOutboxMapper, never()).insert(any());
    }

    @Test
    void publishNotifiesWithPublishedAction() {
        PointRuleEntity current = rule(7L, "考勤规则", "内容", 2, "draft");
        when(pointRuleMapper.selectById(7L)).thenReturn(current);
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(76L, 77L, 78L));

        service.publish(7L, ADMIN);

        ArgumentCaptor<MessageOutboxEntity> captor = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(3)).insert(captor.capture());
        for (MessageOutboxEntity outbox : captor.getAllValues()) {
            Map<String, Object> payload = JsonUtil.readMap(outbox.getPayload());
            assertEquals("published", payload.get("action"));
            assertEquals("考勤规则", payload.get("title"));
        }
    }

    @Test
    void saveContentChangeNotifiesAndUnchangedSkips() {
        PointRuleEntity current = rule(5L, "积分管理制度", "旧内容", 3, "published");
        when(pointRuleMapper.selectPublished()).thenReturn(List.of(current));
        when(pointRuleMapper.selectById(5L)).thenReturn(current);
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(76L));

        // 内容未变：只保存不通知
        service.saveContent(ADMIN, "旧内容");
        verify(messageOutboxMapper, never()).insert(any());

        // 内容变化：通知（version 递增 + action=updated）
        service.saveContent(ADMIN, "新内容");
        ArgumentCaptor<MessageOutboxEntity> captor = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(1)).insert(captor.capture());
        MessageOutboxEntity outbox = captor.getValue();
        assertEquals(76L, outbox.getEmployeeId());
        Map<String, Object> payload = JsonUtil.readMap(outbox.getPayload());
        assertEquals("updated", payload.get("action"));
        assertEquals(4, ((Number) payload.get("version")).intValue());
    }

    @Test
    void saveContentFirstCreateNotifiesPublished() {
        // 无任何已发布规则时首次保存：即发布，action=published；stub insert 回填主键（模拟 useGeneratedKeys）
        when(pointRuleMapper.selectPublished()).thenReturn(List.of());
        when(employeeMapper.selectActiveIds()).thenReturn(List.of(76L));
        doAnswer(invocation -> {
            PointRuleEntity entity = invocation.getArgument(0);
            entity.setId(50L);
            return 1;
        }).when(pointRuleMapper).insert(any(PointRuleEntity.class));

        service.saveContent(ADMIN, "首版内容");

        ArgumentCaptor<MessageOutboxEntity> captor = ArgumentCaptor.forClass(MessageOutboxEntity.class);
        verify(messageOutboxMapper, times(1)).insert(captor.capture());
        Map<String, Object> payload = JsonUtil.readMap(captor.getValue().getPayload());
        assertEquals("published", payload.get("action"));
        assertEquals("积分规则", payload.get("title"));
        assertEquals(50L, ((Number) payload.get("ruleId")).longValue());
        assertTrue(((Number) payload.get("version")).intValue() >= 1);
    }
}
