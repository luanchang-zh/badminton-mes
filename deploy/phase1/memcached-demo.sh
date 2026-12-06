#!/bin/bash
# ==============================================================================
# Memcached 五条命令的现场演示：set / get / add / delete / getOrLoad
#
# 用途：答辩时被问「你怎么证明真用了 Memcached 而不只是配了个连接」，
# 直接跑这个脚本，每一步都能看到 Memcached 的原始响应。
#
# 用法：./memcached-demo.sh [memcached容器名]，默认 phase1-memcached-1
#
# 设计说明：直接用 nc 说 Memcached 文本协议，不经过应用层。
# 这样演示的是「Memcached 本身在正常工作」，与应用代码的缓存逻辑相互印证。
# ==============================================================================
set -u

CONTAINER="${1:-phase1-memcached-1}"

# Memcached 文本协议以 \r\n 分隔，最后用 quit 关闭连接。
# nc 在部分环境不接受 -q，这里用 printf 拼好整段协议再管道输入，兼容性最好。
memcached_command() {
  docker exec -i "$CONTAINER" sh -c "printf '$1\r\nquit\r\n' | nc 127.0.0.1 11211"
}

echo "=============================================="
echo "Memcached 命令演示  (容器: $CONTAINER)"
echo "=============================================="
echo ""

# ---- 0. 连通性 ----
echo "[0] 连通性检查"
VERSION=$(memcached_command "version")
echo "    $VERSION"
if ! echo "$VERSION" | grep -q "VERSION"; then
  echo "    × 连接失败，请确认容器在运行：docker ps | grep memcached"
  exit 1
fi
echo ""

# ---- 1. set：写入或覆盖 ----
echo "[1] set  —— 写入键值（已存在则覆盖）"
KEY_VALUE="{\"id\":1,\"code\":\"PRD-001\"}"
BYTE_LENGTH=${#KEY_VALUE}
echo "    命令: set demo:product:1 0 300 ${BYTE_LENGTH}"
echo "    写入: $KEY_VALUE  (${BYTE_LENGTH} 字节, TTL 300 秒)"
# 格式：set <key> <flags> <exptime> <bytes>\r\n<data>\r\n
docker exec -i "$CONTAINER" sh -c \
  "printf 'set demo:product:1 0 300 ${BYTE_LENGTH}\r\n${KEY_VALUE}\r\nquit\r\n' | nc 127.0.0.1 11211"
echo "    ↑ 期望 STORED"
echo ""

# ---- 2. get：读取 ----
echo "[2] get  —— 读取键值"
read_result=$(memcached_command "get demo:product:1")
echo "$read_result" | sed 's/^/    /'
if echo "$read_result" | grep -q "PRD-001"; then
  echo "    ✓ 读到刚写入的 JSON"
else
  echo "    × 没读到，检查上一步是否 STORED"
fi
echo ""

# ---- 3. add：仅当键不存在时写入 ----
echo "[3] add  —— 仅当键不存在时写入（已存在则失败）"
echo "    3a. 对已存在的键 add，期望 NOT_STORED"
# Memcached 协议里 <bytes> 必须与实际数据长度严格一致，
# 差一个字节就会 CLIENT_ERROR bad data chunk 并断开连接。
# 因此这里用 ${#变量} 算出真实长度，绝不硬编码。
ADD_EXISTING_VALUE='{"id":999}'
ADD_EXISTING_LENGTH=${#ADD_EXISTING_VALUE}
docker exec -i "$CONTAINER" sh -c \
  "printf 'add demo:product:1 0 300 ${ADD_EXISTING_LENGTH}\r\n${ADD_EXISTING_VALUE}\r\nquit\r\n' | nc 127.0.0.1 11211" \
  | sed 's/^/        /'

ADD_NEW_VALUE='{"id":2,"n":"new"}'
ADD_NEW_LENGTH=${#ADD_NEW_VALUE}
echo "    3b. 对新键 add，期望 STORED"
docker exec -i "$CONTAINER" sh -c \
  "printf 'add demo:product:2 0 300 ${ADD_NEW_LENGTH}\r\n${ADD_NEW_VALUE}\r\nquit\r\n' | nc 127.0.0.1 11211" \
  | sed 's/^/        /'
echo ""
echo "    add 与 set 的区别：set 无条件覆盖，add 只在不存时写入。"
echo "    这是分布式锁、防缓存击穿（只让一个请求回源）的实现基础。"
echo ""

# ---- 4. delete：删除 ----
echo "[4] delete —— 删除键"
docker exec -i "$CONTAINER" sh -c \
  "printf 'delete demo:product:1\r\nquit\r\n' | nc 127.0.0.1 11211" | sed 's/^/    /'
echo "    ↑ 期望 DELETED"
echo "    再 get 确认读不到："
memcached_command "get demo:product:1" | sed 's/^/        /'
echo "    ↑ 期望只有 END（已删除）"
echo ""

# ---- 5. getOrLoad 的缓存击穿防护语义 ----
echo "[5] 缓存击穿防护：add 的典型用法"
echo "    场景：缓存失效瞬间，多个并发请求同时回源数据库。"
echo "    做法：第一个请求 add 成功，其余 add 失败后等待并重读缓存。"
docker exec -i "$CONTAINER" sh -c \
  "printf 'delete demo:lock:rebuild\r\nquit\r\n' | nc 127.0.0.1 11211" > /dev/null
echo "    模拟 3 个并发请求抢同一把锁："
for request_index in 1 2 3; do
  response=$(docker exec -i "$CONTAINER" sh -c \
    "printf 'add demo:lock:rebuild 0 10 1\r\n1\r\nquit\r\n' | nc 127.0.0.1 11211")
  echo "        请求 $request_index -> $response"
done
echo ""
echo "    只有一个 STORED，其余两个 NOT_STORED —— 即只有一个请求会回源。"
echo ""

# ---- 6. 统计信息 ----
echo "[6] stats —— 命中率统计（性能报告的数据来源）"
memcached_command "stats" | grep -E "STAT (cmd_get|cmd_set|get_hits|get_misses|curr_items|total_items)" \
  | sed 's/^/    /'
echo ""
echo "    命中率 = get_hits / (get_hits + get_misses)"
echo "    bench.sh 正是采集 get_hits / get_misses 的增量来证明缓存生效。"
echo ""

# ---- 收尾 ----
echo "清理演示数据..."
for key in demo:product:2 demo:lock:rebuild; do
  docker exec -i "$CONTAINER" sh -c \
    "printf 'delete $key\r\nquit\r\n' | nc 127.0.0.1 11211" > /dev/null
done
echo ""
echo "=============================================="
echo "演示完成"
echo "=============================================="
