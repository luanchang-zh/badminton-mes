#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_FILE="${SCRIPT_DIR}/docker-compose.phase1.yml"
MYSQL_ROOT_PASSWORD="${MYSQL_ROOT_PASSWORD:-change-me-root}"
MYSQL_REPL_PASSWORD="${MYSQL_REPL_PASSWORD:-repl-change-me}"

echo "[1/5] 准备 Nginx 负载均衡默认配置 (lb-round-robin.conf -> conf.d/active.conf)..."
if [ ! -f "${SCRIPT_DIR}/nginx/conf.d/active.conf" ]; then
  cp "${SCRIPT_DIR}/nginx/lb-round-robin.conf" "${SCRIPT_DIR}/nginx/conf.d/active.conf"
fi

echo "[2/5] 启动基础中间件（mysql-master / mysql-slave / redis / memcached / rabbitmq）..."
docker compose -f "${COMPOSE_FILE}" up -d --wait mysql-master mysql-slave redis memcached rabbitmq

echo "[3/5] 启动 backend-1 执行主库 Flyway 迁移并等待健康..."
docker compose -f "${COMPOSE_FILE}" up -d --build --wait backend-1

echo "[4/5] 检查并幂等初始化 MySQL GTID 主从复制..."
REPLICA_IO=$(docker compose -f "${COMPOSE_FILE}" exec -T mysql-slave   mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" -N -s -e "SHOW REPLICA STATUS\G"   | awk -F': ' '/Replica_IO_Running:/ {print $2}' | tr -d '\r' || true)

if [ "${REPLICA_IO}" != "Yes" ]; then
  docker compose -f "${COMPOSE_FILE}" exec -T mysql-slave     mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
STOP REPLICA;
CHANGE REPLICATION SOURCE TO
  SOURCE_HOST='mysql-master',
  SOURCE_USER='repl',
  SOURCE_PASSWORD='${MYSQL_REPL_PASSWORD}',
  SOURCE_AUTO_POSITION=1,
  GET_SOURCE_PUBLIC_KEY=1;
START REPLICA;
SQL
  sleep 2
  docker compose -f "${COMPOSE_FILE}" exec -T mysql-slave     mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" -e "SHOW REPLICA STATUS\G"     | grep -E "Replica_IO_Running|Replica_SQL_Running|Seconds_Behind_Source"
else
  echo "MySQL 主从复制已处于运行状态（Replica_IO_Running=Yes）。"
fi

echo "[5/5] 启动其余业务进程与代理节点..."
docker compose -f "${COMPOSE_FILE}" up -d --build backend-2 report-service rag-service tomcat-1 tomcat-2 nginx-lb frontend

echo "=== 当前编排状态 ==="
docker compose -f "${COMPOSE_FILE}" ps
echo "Nginx 负载均衡入口: http://127.0.0.1:${MES_P1_LB_PORT:-18080}/lb-health"
echo "RabbitMQ 控制台:     http://127.0.0.1:${MES_P1_RABBITMQ_UI_PORT:-15672}"
echo "报表只读服务:        http://127.0.0.1:${MES_P1_REPORT_PORT:-18093}"
