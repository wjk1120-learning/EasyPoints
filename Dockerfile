# 阶段1: 构建（Java 17 与 pom java.version 一致）
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /app

# 利用 Docker 缓存，先复制 pom.xml 下载依赖
COPY pom.xml .
RUN mvn dependency:go-offline -B

# 复制源码并编译（clean 必须保留：增量构建可能残留已删除的 mapper 资源导致启动失败）
COPY src ./src
RUN mvn clean package -DskipTests -B

# 阶段2: 运行
FROM eclipse-temurin:17-jre
WORKDIR /app

# 时区设置为上海（与业务时间口径一致；MySQL 连接串 serverTimezone 独立生效）
ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone

# 默认 prod profile：严格鉴权（关闭员工 employeeId 直登后门）+ JWT_SECRET 启动强校验；
# 测试环境可用 -e SPRING_PROFILES_ACTIVE=dev 覆盖
ENV SPRING_PROFILES_ACTIVE=prod

# 日志落盘目录（logback-spring.xml 经 logging.file.path 读取；挂卷持久化见 compose）
ENV LOGGING_FILE_PATH=/app/logs

# 应用配置一律走环境变量注入（MYSQL_*/REDIS_*/JWT_SECRET/WECOM_*/API_PORT），
# prod 配置母本已被 pom 排除出 jar，镜像内不含任何密码；
# 堆大小随容器 mem_limit 自适应（compose 侧 mem_limit=1g，堆约占 75%），
# 并保留 OOM 时快速失败的既有口径
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

# 非 root 运行；curl 供容器健康检查使用（compose 探测 /health）；
# uploads/logs 提前建目录并授权
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd -r -u 1001 appuser \
    && mkdir -p /app/uploads /app/logs \
    && chown -R appuser:appuser /app
USER appuser

# 复制构建产物
COPY --from=builder --chown=appuser:appuser /app/target/easy-points-1.0.0.jar app.jar

# 服务端口由 API_PORT 环境变量注入（application.yaml 不设默认值；compose 显式固定 3000）
EXPOSE 3000

# exec 保证 java 直接作为 PID 1 收到 SIGTERM（优雅停机），不依赖 shell 实现细节
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
