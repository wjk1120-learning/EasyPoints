package com.yidian.easypoints.vote.controller;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import com.yidian.easypoints.vote.pojo.dto.VoteSubmitDto;
import com.yidian.easypoints.vote.pojo.vo.VoteDetailVo;
import com.yidian.easypoints.vote.pojo.vo.VoteListItemVo;
import com.yidian.easypoints.vote.service.VoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

// 员工端投票（仅被勾选参与者可见；提交后不可修改）
@RestController
@RequestMapping("/miniapp/votes")
@RequiredArgsConstructor
public class MiniappVoteController {

    private final VoteService voteService;

    // 我的投票（scope=pending 待参与 / history 已提交或已结束）
    @GetMapping
    public BaseResult<PageResult<VoteListItemVo>> page(@CurrentEmployee EmployeeIdentity employee,
                                                       @RequestParam(required = false) String scope,
                                                       @RequestParam(required = false) Integer page,
                                                       @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(voteService.miniappPage(employee.id(), scope, page, pageSize));
    }

    // 投票详情（非参与者 404）
    @GetMapping("/{id}")
    public BaseResult<VoteDetailVo> detail(@CurrentEmployee EmployeeIdentity employee, @PathVariable long id) {
        return BaseResult.success(voteService.detail(employee.id(), id));
    }

    // 提交投票（进行中才可提交；返回提交时间）
    @PostMapping("/{id}/submit")
    public ResponseEntity<BaseResult<Map<String, Instant>>> submit(@CurrentEmployee EmployeeIdentity employee,
                                                                   @PathVariable long id,
                                                                   @RequestBody VoteSubmitDto dto) {
        return ResponseEntity.status(201).body(BaseResult.success(
                Map.of("submittedAt", voteService.submit(employee.id(), id, dto))));
    }

    // 提交投票（小程序契约路由，与 /submit 等价；返回提交后的投票详情，含 selectedOptionIds）
    @PostMapping("/{id}/ballots")
    public ResponseEntity<BaseResult<VoteDetailVo>> ballots(@CurrentEmployee EmployeeIdentity employee,
                                                            @PathVariable long id,
                                                            @RequestBody VoteSubmitDto dto) {
        voteService.submit(employee.id(), id, dto);
        return ResponseEntity.status(201).body(BaseResult.success(voteService.detail(employee.id(), id)));
    }
}
