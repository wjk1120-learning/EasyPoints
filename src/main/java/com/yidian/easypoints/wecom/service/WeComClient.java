package com.yidian.easypoints.wecom.service;

import com.yidian.easypoints.common.service.WeComMessageChannel;

import java.util.List;

// 企微开放接口客户端：access_token 获取、免登 code 换 userid、通讯录拉取、应用消息发送
// 仅负责 HTTP 调用与错误码判定；token 缓存与互斥在 WeComTokenService
public interface WeComClient {

    // 企微部门条目（department/list 返回字段的子集）
    record WecomDepartment(long id, String name, long parentId) {
    }

    // 企微成员条目（user/list 返回字段的子集；mainDepartment=主部门企微 ID）
    record WecomUser(String userid, String name, long mainDepartment, List<Long> departments) {
    }

    // 直调 gettoken 获取 access_token（无缓存；失败返回 null，不外抛）
    String fetchAccessToken();

    // 免登 code 换企微 userid（getuserinfo）；失败返回 null
    String code2user(String accessToken, String code);

    // 拉取全部部门树（department/list，含根部门 id=1）；失败返回 null
    List<WecomDepartment> listDepartments(String accessToken);

    // 拉取指定部门及其全部子部门成员（user/list + fetch_child=1）；失败返回 null
    // 多部门成员可能重复返回，去重由调用方处理
    List<WecomUser> listDepartmentUsers(String accessToken, long departmentId);

    // 发送应用文本消息；返回结果含企微 errcode/errmsg（errcode=-1 表示本地异常）
    WeComMessageChannel.SendResult sendMessage(String accessToken, String toWecomUserId, String content);
}
