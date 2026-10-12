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
import com.yidian.easypoints.application.pojo.entity.PointApplicationEntity;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.mapper.PointApplicationMapper;
import com.yidian.easypoints.mapper.TaskClaimMapper;
import com.yidian.easypoints.mapper.VoteMapper;
import com.yidian.easypoints.mapper.VoteOptionMapper;
import com.yidian.easypoints.mapper.VoteParticipantMapper;
import com.yidian.easypoints.mapper.VoteSubmissionMapper;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.task.pojo.vo.TaskClaimVo;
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
import com.yidian.easypoints.vote.pojo.vo.VoteParticipantNameVo;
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

    private final TaskClaimMapper taskClaimMapper;

    private final PointApplicationMapper pointApplicationMapper;

    private final OperationLogMapper operationLogMapper;

    private final RedisLockService redisLockService;

    // 管理端投票分页（status 接受文档值 not_started/in_progress/ended，兼容内部值；行内回填派生状态/选项/参与人姓名）
    @Override
    public PageResult<VoteListItemVo> adminPage(String keyword, String status, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        VoteAdminQuery query = new VoteAdminQuery();
        query.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
        VoteDerivedStatus derived = VoteDerivedStatus.fromDocCode(status);
        query.setDerivedStatus(derived == null ? status : derived.getCode());
        query.setNow(Instant.now());
        query.setOffset(window.offset());
        query.setSize(window.pageSize());
        List<VoteListItemVo> rows = voteMapper.selectPageAdmin(query);
        enrichRows(rows);
        return PageResult.of(voteMapper.countPageAdmin(query), rows);
    }

    // 创建投票
    @Override
    @Transactional
    public VoteEntity create(AdminIdentity admin, VoteCreateDto dto) {
        List<VoteCreateDto.Option> options = dto == null ? null : dto.normalizedOptions();
        validate(dto == null ? null : dto.getTitle(), options,
                dto == null ? null : dto.effectiveStartAt(), dto == null ? null : dto.effectiveEndAt(),
                dto == null ? null : dto.getParticipantIds());
        VoteType type = VoteType.fromCode(dto.getVoteType());
        String bizType = dto.effectiveBizType();
        if (type == null || (bizType != null && !"task_claim".equals(bizType) && !"point_application".equals(bizType))) {
            throw BusinessException.badRequest("参数格式不合法");
        }
        VoteEntity vote = new VoteEntity();
        vote.setTitle(dto.getTitle().trim());
        vote.setDescription(dto.getDescription());
        vote.setVoteType(type.getCode());
        vote.setBizType(bizType);
        vote.setBizId(dto.effectiveBizId());
        vote.setStartAt(dto.effectiveStartAt());
        vote.setEndAt(dto.effectiveEndAt());
        vote.setCreatedBy(admin.id());
        voteMapper.insert(vote);
        replaceOptionsAndParticipants(vote.getId(), options, dto.getParticipantIds());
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
        List<VoteCreateDto.Option> options = dto == null ? null : dto.normalizedOptions();
        validate(dto == null ? null : dto.getTitle(), options,
                dto == null ? null : dto.effectiveStartAt(), dto == null ? null : dto.effectiveEndAt(),
                dto == null ? null : dto.getParticipantIds());
        vote.setTitle(dto.getTitle().trim());
        vote.setDescription(dto.getDescription());
        vote.setStartAt(dto.effectiveStartAt());
        vote.setEndAt(dto.effectiveEndAt());
        voteMapper.update(vote);
        replaceOptionsAndParticipants(id, options, dto.getParticipantIds());
        log("vote.updated", String.valueOf(admin.id()), Map.of("voteId", id, "title", vote.getTitle()));
        return voteMapper.selectById(id);
    }

    // 手动关闭（已结束的投票关闭无意义，400 拦截）
    @Override
    @Transactional
    public VoteEntity close(AdminIdentity admin, long id) {
        VoteEntity vote = requireVote(id);
        if (VoteDerivedStatus.derive(vote, Instant.now()) == VoteDerivedStatus.CLOSED) {
            throw BusinessException.badRequest("投票已结束，无需关闭");
        }
        voteMapper.updateClosedAt(id, Instant.now());
        log("vote.closed", String.valueOf(admin.id()), Map.of("voteId", id));
        return voteMapper.selectById(id);
    }

    // 统计（SQL 聚合：参与人数/提交数/JSON_TABLE 选项计数/按人明细；参与率取 0-100 整数口径）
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
        vo.setRate(total <= 0 ? 0 : Math.round(submitted * 100.0 / total));
        // 选项计数（含零票选项）
        Map<Long, Long> counts = new HashMap<>();
        for (VoteOptionCountVo count : voteSubmissionMapper.countOptionByVoteId(id)) {
            counts.put(count.getOptionId(), count.getCount());
        }
        Map<Long, String> optionTexts = new HashMap<>();
        List<VoteStatisticsVo.OptionStat> options = new ArrayList<>();
        for (VoteOptionEntity option : voteOptionMapper.selectByVoteId(id)) {
            optionTexts.put(option.getId(), option.getContent());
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
            List<Long> optionIds = parseOptionIds(row.getOptionIds());
            detail.setOptionIds(optionIds);
            detail.setSelectedTexts(optionIds.stream()
                    .map(optionId -> optionTexts.getOrDefault(optionId, "#" + optionId)).toList());
            detail.setSubmittedAt(row.getSubmittedAt());
            details.add(detail);
        }
        vo.setDetails(details);
        return vo;
    }

    // 投票存在性校验（导出取标题用）
    @Override
    public VoteEntity requireVoteForExport(long id) {
        return requireVote(id);
    }

    // 列表行富化：派生状态（文档值）+ 选项 + 参与人 ID/姓名 + 关联业务标签（批量查询，无 N+1）
    private void enrichRows(List<VoteListItemVo> rows) {
        if (rows.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        for (VoteListItemVo row : rows) {
            VoteEntity derived = new VoteEntity();
            derived.setStartAt(row.getStartAt());
            derived.setEndAt(row.getEndAt());
            derived.setClosedAt(row.getClosedAt());
            row.setStatus(VoteDerivedStatus.derive(derived, now).docCode());
        }
        List<Long> voteIds = rows.stream().map(VoteListItemVo::getId).toList();
        Map<Long, List<VoteListItemVo.OptionItem>> optionsMap = new HashMap<>();
        for (VoteOptionEntity option : voteOptionMapper.selectByVoteIds(voteIds)) {
            VoteListItemVo.OptionItem item = new VoteListItemVo.OptionItem();
            item.setId(option.getId());
            item.setText(option.getContent());
            optionsMap.computeIfAbsent(option.getVoteId(), k -> new ArrayList<>()).add(item);
        }
        Map<Long, List<Long>> participantIdsMap = new HashMap<>();
        Map<Long, List<String>> namesMap = new HashMap<>();
        for (VoteParticipantNameVo participant : voteParticipantMapper.selectNamesByVoteIds(voteIds)) {
            participantIdsMap.computeIfAbsent(participant.getVoteId(), k -> new ArrayList<>())
                    .add(participant.getEmployeeId());
            namesMap.computeIfAbsent(participant.getVoteId(), k -> new ArrayList<>())
                    .add(participant.getEmployeeName());
        }
        // 关联业务标签：task_claim → 「任务 #id · 任务名」；point_application → 「申请 #id · 缘由摘要」
        Map<Long, TaskClaimVo> claimMap = loadRelatedClaims(rows);
        Map<Long, PointApplicationEntity> applicationMap = loadRelatedApplications(rows);
        for (VoteListItemVo row : rows) {
            row.setOptions(optionsMap.getOrDefault(row.getId(), List.of()));
            row.setParticipantIds(participantIdsMap.getOrDefault(row.getId(), List.of()));
            row.setParticipantNames(namesMap.getOrDefault(row.getId(), List.of()));
            row.setRelatedLabel(relatedLabel(row.getBizType(), row.getBizId(), claimMap, applicationMap));
        }
    }

    // 关联任务记录批量装载（仅 task_claim 关联的投票行需要）
    private Map<Long, TaskClaimVo> loadRelatedClaims(List<VoteListItemVo> rows) {
        List<Long> ids = rows.stream()
                .filter(row -> "task_claim".equals(row.getBizType()) && row.getBizId() != null)
                .map(VoteListItemVo::getBizId).distinct().toList();
        Map<Long, TaskClaimVo> map = new HashMap<>();
        if (!ids.isEmpty()) {
            for (TaskClaimVo claim : taskClaimMapper.selectVoByIds(ids)) {
                map.put(claim.getId(), claim);
            }
        }
        return map;
    }

    // 关联积分申请批量装载（仅 point_application 关联的投票行需要）
    private Map<Long, PointApplicationEntity> loadRelatedApplications(List<VoteListItemVo> rows) {
        List<Long> ids = rows.stream()
                .filter(row -> "point_application".equals(row.getBizType()) && row.getBizId() != null)
                .map(VoteListItemVo::getBizId).distinct().toList();
        Map<Long, PointApplicationEntity> map = new HashMap<>();
        if (!ids.isEmpty()) {
            for (PointApplicationEntity application : pointApplicationMapper.selectByIds(ids)) {
                map.put(application.getId(), application);
            }
        }
        return map;
    }

    // 关联业务标签文本（无关联或目标已删返回 null）
    private String relatedLabel(String bizType, Long bizId, Map<Long, TaskClaimVo> claimMap,
                                Map<Long, PointApplicationEntity> applicationMap) {
        if (bizId == null) {
            return null;
        }
        if ("task_claim".equals(bizType)) {
            TaskClaimVo claim = claimMap.get(bizId);
            return claim == null ? null
                    : "任务 #" + claim.getTaskId() + " · " + truncate(claim.getTaskName());
        }
        if ("point_application".equals(bizType)) {
            PointApplicationEntity application = applicationMap.get(bizId);
            return application == null ? null
                    : "申请 #" + application.getId() + " · " + truncate(application.getDescription());
        }
        return null;
    }

    // 标签摘要截断（前 20 字）
    private String truncate(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return text.length() <= 20 ? text : text.substring(0, 20) + "…";
    }

    // 员工端"我的投票"（行内回填小程序契约字段：expired 与 relatedLabel）
    @Override
    public PageResult<VoteListItemVo> miniappPage(long employeeId, String scope, Integer page, Integer pageSize) {
        PageUtil.PageWindow window = PageUtil.normalize(page, pageSize);
        String resolvedScope = "history".equals(scope) ? "history" : "pending";
        List<VoteListItemVo> rows = voteParticipantMapper.selectPageByEmployee(employeeId, resolvedScope,
                Instant.now(), window.offset(), window.pageSize());
        enrichMiniappRows(rows);
        return PageResult.of(
                voteParticipantMapper.countPageByEmployee(employeeId, resolvedScope, Instant.now()), rows);
    }

    // 员工端行富化：expired 截止标记 + relatedLabel 关联业务标签（不含选项/参与人，参与者隐私最小化）
    private void enrichMiniappRows(List<VoteListItemVo> rows) {
        if (rows.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        for (VoteListItemVo row : rows) {
            row.setExpired(row.getClosedAt() != null || !now.isBefore(row.getEndAt()));
        }
        Map<Long, TaskClaimVo> claimMap = loadRelatedClaims(rows);
        Map<Long, PointApplicationEntity> applicationMap = loadRelatedApplications(rows);
        for (VoteListItemVo row : rows) {
            row.setRelatedLabel(relatedLabel(row.getBizType(), row.getBizId(), claimMap, applicationMap));
        }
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
