package com.yidian.easypoints.mapper;

import com.yidian.easypoints.vote.pojo.entity.VoteSubmissionEntity;
import com.yidian.easypoints.vote.pojo.vo.VoteOptionCountVo;
import com.yidian.easypoints.vote.pojo.vo.VoteSubmissionDetailVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 投票提交（vote_submissions）Mapper
// 红线：只提供 insert/select——一人一票 uk 兜底 + 触发器禁改删，提交后无任何修改路径
@Mapper
public interface VoteSubmissionMapper {

    // 新增提交（uk_vs_vote_emp 冲突由服务层捕获转 400；option_ids 为 JSON 数组字符串）
    int insert(VoteSubmissionEntity entity);

    // 查询本人在该投票的提交（详情展示"当时选择"）
    VoteSubmissionEntity selectByVoteAndEmployee(@Param("voteId") Long voteId, @Param("employeeId") Long employeeId);

    // 统计该投票已提交人数
    long countByVoteId(@Param("voteId") Long voteId);

    // 按选项聚合计数（JSON_TABLE 展开多选 option_ids 后 GROUP BY；统计口径在 SQL 完成）
    List<VoteOptionCountVo> countOptionByVoteId(@Param("voteId") Long voteId);

    // 查询按人提交明细（join employees 带姓名，提交时间倒序）
    List<VoteSubmissionDetailVo> selectDetailsByVoteId(@Param("voteId") Long voteId);
}
