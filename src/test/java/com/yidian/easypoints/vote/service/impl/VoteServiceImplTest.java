package com.yidian.easypoints.vote.service.impl;

import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.VoteMapper;
import com.yidian.easypoints.mapper.VoteOptionMapper;
import com.yidian.easypoints.mapper.VoteParticipantMapper;
import com.yidian.easypoints.mapper.VoteSubmissionMapper;
import com.yidian.easypoints.vote.pojo.entity.VoteOptionEntity;
import com.yidian.easypoints.vote.pojo.vo.VoteListItemVo;
import com.yidian.easypoints.vote.pojo.vo.VoteParticipantNameVo;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// 投票列表行富化单测（前端联调反馈①④）：participantIds 回填、relatedLabel 友好文本、派生状态
class VoteServiceImplTest {

    private final VoteMapper voteMapper = mock(VoteMapper.class);

    private final VoteOptionMapper voteOptionMapper = mock(VoteOptionMapper.class);

    private final VoteParticipantMapper voteParticipantMapper = mock(VoteParticipantMapper.class);

    private final VoteSubmissionMapper voteSubmissionMapper = mock(VoteSubmissionMapper.class);

    private final TaskClaimMapper taskClaimMapper = mock(TaskClaimMapper.class);

    private final PointApplicationMapper pointApplicationMapper = mock(PointApplicationMapper.class);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);

    private final RedisLockService redisLockService = mock(RedisLockService.class);

    private final VoteServiceImpl service = new VoteServiceImpl(voteMapper, voteOptionMapper,
            voteParticipantMapper, voteSubmissionMapper, taskClaimMapper, pointApplicationMapper,
            operationLogMapper, redisLockService);

    // 列表行桩（task_claim 关联）
    private static VoteListItemVo row() {
        VoteListItemVo row = new VoteListItemVo();
        row.setId(11L);
        row.setTitle("月度之星评选");
        row.setVoteType("single");
        row.setBizType("task_claim");
        row.setBizId(88L);
        row.setStartAt(Instant.now().minusSeconds(3600));
        row.setEndAt(Instant.now().plusSeconds(3600));
        return row;
    }

    @Test
    void adminPage_enrichesParticipantIdsNamesOptionsAndRelatedLabel() {
        when(voteMapper.selectPageAdmin(any())).thenReturn(List.of(row()));
        when(voteMapper.countPageAdmin(any())).thenReturn(1L);
        VoteOptionEntity option = new VoteOptionEntity();
        option.setId(101L);
        option.setVoteId(11L);
        option.setContent("张三");
        option.setSort(0);
        when(voteOptionMapper.selectByVoteIds(anyList())).thenReturn(List.of(option));
        when(voteParticipantMapper.selectNamesByVoteIds(anyList())).thenReturn(List.of(
                participant(11L, 1L, "张三"), participant(11L, 2L, "李四")));
        TaskClaimVo claim = new TaskClaimVo();
        claim.setId(88L);
        claim.setTaskId(7L);
        claim.setTaskName("整理客户回访文档");
        when(taskClaimMapper.selectVoByIds(anyList())).thenReturn(List.of(claim));

        PageResult<VoteListItemVo> result = service.adminPage(null, null, 1, 50);

        VoteListItemVo enriched = result.getRows().get(0);
        // 反馈①：参与人 ID 列表（编辑投票回填选人框）
        assertEquals(List.of(1L, 2L), enriched.getParticipantIds());
        assertEquals(List.of("张三", "李四"), enriched.getParticipantNames());
        // 选项与派生状态
        assertEquals(1, enriched.getOptions().size());
        assertEquals("张三", enriched.getOptions().get(0).getText());
        assertEquals("in_progress", enriched.getStatus());
        // 反馈④：关联业务标签友好文本
        assertEquals("任务 #7 · 整理客户回访文档", enriched.getRelatedLabel());
    }

    @Test
    void adminPage_plainVote_relatedLabelNull() {
        VoteListItemVo plain = row();
        plain.setBizType(null);
        plain.setBizId(null);
        when(voteMapper.selectPageAdmin(any())).thenReturn(List.of(plain));
        when(voteMapper.countPageAdmin(any())).thenReturn(1L);
        lenient().when(voteOptionMapper.selectByVoteIds(anyList())).thenReturn(List.of());
        lenient().when(voteParticipantMapper.selectNamesByVoteIds(anyList())).thenReturn(List.of());

        PageResult<VoteListItemVo> result = service.adminPage(null, null, 1, 50);

        assertNull(result.getRows().get(0).getRelatedLabel());
        assertEquals(List.of(), result.getRows().get(0).getParticipantIds());
    }

    // 参与人行桩
    private static VoteParticipantNameVo participant(long voteId, long employeeId, String name) {
        VoteParticipantNameVo vo = new VoteParticipantNameVo();
        vo.setVoteId(voteId);
        vo.setEmployeeId(employeeId);
        vo.setEmployeeName(name);
        return vo;
    }
}
