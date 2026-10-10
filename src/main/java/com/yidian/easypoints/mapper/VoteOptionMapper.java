package com.yidian.easypoints.mapper;

import com.yidian.easypoints.vote.pojo.entity.VoteOptionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 投票选项（vote_options）Mapper
// 红线：物理 DELETE 仅限投票未开始阶段的编辑（此时零提交无审计损失），全库唯一业务例外
@Mapper
public interface VoteOptionMapper {

    // 批量新增选项（编辑场景=先 deleteByVoteId 再整体重建；主键回填）
    int insertBatch(@Param("list") List<VoteOptionEntity> list);

    // 查询投票选项（按 sort 升序、id 升序稳定排列）
    List<VoteOptionEntity> selectByVoteId(@Param("voteId") Long voteId);

    // 批量查询多个投票的选项（管理端列表行 options 组装）
    List<VoteOptionEntity> selectByVoteIds(@Param("voteIds") List<Long> voteIds);

    // 删除投票全部选项（仅未开始编辑场景调用）
    int deleteByVoteId(@Param("voteId") Long voteId);

    // 统计投票选项数（创建/编辑时校验 ≥2）
    long countByVoteId(@Param("voteId") Long voteId);

    // 统计属于该投票且 ID 在给定集合中的选项数（提交校验：选项均属该投票）
    long countByIdsInVote(@Param("voteId") Long voteId, @Param("ids") List<Long> ids);
}
