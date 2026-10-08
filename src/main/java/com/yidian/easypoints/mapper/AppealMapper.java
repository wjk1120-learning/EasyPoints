package com.yidian.easypoints.mapper;

import com.yidian.easypoints.appeal.pojo.dto.AppealAdminQuery;
import com.yidian.easypoints.appeal.pojo.entity.AppealEntity;
import com.yidian.easypoints.appeal.pojo.vo.AppealVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 申诉（appeals）Mapper
@Mapper
public interface AppealMapper {

    // 新增申诉（uk_appeal_target 冲突由服务层捕获转 400 重复申诉）
    int insert(AppealEntity entity);

    // 按主键查询申诉
    AppealEntity selectById(@Param("id") Long id);

    // 按主键锁行查询申诉（两阶段审核事务内防并发重复处理）
    AppealEntity selectByIdForUpdate(@Param("id") Long id);

    // 查询员工本人申诉（创建倒序；status 可选）
    List<AppealEntity> selectByEmployee(@Param("employeeId") Long employeeId, @Param("status") String status,
                                        @Param("offset") int offset, @Param("size") int size);

    // 统计员工本人申诉总数（同上条件）
    long countByEmployee(@Param("employeeId") Long employeeId, @Param("status") String status);

    // 分页查询管理端申诉（状态/员工/createdAfter 筛选 + 辖内裁剪，创建倒序；行带员工名）
    List<AppealVo> selectPage(AppealAdminQuery query);

    // 统计管理端申诉总数（同 selectPage 条件）
    long countPage(AppealAdminQuery query);

    // 写入部门初审结果（状态 + 初审人 + 处理备注）
    int updateDepartmentReview(@Param("id") Long id, @Param("status") String status,
                               @Param("departmentReviewerId") Long departmentReviewerId,
                               @Param("resultRemark") String resultRemark);

    // 部门初审通过（写初审人+备注，状态一步进入待人事复审——department_approved 不作为停留态）
    int updateDepartmentApproved(@Param("id") Long id, @Param("departmentReviewerId") Long departmentReviewerId,
                                 @Param("resultRemark") String resultRemark);

    // 写入人事复审结果（状态 + 复审人 + 处理备注）
    int updateHrReview(@Param("id") Long id, @Param("status") String status,
                       @Param("hrReviewerId") Long hrReviewerId, @Param("resultRemark") String resultRemark);

    // 统计同一目标的申诉数（>0 即重复申诉，前置校验；唯一键兜底）
    int countByTarget(@Param("targetType") String targetType, @Param("targetId") Long targetId);

    // 统计待处理申诉数（两阶段待办合计；deptIds 辖内裁剪，null=全局）
    long countPending(@Param("deptIds") List<Long> deptIds);
}
