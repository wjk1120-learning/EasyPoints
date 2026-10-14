#!/usr/bin/env bash
# 本地一键启动:读取 dev-local.env(不入库)中的环境变量后启动后端 jar
# 首次使用:cp dev-local.env.example dev-local.env 并填入真实值
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f dev-local.env ]; then
  echo "缺少 dev-local.env:请先执行 cp dev-local.env.example dev-local.env 并填入真实值"
  exit 1
fi
if [ ! -f target/easy-points-1.0.0.jar ]; then
  echo "缺少 target/easy-points-1.0.0.jar:请先执行 mvn package -DskipTests 打包"
  exit 1
fi

set -a
source dev-local.env
set +a

echo "启动后端:API_PORT=${API_PORT} MYSQL_PORT=${MYSQL_PORT} MYSQL_HOST=${MYSQL_HOST:-localhost}"
exec java -jar target/easy-points-1.0.0.jar
