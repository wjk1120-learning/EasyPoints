package com.yidian.easypoints.vote.controller;

import com.alibaba.excel.EasyExcel;
import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.annotation.RequireContentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.util.JsonUtil;
import com.yidian.easypoints.common.util.TimeUtil;
import com.yidian.easypoints.mapper.OperationLogMapper;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.system.pojo.entity.OperationLogEntity;
import com.yidian.easypoints.vote.pojo.dto.VoteCreateDto;
import com.yidian.easypoints.vote.pojo.dto.VoteUpdateDto;
import com.yidian.easypoints.vote.pojo.entity.VoteEntity;
import com.yidian.easypoints.vote.pojo.vo.VoteListItemVo;
import com.yidian.easypoints.vote.pojo.vo.VoteStatisticsVo;
import com.yidian.easypoints.vote.service.VoteService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 管理端投票评审（@RequireContentAdmin，department_admin 403）
@RestController
@RequestMapping("/admin/votes")
@RequiredArgsConstructor
public class AdminVoteController {

    private final VoteService voteService;

    private final OperationLogMapper operationLogMapper;

    // 投票分页（title 标题模糊（文档契约参数，keyword 兼容）+ 派生状态筛选 not_started/in_progress/ended）
    @GetMapping
    @RequireContentAdmin
    public BaseResult<PageResult<VoteListItemVo>> page(@RequestParam(required = false) String title,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer pageSize) {
        String resolvedKeyword = title != null && !title.isBlank() ? title : keyword;
        return BaseResult.success(voteService.adminPage(resolvedKeyword, status, page, pageSize));
    }

    // 创建投票
    @PostMapping
    @RequireContentAdmin
    public ResponseEntity<BaseResult<VoteEntity>> create(@RequestBody VoteCreateDto dto,
                                                         @CurrentAdmin AdminIdentity admin) {
        return ResponseEntity.status(201).body(BaseResult.success(voteService.create(admin, dto)));
    }

    // 编辑投票（文档契约路由，仅未开始；voteType 不可改）
    @PostMapping("/{id}/update")
    @RequireContentAdmin
    public BaseResult<VoteEntity> updateByPost(@PathVariable long id, @RequestBody VoteUpdateDto dto,
                                               @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(voteService.update(admin, id, dto));
    }

    // 编辑投票（兼容旧路由，仅未开始；voteType 不可改）
    @PutMapping("/{id}")
    @RequireContentAdmin
    public BaseResult<VoteEntity> update(@PathVariable long id, @RequestBody VoteUpdateDto dto,
                                         @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(voteService.update(admin, id, dto));
    }

    // 手动关闭（已结束 400）
    @PostMapping("/{id}/close")
    @RequireContentAdmin
    public BaseResult<VoteEntity> close(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(voteService.close(admin, id));
    }

    // 统计（文档契约路由，进行中/已结束可查；SQL 聚合）
    @GetMapping("/{id}/stats")
    @RequireContentAdmin
    public BaseResult<VoteStatisticsVo> stats(@PathVariable long id) {
        return BaseResult.success(voteService.statistics(id));
    }

    // 统计（兼容旧路由）
    @GetMapping("/{id}/statistics")
    @RequireContentAdmin
    public BaseResult<VoteStatisticsVo> statistics(@PathVariable long id) {
        return BaseResult.success(voteService.statistics(id));
    }

    // 导出 xlsx（文档契约定稿：两 sheet——「投票统计」主题/选项/票数+合计行+最高票行（并列顿号连接）、
    // 「参与明细」投票人/所选选项（文本）/提交时间）
    @GetMapping("/{id}/stats.xlsx")
    @RequireContentAdmin
    public void exportStats(@PathVariable long id, @CurrentAdmin AdminIdentity admin, HttpServletResponse response)
            throws IOException {
        VoteEntity vote = voteService.requireVoteForExport(id);
        VoteStatisticsVo statistics = voteService.statistics(id);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String fileName = "vote-" + id + "-stats-" + LocalDate.now(TimeUtil.BUSINESS_ZONE) + ".xlsx";
        response.setHeader("Content-Disposition", "attachment; filename=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
        try (var excelWriter = EasyExcel.write(response.getOutputStream()).build()) {
            // sheet1 投票统计：一行一选项（投票主题/选项/票数）+ 尾部合计行 + 最高票选项行（并列顿号连接）
            var statsSheet = EasyExcel.writerSheet("投票统计").head(List.of(
                    List.of("投票主题"), List.of("选项"), List.of("票数"))).build();
            List<List<Object>> statRows = new ArrayList<>();
            String title = vote.getTitle();
            long totalVotes = 0;
            long maxVotes = -1;
            List<String> topTexts = new ArrayList<>();
            for (VoteStatisticsVo.OptionStat option : statistics.getOptions()) {
                statRows.add(List.of(title, option.getContent(), option.getCount()));
                totalVotes += option.getCount();
                if (option.getCount() > maxVotes) {
                    maxVotes = option.getCount();
                    topTexts.clear();
                    topTexts.add(option.getContent());
                } else if (option.getCount() == maxVotes && maxVotes >= 0) {
                    topTexts.add(option.getContent());
                }
            }
            statRows.add(List.of("合计", "", totalVotes));
            if (maxVotes > 0) {
                statRows.add(List.of("最高票", String.join("、", topTexts), maxVotes));
            }
            excelWriter.write(statRows, statsSheet);
            // sheet2 参与明细：投票人/所选选项（文本，顿号连接）/提交时间
            var detailSheet = EasyExcel.writerSheet("参与明细").head(List.of(
                    List.of("投票人"), List.of("所选选项"), List.of("提交时间"))).build();
            List<List<Object>> detailRows = new ArrayList<>();
            for (VoteStatisticsVo.Detail detail : statistics.getDetails()) {
                detailRows.add(List.of(detail.getEmployeeName(),
                        String.join("、", detail.getSelectedTexts()),
                        TimeUtil.formatDateTime(detail.getSubmittedAt())));
            }
            excelWriter.write(detailRows, detailSheet);
        }
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("vote.exported");
        log.setPayload(JsonUtil.toJson(Map.of("voteId", id, "exportedAt", Instant.now())));
        operationLogMapper.insert(log);
    }
}
