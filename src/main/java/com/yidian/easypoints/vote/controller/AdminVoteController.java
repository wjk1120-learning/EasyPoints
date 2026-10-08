package com.yidian.easypoints.vote.controller;

import com.alibaba.excel.EasyExcel;
import com.yidian.easypoints.auth.annotation.CurrentAdmin;
import com.yidian.easypoints.auth.annotation.RequireContentAdmin;
import com.yidian.easypoints.auth.pojo.vo.AdminIdentity;
import com.yidian.easypoints.common.util.JsonUtil;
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
import java.time.ZoneOffset;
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

    // 投票分页（keyword 标题模糊 + 派生状态筛选）
    @GetMapping
    @RequireContentAdmin
    public BaseResult<PageResult<VoteListItemVo>> page(@RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(voteService.adminPage(keyword, status, page, pageSize));
    }

    // 创建投票
    @PostMapping
    @RequireContentAdmin
    public ResponseEntity<BaseResult<VoteEntity>> create(@RequestBody VoteCreateDto dto,
                                                         @CurrentAdmin AdminIdentity admin) {
        return ResponseEntity.status(201).body(BaseResult.success(voteService.create(admin, dto)));
    }

    // 编辑投票（仅未开始；voteType 不可改）
    @PutMapping("/{id}")
    @RequireContentAdmin
    public BaseResult<VoteEntity> update(@PathVariable long id, @RequestBody VoteUpdateDto dto,
                                         @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(voteService.update(admin, id, dto));
    }

    // 手动关闭（任何状态）
    @PostMapping("/{id}/close")
    @RequireContentAdmin
    public BaseResult<VoteEntity> close(@PathVariable long id, @CurrentAdmin AdminIdentity admin) {
        return BaseResult.success(voteService.close(admin, id));
    }

    // 统计（进行中/已结束可查；SQL 聚合）
    @GetMapping("/{id}/statistics")
    @RequireContentAdmin
    public BaseResult<VoteStatisticsVo> statistics(@PathVariable long id) {
        return BaseResult.success(voteService.statistics(id));
    }

    // 导出 xlsx（基础信息 + 选项统计 + 人员明细三段三 sheet；走统一 Bearer 鉴权）
    @GetMapping("/{id}/export.xlsx")
    @RequireContentAdmin
    public void export(@PathVariable long id, @CurrentAdmin AdminIdentity admin, HttpServletResponse response)
            throws IOException {
        VoteStatisticsVo statistics = voteService.statistics(id);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String fileName = "vote-" + id + "-" + LocalDate.now(ZoneOffset.UTC) + ".xlsx";
        response.setHeader("Content-Disposition", "attachment; filename=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
        // 三段导出：概览单行 → 选项统计 → 人员明细（head 为动态表头，逐 sheet 写出）
        try (var excelWriter = EasyExcel.write(response.getOutputStream()).build()) {
            var sheet1 = EasyExcel.writerSheet("投票信息").head(List.of(
                    List.of("投票ID"), List.of("标题"), List.of("应参与"), List.of("已参与"), List.of("参与率(%)"))).build();
            excelWriter.write(List.of(List.of(id, "", statistics.getTotal(), statistics.getSubmitted(),
                    statistics.getRate())), sheet1);
            var sheet2 = EasyExcel.writerSheet("选项统计").head(List.of(
                    List.of("选项ID"), List.of("选项内容"), List.of("票数"), List.of("占比(%)"))).build();
            List<List<Object>> optionRows = new ArrayList<>();
            statistics.getOptions().forEach(option -> optionRows.add(List.of(
                    option.getOptionId(), option.getContent(), option.getCount(), option.getPercent())));
            excelWriter.write(optionRows, sheet2);
            var sheet3 = EasyExcel.writerSheet("人员明细").head(List.of(
                    List.of("员工ID"), List.of("姓名"), List.of("所选选项ID"), List.of("提交时间"))).build();
            List<List<Object>> detailRows = new ArrayList<>();
            statistics.getDetails().forEach(detail -> detailRows.add(List.of(
                    detail.getEmployeeId(), detail.getEmployeeName(),
                    String.join(",", detail.getOptionIds().stream().map(String::valueOf).toList()),
                    detail.getSubmittedAt())));
            excelWriter.write(detailRows, sheet3);
        }
        OperationLogEntity log = new OperationLogEntity();
        log.setActorId(String.valueOf(admin.id()));
        log.setAction("vote.exported");
        log.setPayload(JsonUtil.toJson(Map.of("voteId", id, "exportedAt", Instant.now())));
        operationLogMapper.insert(log);
    }
}
