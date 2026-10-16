package com.yidian.easypoints.notification.controller;

import com.yidian.easypoints.auth.annotation.CurrentEmployee;
import com.yidian.easypoints.auth.pojo.vo.EmployeeIdentity;
import com.yidian.easypoints.notification.pojo.vo.MessageVo;
import com.yidian.easypoints.notification.service.NotificationService;
import com.yidian.easypoints.common.response.BaseResult;
import com.yidian.easypoints.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// 员工通知中心
@RestController
@RequestMapping("/miniapp/messages")
@RequiredArgsConstructor
public class MiniappMessageController {

    private final NotificationService notificationService;

    // 我的消息分页（unreadOnly=1 仅未读；failed 对员工可见，同口径计未读/可标已读）
    @GetMapping
    public BaseResult<PageResult<MessageVo>> myList(@CurrentEmployee EmployeeIdentity employee,
                                                    @RequestParam(required = false) String unreadOnly,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer pageSize) {
        return BaseResult.success(notificationService.myList(employee.id(), "1".equals(unreadOnly), page, pageSize));
    }

    // 标记单条已读
    @PostMapping("/{id}/read")
    public BaseResult<MessageVo> markRead(@CurrentEmployee EmployeeIdentity employee, @PathVariable long id) {
        return BaseResult.success(notificationService.markRead(employee.id(), id));
    }

    // 全部已读（返回更新条数）
    @PostMapping("/read-all")
    public BaseResult<Map<String, Long>> markAllRead(@CurrentEmployee EmployeeIdentity employee) {
        return BaseResult.success(Map.of("count", notificationService.markAllRead(employee.id())));
    }
}
