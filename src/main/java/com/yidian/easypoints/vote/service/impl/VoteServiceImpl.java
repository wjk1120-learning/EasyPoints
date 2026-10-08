package com.yidian.easypoints.vote.service.impl;

import tools.jackson.core.type.TypeReference;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.exception.BusinessException;
import com.yidian.easypoints.common.service.RedisLockService;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.PageUtil;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.VoteMapper;
import com.yidian.easypoints.mapper.VoteOptionMapper;
import com.yidian.easypoints.mapper.VoteParticipantMapper;
import com.yidian.easypoints.mapper.VoteSubmissionMapper;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.vote.enums.VoteDerivedStatus;
import com.yidian.easypoints.vote.enums.VoteType;
import com.yidian.easypoints.vote.pojo.dto.VoteAdminQuery;
import com.yidian.easypoints.vote.pojo.dto.VoteCreateDto;
import com.yidian.easypoints.vote.pojo.dto.VoteSubmitDto;
import com.yidian.easypoints.vote.pojo.dto.VoteUpdateDto;
import com.yidian.easypoints.vote.pojo.entity.VoteEntity;
import com.yidian.easypoints.vote.pojo.entity.VoteOptionEntity;
import com.yidian.easypoints.vote.pojo.entity.VoteParticipantEntity;
import com.yidian.easypoints.vote.pojo.entity.VoteSubmissionEntity;
import com.yidian.easypoints.vote.pojo.vo.VoteDetailVo;
import com.yidian.easypoints.vote.pojo.vo.VoteListItemVo;
import com.yidian.easypoints.vote.pojo.vo.VoteOptionCountVo;
import com.yidian.easypoints.vote.pojo.vo.VoteStatisticsVo;
import com.yidian.easypoints.vote.pojo.vo.VoteSubmissionDetailVo;
import com.yidian.easypoints.vote.service.VoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 投票实现：状态全为派生值；编辑仅限未开始（选项先删后建是全库唯一物理 DELETE 业务例外）
@Service
@RequiredArgsConstructor
public class VoteServiceImpl implements VoteService {

    private final VoteMapper voteMapper;

    private final VoteOptionMapper voteOptionMapper;

    private final VoteParticipantMapper voteParticipantMapper;

    private final VoteSubmissionMapper voteSubmissionMapper;

    private final OperationLogMapper operationLogMapper;

    private final RedisLockService redisLockService;

    // 管理端投票分页
    @Override
    public PageResult<VoteListItemVo> adminPage(String keyword, String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        VoteAdminQuery query = new VoteAdminQuery();
        query.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
        query.setDerivedStatus(status);
        query.setNow(Instant.now());
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        return PageResult.of(voteMapper.countPageAdmin(query), voteMapper.selectPageAdmin(query));
    }

    // 创建投票
    @Override
    @Transactional
    public VoteEntity create(AdminIdentity admin, VoteCreateDto dto) {
        validate(dto == null ? null : dto.getTitle(), dto == null ? null : dto.getOptions(),
                dto == null ? null : dto.getStartAt(), dto == null ? null : dto.getEndAt(),
                dto == null ? null : dto.getParticipantIds());
        VoteType type = VoteType.fromCode(dto.getVoteType());
        if (type == null || (dto.getBizType() != null && !"task_claim".equals(dto.getBizType())
                && !"point_application".equals(dto.getBizType()))) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        VoteEntity vote = new VoteEntity();
        vote.setTitle(dto.getTitle().trim());
        vote.setDescription(dto.getDescription());
        vote.setVoteType(type.getCode());
        vote.setBizType(dto.getBizType());
        vote.setBizId(dto.getBizId());
        vote.setStartAt(dto.getStartAt());
        vote.setEndAt(dto.getEndAt());
        vote.setCreatedBy(admin.id());
        voteMapper.insert(vote);
        replaceOptionsAndParticipants(vote.getId(), dto.getOptions(), dto.getParticipantIds());
        log("vote.created", String.valueOf(admin.id()), Map.of("voteId", vote.getId(), "title", vote.getTitle()));
        return vote;
    }

    // 编辑投票（仅未开始）
    @Override
    @Transactional
    public VoteEntity update(AdminIdentity admin, long id, VoteUpdateDto dto) {
        VoteEntity vote = requireVote(id);
        if (VoteDerivedStatus.derive(vote, Instant.now()) != VoteDerivedStatus.PENDING) {
            throw BusinessException.badRequest("投票已开始，不可编辑");
        }
        validate(dto == null ? null : dto.getTitle(), dto == null ? null : dto.getOptions(),
                dto == null ? null : dto.getStartAt(), dto == null ? null : dto.getEndAt(),
                dto == null ? null : dto.getParticipantIds());
        vote.setTitle(dto.getTitle().trim());
        vote.setDescription(dto.getDescription());
        vote.setStartAt(dto.getStartAt());
        vote.setEndAt(dto.getEndAt());
        voteMapper.update(vote);
        replaceOptionsAndParticipants(id, dto.getOptions(), dto.getParticipantIds());
        log("vote.updated", String.valueOf(admin.id()), Map.of("voteId", id, "title", vote.getTitle()));
        return voteMapper.selectById(id);
    }

    // 手动关闭
    @Override
    @Transactional
    public VoteEntity close(AdminIdentity admin, long id) {
        requireVote(id);
        voteMapper.updateClosedAt(id, Instant.now());
        log("vote.closed", String.valueOf(admin.id()), Map.of("voteId", id));
        return voteMapper.selectById(id);
    }

    // 统计（SQL 聚合：参与人数/提交数/JSON_TABLE 选项计数/按人明细）
    @Override
    public VoteStatisticsVo statistics(long id) {
        VoteEntity vote = requireVote(id);
        if (VoteDerivedStatus.derive(vote, Instant.now()) == VoteDerivedStatus.PENDING) {
            throw BusinessException.badRequest("投票未开始");
        }
        long total = voteParticipantMapper.countByVoteId(id);
        long submitted = voteSubmissionMapper.countByVoteId(id);
        VoteStatisticsVo vo = new VoteStatisticsVo();
        vo.setTotal(total);
        vo.setSubmitted(submitted);
        vo.setRate(percent(submitted, total));
        // 选项计数（含零票选项）
        Map<Long, Long> counts = new HashMap<>();
        for (VoteOptionCountVo count : voteSubmissionMapper.countOptionByVoteId(id)) {
            counts.put(count.getOptionId(), count.getCount());
        }
        List<VoteStatisticsVo.OptionStat> options = new ArrayList<>();
        for (VoteOptionEntity option : voteOptionMapper.selectByVoteId(id)) {
            VoteStatisticsVo.OptionStat stat = new VoteStatisticsVo.OptionStat();
            stat.setOptionId(option.getId());
            stat.setContent(option.getContent());
            stat.setCount(counts.getOrDefault(option.getId(), 0L));
            stat.setPercent(percent(stat.getCount(), submitted));
            options.add(stat);
        }
        vo.setOptions(options);
        List<VoteStatisticsVo.Detail> details = new ArrayList<>();
        for (VoteSubmissionDetailVo row : voteSubmissionMapper.selectDetailsByVoteId(id)) {
            VoteStatisticsVo.Detail detail = new VoteStatisticsVo.Detail();
            detail.setEmployeeId(row.getEmployeeId());
            detail.setEmployeeName(row.getEmployeeName());
            detail.setOptionIds(parseOptionIds(row.getOptionIds()));
            detail.setSubmittedAt(row.getSubmittedAt());
            details.add(detail);
        }
        vo.setDetails(details);
        return vo;
    }

    // 员工端"我的投票"
    @Override
    public PageResult<VoteListItemVo> miniappPage(long employeeId, String scope, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        String resolvedScope = "history".equals(scope) ? "history" : "pending";
        return PageResult.of(
                voteParticipantMapper.countPageByEmployee(employeeId, resolvedScope, Instant.now()),
                voteParticipantMapper.selectPageByEmployee(employeeId, resolvedScope, Instant.now(),
                        window.offset(), window.pageSize()));
    }

    // 员工端详情（非参与者 404）
    @Override
    public VoteDetailVo detail(long employeeId, long voteId) {
        VoteEntity vote = requireParticipantVote(employeeId, voteId);
        VoteDetailVo vo = new VoteDetailVo();
        vo.setId(vote.getId());
        vo.setTitle(vote.getTitle());
        vo.setDescription(vote.getDescription());
        vo.setBizType(vote.getBizType());
        vo.setBizId(vote.getBizId());
        vo.setVoteType(vote.getVoteType());
        vo.setStartAt(vote.getStartAt());
        vo.setEndAt(vote.getEndAt());
        vo.setClosedAt(vote.getClosedAt());
        vo.setStatus(VoteDerivedStatus.derive(vote, Instant.now()).getCode());
        VoteSubmissionEntity mine = voteSubmissionMapper.selectByVoteAndEmployee(voteId, employeeId);
        vo.setSubmittedByMe(mine != null);
        if (mine != null) {
            vo.setMyOptionIds(parseOptionIds(mine.getOptionIds()));
            vo.setMySubmittedAt(mine.getSubmittedAt());
        }
        vo.setOptions(voteOptionMapper.selectByVoteId(voteId).stream().map(option -> {
            VoteDetailVo.OptionItem item = new VoteDetailVo.OptionItem();
            item.setId(option.getId());
            item.setContent(option.getContent());
            item.setSort(option.getSort());
            return item;
        }).toList());
        return vo;
    }

    // 员工端提交（一人一票；幂等锁；uk 兜底）
    @Override
    @Transactional
    public Instant submit(long employeeId, long voteId, VoteSubmitDto dto) {
        VoteEntity vote = requireParticipantVote(employeeId, voteId);
        switch (VoteDerivedStatus.derive(vote, Instant.now())) {
            case PENDING -> throw BusinessException.badRequest("投票未开始");
            case CLOSED -> throw BusinessException.badRequest("投票已结束，无法提交");
            case ACTIVE -> { /* 进行中可提交 */ }
        }
        List<Long> optionIds = dto == null ? null : dto.getOptionIds();
        if (optionIds == null || optionIds.isEmpty()) {
            throw BusinessException.badRequest("请选择投票选项");
        }
        List<Long> distinct = optionIds.stream().distinct().toList();
        // 选项均属该投票（去重后比对数量）
        if (voteOptionMapper.countByIdsInVote(voteId, distinct) != distinct.size()) {
            throw BusinessException.badRequest("投票选项无效");
        }
        if (VoteType.SINGLE.getCode().equals(vote.getVoteType()) && distinct.size() != 1) {
            throw BusinessException.badRequest("该投票为单选，仅能选择1个选项");
        }
        // 幂等锁防双击（10s 窗口）；Redis 故障放行由 uk 兜底
        if (!redisLockService.tryAcquire("easypoints:idem:vote:" + employeeId + ":" + voteId, 10)) {
            throw BusinessException.badRequest("操作过于频繁，请勿重复提交");
        }
        VoteSubmissionEntity submission = new VoteSubmissionEntity();
        submission.setVoteId(voteId);
        submission.setEmployeeId(employeeId);
        submission.setOptionIds(JsonUtil.toJson(distinct));
        // 落库即回填提交时间：insert 不回读 DB 默认值，实体字段保持 null 会让响应 NPE
        submission.setSubmittedAt(Instant.now());
        try {
            voteSubmissionMapper.insert(submission);
        } catch (DuplicateKeyException e) {
            // uk_vs_vote_emp 冲突兜底（并发双击）
            throw BusinessException.badRequest("已提交过投票，不能重复提交");
        }
        log("vote.submitted", String.valueOf(employeeId),
                Map.of("voteId", voteId, "optionIds", distinct));
        return submission.getSubmittedAt();
    }

    // 校验：标题非空/选项≥2/start<end/参与人≥1（附录文案）
    private void validate(String title, List<VoteCreateDto.Option> options, Instant startAt, Instant endAt,
                          List<Long> participantIds) {
        if (title == null || title.isBlank()) {
            throw BusinessException.badRequest("投票标题不能为空");
        }
        if (options == null || options.size() < 2) {
            throw BusinessException.badRequest("投票至少需要2个选项");
        }
        for (VoteCreateDto.Option option : options) {
            if (option == null || option.getContent() == null || option.getContent().isBlank()) {
                throw BusinessException.badRequest("参数格式不合法");
            }
        }
        if (startAt == null || endAt == null) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        if (!startAt.isBefore(endAt)) {
            throw BusinessException.badRequest("开始时间不能晚于截止时间");
        }
        if (participantIds == null || participantIds.stream().distinct().toList().isEmpty()) {
            throw BusinessException.badRequest("请至少勾选1位参与人员");
        }
    }

    // 整体重建选项与参与人（编辑场景：先物理 DELETE 再批量插入——唯一例外，仅未开始零提交时发生）
    private void replaceOptionsAndParticipants(long voteId, List<VoteCreateDto.Option> options,
                                               List<Long> participantIds) {
        voteOptionMapper.deleteByVoteId(voteId);
        List<VoteOptionEntity> optionEntities = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            VoteCreateDto.Option option = options.get(i);
            VoteOptionEntity entity = new VoteOptionEntity();
            entity.setVoteId(voteId);
            entity.setContent(option.getContent().trim());
            entity.setSort(option.getSort() == null ? i : option.getSort());
            optionEntities.add(entity);
        }
        voteOptionMapper.insertBatch(optionEntities);
        voteParticipantMapper.deleteByVoteId(voteId);
        List<VoteParticipantEntity> participants = participantIds.stream().distinct().map(employeeId -> {
            VoteParticipantEntity entity = new VoteParticipantEntity();
            entity.setVoteId(voteId);
            entity.setEmployeeId(employeeId);
            return entity;
        }).toList();
        voteParticipantMapper.insertBatch(participants);
    }

    // 投票存在性校验
    private VoteEntity requireVote(long id) {
        VoteEntity vote = voteMapper.selectById(id);
        if (vote == null) {
            throw BusinessException.notFound("投票不存在");
        }
        return vote;
    }

    // 参与人读裁剪（非参与者 → 404 投票不存在）
    private VoteEntity requireParticipantVote(long employeeId, long voteId) {
        VoteEntity vote = requireVote(voteId);
        if (voteParticipantMapper.countByVoteAndEmployee(voteId, employeeId) == 0) {
            throw BusinessException.notFound("投票不存在");
        }
        return vote;
    }

    // 百分比（两位小数；分母 0 时为 0）
    private double percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return 0;
        }
        return Math.round(numerator * 10000.0 / denominator) / 100.0;
    }

    // option_ids JSON 数组解析
    private List<Long> parseOptionIds(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return JsonUtil.fromJson(json, new TypeReference<List<Long>>() {});
    }

    // 写操作日志
    private void log(String action, String actorId, Object payload) {
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(actorId);
        log.setAction(action);
        log.setPayload(JsonUtil.toJson(payload));
        operationLogMapper.insert(log);
    }
}
