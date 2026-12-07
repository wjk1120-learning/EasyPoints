# Easy-Points 易积分系统后端

> Spring Boot 重构版：双积分台账 + 企微小程序员工端 + 管理后台 API。
> 设计依据：`backend-design.md`（接口/契约）与 `database-design.md`（表结构/约束），两份规格书均为自包含。

## 技术栈

| 关注点 | 选型 |
| --- | --- |
| 框架 | Spring Boot 4.1.1（锁定）+ Java 17 |
| Web | spring-boot-starter-web（MVC）+ Jackson 3（`spring-boot-starter-jackson`，Boot 4 不再随 web 附带） |
| 数据访问 | MyBatis（mybatis-spring-boot-starter 4.0.0，与 Boot 4.x 配套）；SQL 显式列名、禁 `select *` |
| JWT | jjwt 0.13.0（HS256 锁定；Access 2h + Refresh 白名单旋转） |
| Redis | spring-boot-starter-data-redis（Lettuce 懒连接）：令牌黑名单/版本号、幂等与分布式锁、企微 token 缓存 |
| 密码 | spring-security-crypto 的 BCryptPasswordEncoder（仅此用途，不引入 Security 过滤链） |
| Excel | EasyExcel 4.0.3 |
| 测试 | JUnit5（纯单测不起 Spring 上下文；Testcontainers 集成测试见设计 §12 待补） |

## 目录结构（按 feature 划顶层包）

```
com.yidian.easypoints
├── common/          # 技术基础设施：统一响应（response）、上传存储、Redis 工具/锁、Jackson 配置、共享实体（Department/Employee）
├── auth/            # 横切安全域：JWT、刷新令牌旋转/撤族、黑名单+版本号、双拦截器、登录防爆破、dev 冒充过滤器
├── mapper/          # 全部 MyBatis Mapper 接口（XML 在 resources 同包路径）
├── point/           # 积分：PointsLedgerService 唯一入账口、单笔/批量/冲正、明细/首页/大厅/双榜
├── mall/            # 礼品 + 兑换订单（状态机/退分回补库存/单人限兑）
├── task/            # 任务 + 领取/提交/审核（通过双积分入账）
├── application/     # 积分申请（幂等锁 + 审核）
├── appeal/          # 申诉（四类目标一次性 + 两阶段审核）
├── rule/            # 规则中心（版本递增，仅 published 员工可见）
├── vote/            # 投票评审（派生状态；不触碰积分台账）+ 到点通知任务
├── notification/    # 通知中心、outbox worker（SKIP LOCKED 认领）、角标、消息格式化
├── system/          # 员工管理、操作日志富化、工作台、四类 Excel 导出、健康检查
└── wecom/           # 企微 API：免登 code2user、token 缓存、通讯录同步、消息派发
```

包名全小写（Java 规范）；模块内子包：`controller` / `service`（+`impl`）/ `pojo`（`dto`/`entity`/`vo`）/ `enums` / `config` 等。
依赖单向：`common ← 业务模块 → mapper`；auth 独立横切；跨模块能力接口定义在 common（`WeComIdentityClient`/`WeComMessageChannel`）、实现留在 wecom。

## 快速开始

```bash
# 1. 建库（MySQL 8.0.16+）：
#    mysql -u root -p < src/main/resources/db/01-schema.sql
#    mysql -u root -p < src/main/resources/db/02-seed.sql   # 种子：管理员 admin / rd_manager，初始密码均为 admin123

# 2. 运行（dev；默认连 localhost MySQL/Redis，可用环境变量覆盖。
#    端口不设默认值，须显式注入 API_PORT，否则落到 Spring 默认 8080）
API_PORT=3000 mvn spring-boot:run

# 3. 测试（纯 JUnit5，不需要数据库）
mvn test

# 4. 打包
mvn clean package
```

- 健康检查：`GET http://localhost:3000/health`
- 管理端登录：`POST /admin/auth/login` `{"username":"admin","password":"admin123"}`
- 员工端联调直登（仅 dev profile）：`POST /miniapp/auth/login` `{"employeeId":1}`（非 dev 环境一律 401，生产只收企微免登 code）
- dev 调试冒充（仅 dev profile，且未携带 Authorization 时生效）：请求头 `x-admin-id: admin-root|admin-rd|数字`、`x-employee-id: emp-001|emp-002|数字`
- API 全索引见 [Easy-Points-API.md](./Easy-Points-API.md)

## 部署（docker compose，单 app 容器）

部署形态：**仅应用一个容器**，直连服务器自备的 MySQL/Redis（不容器化数据库）；对外直接发布端口，HTTPS 由外部网关/负载均衡处理。

```bash
# 0) 准备 db/ 目录（不入库，需从开发机拷贝，含 01-04 四个 SQL）
# 1) 服务器 MySQL 手工建库（应用专用账号仅授权业务库；root 只留给运维）：
mysql -u root -p < src/main/resources/db/01-schema.sql
mysql -u root -p < src/main/resources/db/02-seed.sql   # 种子：初始管理员 admin/admin123，上线前改密
#    ⚠ 03/04 是存量库升级脚本（v4.4 广播 CHECK / v4.5 任务范围限员），全新库勿执行
# 2) 配置环境变量：cp .env.example .env 后填真实值
#    （服务器 MySQL/Redis 地址与账号、JWT_SECRET、企微三要素；带 :? 的变量缺失时
#     docker compose 直接报错拒绝起栈，不会带默认密码启动）
# 3) 起栈（应用镜像本地构建）
docker compose up -d --build
```

- **凭据口径**：真实值一律放 `.env`（gitignore 拦截，绝不提交）；compose 中无任何密码默认值。
- **对外端口**：`API_PORT`（默认 3000）直连发布；容器内监听同端口，healthcheck 随之生效。
- **数据持久化**：**上传与日志均同路径挂载宿主机磁盘**——`.env` 的 `UPLOAD_FILE_PATH`（礼品封面/佐证图，默认 `/var/data/easy-points/uploads`）与 `LOGGING_FILE_PATH`（JSON 日志，默认 `/var/log/easy-points`），**容器内写入路径=宿主机查看路径**。部署前置（目录缺失启动/上传报错）：`mkdir -p "$UPLOAD_FILE_PATH" "$LOGGING_FILE_PATH" && chown -R 1001:1001 "$UPLOAD_FILE_PATH" "$LOGGING_FILE_PATH"`。
- **日志双通道**：`docker compose logs -f`（人读格式，快速排障）+ 宿主机 `LOGGING_FILE_PATH` 目录（**JSON 行**：`easy-points.log` 全量 / `easy-points-error.log` 仅 ERROR，SLS/ELK 免解析采集；按天+100MB 滚动 gzip，保留 30 天，全量 2GB/错误 1GB 封顶）。排障入口顺序：error 文件看异常 → 按 `traceId` 在全量文件搜同链路 → 耗时看"请求完成"行。
- **Redis 依赖**：鉴权即时撤销/幂等锁/企微 token 缓存/outbox 派发互斥依赖 Redis，建议服务器 Redis 常驻；短时故障应用可降级运行（鉴权 fail-open），但企微消息派发会暂停。
- 健康检查：`docker compose ps` 看 app 容器状态（探活 `/health`，MySQL 不可达即 unhealthy）。
- 内存：容器 `mem_limit 1g`，JVM 堆按 `MaxRAMPercentage=75%` 自适应。

## 环境变量与生产配置

敏感配置绝不入库、不进 jar：开发环境零配置（`application.yaml` 内置 localhost 默认值，也可用下表环境变量覆盖）；**生产真实值维护在 `src/main/resources/application-prod.yaml`**——已 gitignore 拦截、且 pom 资源排除使其不打包进 jar。该文件是母本：本地以 prod 运行前复制到项目根、部署时放到 jar 同级目录（Spring Boot 优先读取外部文件并覆盖 classpath 配置）。需填直接值：MySQL/Redis 连接、`easypoints.jwt.secret`（≥32 字节，缺失/过短/默认值启动即失败）、企微三要素；未列出项继承 `application.yaml`。环境变量注入依然可用（占位符保留在 `application.yaml` 中），两种方式二选一。

| 变量 | 用途 | 默认 |
| --- | --- | --- |
| API_PORT | 服务端口（无默认值，不设则 Spring 默认 8080） | 8080 |
| MYSQL_HOST / MYSQL_PORT / MYSQL_USER / MYSQL_PASSWORD / MYSQL_DATABASE | 数据库连接 | localhost:3306 root/(空)/easy_points |
| REDIS_HOST / REDIS_PORT / REDIS_PASSWORD | 黑名单/版本号、幂等锁、企微 token 缓存 | localhost:6379/空 |
| JWT_SECRET | HS256 密钥（≥32 字节；prod 为开发默认值即拒绝启动） | 开发默认值 |
| SPRING_PROFILES_ACTIVE | prod 启用密钥强校验 | dev |
| UPLOAD_DIR / UPLOAD_MAX_BYTES | 上传目录 / 单文件上限 | ./uploads / 5MB |
| ENABLE_OUTBOX_WORKER | 注册 outbox 定时派发 | false |
| OUTBOX_INTERVAL_MS / OUTBOX_BATCH_SIZE / OUTBOX_MAX_RETRIES / OUTBOX_PROCESSING_TIMEOUT_SEC | worker 参数 | 5000 / 50 / 3 / 60 |
| WECOM_CORP_ID / WECOM_AGENT_ID / WECOM_CORP_SECRET | 企微免登与真实消息（空=mock 链路） | — |
| WECOM_MOCK_FAIL | 联调模拟派发失败 | false |
| CORS_ALLOWED_ORIGINS | 跨域白名单（逗号分隔；空=同源部署） | 空 |

## 核心设计决策（速览）

- **双积分**：`points_balance`（实时，可消费）与 `cumulative_points`（实际，终身累计）只经 `PointsLedgerService.post()` 同事务变动；余额=Σ流水恒等式，流水表 append-only（触发器兜底）。
- **兑换仅扣实时积分**；驳回/取消退分仅还实时积分（`chk_pr_exchange_not_cumulative` 双保险）。
- **双令牌**：Access（JWT/HS256，2h，jti+ver 即时撤销）+ Refresh（不透明串 DB 白名单，旋转链 + 泄露撤族）。
- **Redis 红线**：只承担即时撤销/幂等锁/可丢弃缓存；故障时员工端 fail-open、管理端 fail-closed、幂等放行退化——永不影响 MySQL 权威数据。
- **outbox**：`FOR UPDATE SKIP LOCKED` 原子认领 + 超时回收 + 失败重试上限，Redis 锁仅防空转。
- **时间**：全链路 `Instant`，ISO-8601 带 Z 恒含毫秒（`2026-09-28T07:21:33.000Z`），月份归组取前 7 位。

## 测试与验收

- `mvn test`：56 个纯 JUnit5 单测（台账矩阵/订单状态机/JWT 三断言/消息格式化/投票派生状态/日志富化/分页钳制）。
- 集成测试（Testcontainers MySQL 8 + 第 12 章 18 条存量用例迁移）按设计文档 P0 验收计划补充，当前未包含。
