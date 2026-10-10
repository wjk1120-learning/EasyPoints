package com.yidian.easypoints.mapper;

import com.yidian.easypoints.vote.pojo.entity.VoteParticipantEntity;
import com.yidian.easypoints.vote.pojo.vo.VoteListItemVo;
import com.yidian.easypoints.vote.pojo.vo.VoteParticipantNameVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

// 投票参与人（vote_participants）Mapper：员工端读裁剪依据（未勾选不可见）
@Mapper
public interface VoteParticipantMapper {

    // 批量新增参与人（创建/编辑时整体重建）
    int insertBatch(@Param("list") List<VoteParticipantEntity> list);

    // 删除投票全部参与人（仅未开始编辑场景调用）
    int deleteByVoteId(@Param("voteId") Long voteId);

    // 查询投票参与员工 ID 列表（到点通知入队用）
    List<Long> selectEmployeeIdsByVoteId(@Param("voteId") Long voteId);

    // 批量查询多个投票的参与人姓名（管理端列表行 participantNames 组装）
    List<VoteParticipantNameVo> selectNamesByVoteIds(@Param("voteIds") List<Long> voteIds);

    // 统计参与人数（创建校验 ≥1/列表行聚合）
    long countByVoteId(@Param("voteId") Long voteId);

    // 判断员工是否为该投票参与人（详情/提交读裁剪；返回 1=是）
    int countByVoteAndEmployee(@Param("voteId") Long voteId, @Param("employeeId") Long employeeId);

    // 分页查询员工"我的投票"（scope：pending=被勾选+未结束+未提交；history=已提交或已结束/关闭；创建倒序）
    List<VoteListItemVo> selectPageByEmployee(@Param("employeeId") Long employeeId, @Param("scope") String scope,
                                              @Param("now") Instant now, @Param("offset") int offset,
                                              @Param("size") int size);

    // 统计员工"我的投票"总数（同上条件）
    long countPageByEmployee(@Param("employeeId") Long employeeId, @Param("scope") String scope,
                             @Param("now") Instant now);
}
