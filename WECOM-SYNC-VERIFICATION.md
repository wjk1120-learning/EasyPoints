# 企微通讯录同步——本地验证报告

> 验证人:前端协助(代后端验证) | 日期:2026-10-14 | 分支:`feat/wecom-contacts-sync-verify`
> 基线:master `699a952`

## 验证环境

- Windows + Java 18(项目要求 17,兼容)/ Maven 3.9.16
- MySQL 8.4(Docker,宿主机 3307)、Redis 7.4(Docker,宿主机 6379)
- 启动命令:`API_PORT=3000 MYSQL_PORT=3307 MYSQL_PASSWORD=<本地> java -jar target/easy-points-1.0.0.jar`
- 数据库:按 `db/01-schema.sql + 02-seed.sql` 全新建库(20 张表,种子管理员 admin/rd_manager)

## 验证明细与结果

| # | 验证项 | 结果 |
| --- | --- | --- |
| 1 | `mvn test` 全量单测 | ✅ 99/99 通过(含 wecom 同步 9 项:锁互斥/差异禁用/回归激活/两阶段挂父/去重/回退) |
| 2 | 服务启动 + 连接池 | ✅ Spring Boot 正常启动,HikariCP 连上 MySQL |
| 3 | `GET /health` | ✅ 返回 `{ok:true, driver:mysql, db:ok}` |
| 4 | `POST /admin/auth/login`(admin/admin123) | ✅ JWT 正常签发(Access 2h + Refresh) |
| 5 | `POST /admin/wecom/sync-contacts`(凭据未配置) | ✅ **HTTP 503 +「企微凭据未配置,无法拉取通讯录」**,与 API 文档 10.8 一致 |
| 6 | `POST /admin/wecom/pull-contacts`(凭据未配置) | ✅ 同样 503 守门 |
| 7 | 无 token 调管理端接口 | ✅ HTTP 401「未登录」 |
| 8 | 503 场景数据零污染 | ✅ employees 仍为种子 2 条,wecom 操作日志 0 条(异常在写日志前抛出) |

## 发现并修复的问题

**bug:`REDIS_DATABASE` 占位符默认值为空串导致启动必挂**(`ec81289`)

- 现象:不设 `REDIS_DATABASE` 环境变量时,`spring.data.redis.database`(int)绑定空串失败,`APPLICATION FAILED TO START`,任何环境必现。
- 修复:`application.yaml` 中 `${REDIS_DATABASE:}` → `${REDIS_DATABASE:0}`(Redis 默认即 0 号库,语义不变)。

## 尚未验证(需真实凭据)

- 配置真实 `WECOM_CORP_ID / WECOM_AGENT_ID / WECOM_CORP_SECRET` 后的完整链路:拉取部门树→员工 upsert→四计数报告。
- 真实差异场景:离职置 inactive、回归激活、部门改名/迁移。
- gettoken 失败(错误 secret)时的 502 路径。

## 给后端的联调请求

需要提供企微三要素(corpId / agentId / corpSecret,通讯录只读权限),或确认用测试企业自验。其余我这边环境已全部就绪,拿到凭据配环境变量即可端到端跑通。
