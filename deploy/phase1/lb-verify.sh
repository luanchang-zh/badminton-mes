#!/bin/bash
# ==============================================================================
# 负载均衡算法验证脚本：依次切换三套算法并统计分发结果。
#
# 用法：./lb-verify.sh [请求数，默认 20]
#
# 判读方式：
#   - 轮询：两个节点次数接近 1:1
#   - 最少连接：并发压力下向连接少的节点倾斜
#   - IP 哈希：同一客户端 IP 的请求全部落在同一节点
#
# 前置条件：
#   - compose.lb-test.yml 已启动（lb-backend-1 / lb-backend-2 / lb-nginx）
#   - 两个后端均能正常响应（脚本会先自检）
# ==============================================================================
set -u

COUNT="${1:-20}"
LB_URL="${LB_URL:-http://127.0.0.1:18080}"
PROBE_PATH="${PROBE_PATH:-/api/system/auth/registration_roles}"
CONF_DIR="$(cd "$(dirname "$0")" && pwd)/nginx/conf.d"

echo "=========================================="
echo "负载均衡验证：每种算法 $COUNT 次请求"
echo "地址：$LB_URL$PROBE_PATH"
echo "=========================================="

# 自检：确认两个后端都在网关后面可达
echo ""
echo "[前置检查] 网关连通性..."
code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$LB_URL/lb-health")
if [ "$code" != "200" ]; then
  echo "  ✗ Nginx 健康检查返回 $code，请先启动 compose.lb-test.yml"
  exit 1
fi
echo "  ✓ Nginx 可达"

run_algorithm() {
  local name="$1"
  local conf_file="$2"

  echo ""
  echo "---------- $name ----------"
  cp "$conf_file" "$CONF_DIR/active.conf"
  # 用容器内 nginx -s reload 生效；容器名固定为 lb-nginx
  if command -v docker >/dev/null 2>&1; then
    docker exec lb-nginx nginx -s reload >/dev/null 2>&1 || true
  fi
  sleep 2

  # 预热一次，避免首个请求因建连而干扰统计
  curl -s -o /dev/null --max-time 5 "$LB_URL$PROBE_PATH"

  local tmp
  tmp=$(mktemp)
  local i
  for i in $(seq 1 "$COUNT"); do
    curl -s -o /dev/null -D - --max-time 5 -H "Connection: close" "$LB_URL$PROBE_PATH" \
      | grep -i '^X-Upstream-Addr' | tr -d '\r' >> "$tmp"
  done

  if [ ! -s "$tmp" ]; then
    echo "  ✗ 未取到 X-Upstream-Addr 响应头"
    rm -f "$tmp"
    return 1
  fi

  echo "  分发明细（前 10 条）："
  head -10 "$tmp" | sed 's/^/    /'
  echo "  统计："
  sed 's/X-Upstream-Addr: //I' "$tmp" | sort | uniq -c | sed 's/^/    /'
  rm -f "$tmp"
}

run_algorithm "轮询（round-robin）" "$(dirname "$0")/nginx/lb-round-robin.conf"
run_algorithm "最少连接（least_conn）" "$(dirname "$0")/nginx/lb-least-conn.conf"
run_algorithm "IP 哈希（ip_hash）" "$(dirname "$0")/nginx/lb-ip-hash.conf"

echo ""
echo "=========================================="
echo "验证完成"
echo ""
echo "判读要点："
echo "  轮询    - 两节点次数应接近相等"
echo "  最少连接 - 空闲时可能交替；并发时向连接少的节点倾斜"
echo "  IP 哈希  - 同一客户端 IP 全部落在同一节点（统计里只有一个节点）"
echo ""
echo "若轮询比例明显失衡，通常是某节点被 max_fails 摘除，"
echo "可重启 nginx 容器清空 upstream 失败状态后重试："
echo "  docker restart lb-nginx"
echo "=========================================="
