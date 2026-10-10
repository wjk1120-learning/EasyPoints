package com.yidian.easypoints.vote.service;

import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.vote.pojo.dto.VoteCreateDto;
import com.yidian.easypoints.vote.pojo.dto.VoteSubmitDto;
import com.yidian.easypoints.vote.pojo.dto.VoteUpdateDto;
import com.yidian.easypoints.vote.pojo.entity.VoteEntity;
import com.yidian.easypoints.vote.pojo.vo.VoteDetailVo;
import com.yidian.easypoints.vote.pojo.vo.VoteListItemVo;
import com.yidian.easypoints.vote.pojo.vo.VoteStatisticsVo;
import com.yidian.easypoints.common.response.PageResult;

import java.time.Instant;

// 投票评审：管理员创建/编辑/关闭/统计 + 员工端提交
// 红线：Vote 模块不调用 PointsLedgerService、不写 point_records——结果仅参考，不自动产生积分、不自动完成审核
public interface VoteService {

    // 管理端投票分页（keyword 标题模糊 + 派生状态筛选）
    PageResult<VoteListItemVo> adminPage(String keyword, String status, Integer page, Integer pageSize);

    // 创建投票（标题非空/选项≥2/start<end/参与人≥1）
    VoteEntity create(AdminIdentity admin, VoteCreateDto dto);

    // 编辑投票（仅派生状态=未开始；voteType 不可改；选项先删后建——唯一物理 DELETE 场景）
    VoteEntity update(AdminIdentity admin, long id, VoteUpdateDto dto);

    // 手动关闭（任何状态；关闭后员工不可提交）
    VoteEntity close(AdminIdentity admin, long id);

    // 统计（进行中/已结束可查；参与率/选项占比/按人明细 SQL 聚合）
    VoteStatisticsVo statistics(long id);

    // 投票存在性校验（导出取标题用；不存在 404）
    VoteEntity requireVoteForExport(long id);

    // 员工端"我的投票"（scope=pending|history，以 vote_participants 为读裁剪依据）
    PageResult<VoteListItemVo> miniappPage(long employeeId, String scope, Integer page, Integer pageSize);

    // 员工端详情（非参与者 → 404 投票不存在）
    VoteDetailVo detail(long employeeId, long voteId);

    // 员工端提交（进行中才可提交；单选恰 1 项；一人一票；幂等锁防双击）
    Instant submit(long employeeId, long voteId, VoteSubmitDto dto);
}
