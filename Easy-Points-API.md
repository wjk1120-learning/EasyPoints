# Easy-Points API 总索引

> v3.0 契约（与 backend-design.md 第 3/7/8 章一致）。
> 通用约定：
> - 响应统一 `BaseResult`：成功 `{"code":1,"msg":"成功","data":...}`；业务失败 HTTP 4xx/5xx + `{"code":0,"msg":"<文案>"}`。
> - 分页 data 恒为 `{"total":N,"rows":[...]}`；`page` 默认 1，`pageSize` 默认 50、上限 200。
> - 未认证 401 `未登录`（前端据此走单飞刷新→重放/重登）；未注册路径一律 404 `接口不存在`。
> - 时间输出 ISO-8601 带 Z 恒含毫秒（UTC）；JSON 字段 camelCase。
> - 鉴权：`Authorization: Bearer <accessToken>`；✔ = 分页接口。

## 1. 认证与健康

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| POST /admin/auth/login | 公开 | `{username,password}` → 令牌对 + 管理员档案（401 账号或密码错误） |
| POST /admin/auth/refresh | 公开 | `{refreshToken}` → 旋转发放新令牌对（401 刷新令牌无效或已过期） |
| POST /admin/auth/logout | 管理端令牌 | 撤本 family + 当前 access 拉黑（写失败报错防"假退出"） |
| POST /miniapp/auth/login | 公开 | 生产仅 `{code}` 企微免登；`{employeeId\|wecomUserId}` 直登仅 dev profile 开放（非 dev 一律 401 员工不存在） |
| POST /miniapp/auth/refresh | 公开 | 同管理端刷新（失败回退企微免登） |
| POST /miniapp/auth/logout | 员工令牌 | 可选调用 |
| GET /health | 公开 | 服务/MySQL 可达性（mysqlHost/mysqlPort/db） |

## 2. 积分（员工端）

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| GET /miniapp/points/records | 员工 | month/category（increase\|decrease\|manual，兼容 pointsDirection）→ 按月分组明细（含完整备注） |
| GET /miniapp/home | 员工 | 员工档案 + 双积分 + monthDelta + unreadMessages + 最近 3 条流水 |
| GET /miniapp/hall ✔ | 员工 | 积分大厅（仅人工/绩效/冲正来源；month/pointsDirection/keyword） |
| GET /miniapp/hall/unread-count | 员工 | since 游标增量 + latestOccurredAt |
| GET /miniapp/leaderboard | 员工 | dimension=realtime\|cumulative 双榜（全量、过滤离职） |

## 3. 积分（管理端）

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| POST /admin/points/adjustment | 管理端（辖内） | 单笔奖惩（备注必填；penalty 输入正数按负计入）→ 201 |
| POST /admin/points/monthly-batch | 管理端（辖内预校验） | `{month,batchRemark,items[]}`（单人备注覆盖统一备注；任一失败整体回滚）→ 201 |
| POST /admin/points/{recordId}/reverse | 管理端（辖内） | 冲正（双维度取反；冲正流水不可再冲正/同流水不可重复冲正）→ 201 |
| GET /admin/reports/point-records ✔ | 管理端（裁剪） | month/employeeId 筛选，行带员工名/部门 |
| GET /admin/reports/point-records.xlsx | 管理端 | 同上筛选全量导出（表头顺序固定） |

> 积分流水不注册任何 PUT/DELETE 路由：未注册（含方法不匹配）一律 404 `接口不存在`。

## 4. 商城

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| GET /admin/mall/gifts | 内容管理员 | 全量含 inactive |
| POST /admin/mall/gifts ／ PUT /admin/mall/gifts/{id} | 内容管理员 | 新建/编辑（stock 新建可空默认 0；编辑不覆盖库存；400 礼品参数不合法；404 礼品不存在） |
| POST /admin/mall/gifts/{id}/stock | 内容管理员 | `{delta}` 库存相对增减（正=补货、负=减库存；非零 400、调整后为负 400） |
| POST /admin/mall/gifts/{id}/publish ／ /unpublish | 内容管理员 | 上下架 |
| POST /admin/mall/gifts/{id}/cover | 内容管理员 | multipart `file` 封面上传（仅图片/≤5MB） |
| GET /miniapp/mall/gifts | 员工 | 仅上架礼品 |
| POST /miniapp/orders | 员工 | `{giftId}` 下单：幂等锁 10s + 行锁防超兑 + 单人限兑（仅扣实时积分）→ 201 |
| GET /miniapp/orders | 员工 | 本人订单（status 可选） |
| GET /admin/orders ✔ | 管理端（裁剪） | status/employeeId/createdAfter/createdBefore（时间开区间） |
| POST /admin/orders/{id}/status | 管理端（辖内） | 状态机流转；rejected/cancelled 必填备注且同事务退分+回补库存 |

## 5. 任务

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| GET /miniapp/tasks ✔ | 员工 | 大厅（active + 有效期内；含 claimedByMe） |
| POST /miniapp/tasks/{id}/claim | 员工 | 领取（404 任务不存在或已下架；重复 400）→ 201 |
| GET /miniapp/task-claims ✔ | 员工 | 我的任务（含任务快照） |
| POST /miniapp/task-claims/{id}/submit | 员工 | 提交成果（text + evidenceImages ≤9） |
| GET /admin/tasks ✔ ／ POST /admin/tasks ／ PUT /admin/tasks/{id} | 内容管理员 | 任务分页/新建/编辑 |
| POST /admin/tasks/{id}/publish ／ /unpublish ／ DELETE /admin/tasks/{id} | 内容管理员 | 上下架/软删除（均返回 Task） |
| GET /admin/task-claims ✔ | 管理端（裁剪） | status/employeeId/createdAfter/createdBefore（待办=submitted） |
| POST /admin/task-claims/{id}/review | 管理端（辖内） | approved=双积分入账；rejected 必填备注（可申诉） |

## 6. 积分申请

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| POST /miniapp/point-applications | 员工 | 幂等锁；分值正数/描述必填；evidenceImages ≤9 → 201 |
| GET /miniapp/point-applications ✔ | 员工 | 我的申请 |
| GET /admin/point-applications ✔ | 管理端（裁剪） | 待办=pending |
| POST /admin/point-applications/{id}/review | 管理端（辖内） | approved=双积分入账；rejected 必填备注 |

## 7. 申诉

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| POST /miniapp/appeals | 员工 | `{targetType,targetId,reason,evidenceImages?}` 四类目标（point_record/task_claim/order/point_application）一次性 |
| GET /miniapp/appeals ✔ | 员工 | 本人申诉（两阶段进度与结果） |
| GET /admin/appeals ✔ | 管理端（裁剪） | 行带员工名；point_record 目标附完整流水 |
| POST /admin/appeals/{id}/review | 管理端 | `{status,stage:department\|hr,resultRemark}`；hr 阶段仅 super/hr；终态再审 400 |

## 8. 规则中心

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| GET /admin/point-rules ／ POST ／ PUT /{id} | 内容管理员 | 含 draft；内容/标题变更 version+1 |
| POST /admin/point-rules/{id}/publish | 内容管理员 | 仅置 published（不递增版本） |
| GET /miniapp/rules | 员工 | 仅 published（发布后下次进入即拉新） |

## 9. 投票评审（不触碰积分台账）

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| GET /admin/votes ✔ | 内容管理员 | keyword/派生状态筛选（行带参与数/提交数） |
| POST /admin/votes | 内容管理员 | 校验：标题非空/选项≥2/start<end/参与人≥1 → 201 |
| PUT /admin/votes/{id} | 内容管理员 | 仅未开始可编辑（voteType 不可改；选项先删后建） |
| POST /admin/votes/{id}/close | 内容管理员 | 任何状态手动关闭 |
| GET /admin/votes/{id}/statistics | 内容管理员 | 进行中/已结束可查：参与率/选项占比/按人明细（SQL 聚合） |
| GET /admin/votes/{id}/export.xlsx | 内容管理员 | 三段导出（基础信息/选项统计/人员明细） |
| GET /miniapp/votes ✔ | 员工（参与者） | scope=pending\|history |
| GET /miniapp/votes/{id} | 员工（参与者） | 非参与者 404 投票不存在 |
| POST /miniapp/votes/{id}/submit | 员工（参与者） | 进行中才可提交；单选恰 1 项；一人一票 + 幂等锁 → 201 `{submittedAt}` |

## 10. 通知中心与 outbox

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| GET /miniapp/messages ✔ | 员工 | unreadOnly=1；列表含 failed（statusText=发送失败） |
| POST /miniapp/messages/{id}/read ／ /read-all | 员工 | 已读（未读口径排除 failed） |
| GET /admin/outbox ✔ ／ /meta | 管理端（裁剪） | 运维面板：status/type/employeeId 筛选 + 类型计数/配置 |
| POST /admin/outbox/{id}/retry ／ /retry-failed | 管理端（辖内） | 人工重试：单条返回更新后的消息对象；批量返回 `{count:N}` |
| POST /admin/wecom/dispatch-messages | 管理端 | 手动触发一轮派发 → `{sent,failed}` |
| POST /admin/wecom/sync-contacts | 管理端 | `{contacts:[{wecomUserId,name,departmentId}]}` upsert（不自动置 inactive） |
| POST /admin/wecom/pull-contacts | 管理端 | 一键从企微拉取通讯录：先按 `wecom_department_id` upsert 部门树，再按 `wecom_user_id` upsert 员工（主部门映射，回退根部门）→ `{departmentsCreated,departmentsUpdated,employeesCreated,employeesUpdated}`；凭据未配置 503、拉取失败 502、不自动置 inactive |

## 11. 员工管理 / 工作台 / 日志 / 上传

| 方法 路径 | 权限 | 说明 |
| --- | --- | --- |
| GET /admin/employees ✔ | 管理端（裁剪） | keyword（姓名模糊）/departmentId/status |
| GET /admin/badges ／ POST /admin/badges/mark-seen | 管理端 | 四类待办数 / 已看时间（部门管理员辖内裁剪） |
| GET /admin/dashboard/summary | 管理端 | 员工/礼品/任务数 + 四类待办（辖内裁剪） |
| GET /admin/operation-logs ✔ | 管理端 | action/actorId/createdAfter/createdBefore（时间开区间）筛选；行内富化（actionText/actorText/businessSummary/traceId） |
| GET /admin/reports/employees.xlsx ／ orders.xlsx ／ task-claims.xlsx | 管理端（裁剪） | 三类导出带筛选：employees=keyword/departmentId/status；orders/task-claims=status/employeeId/createdAfter/createdBefore |
| POST /miniapp/uploads | 员工 | multipart `file` 佐证图片 → 201 `{url}`（仅图片/≤5MB） |
| GET /uploads/** | 公开 | 静态读取（穿越防护 + 一年强缓存；404 `{"message":"文件不存在"}`） |

## 消息类型（通知中心）

`point_changed`（积分变动，payload.pointRecordId 可作申诉 targetId）、`order_status`、`appeal_result`、`task_review`、`application_review`、`vote_invitation`（到点推送，点消息直达投票详情）。
