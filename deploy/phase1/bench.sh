#!/bin/bash
# ==============================================================================
# 压测脚本：统计 QPS、延迟分位、错误率，可选采集 Memcached 命中率。
#
# 为什么不用 ab/wrk：Windows 开发环境通常没有这两个工具，curl 是唯一保证可用的。
# 这里用 Python 的线程池发请求，比 bash 后台子 shell 更可靠
# （Git Bash 下子 shell 偶尔提前退出，实测 160 个请求只跑到 26 个）。
#
# 用法：
#   ./bench.sh <URL> [并发数] [总请求数] [标签] [memcached容器名]
#
# 示例：
#   ./bench.sh http://127.0.0.1:18099/api/production/products/3 8 160 "缓存开启" phase1-memcached-1
#
# 输出解读：
#   - 错误率必须为 0；非 0 说明请求失败却被计入 QPS，数据不可信
#   - 传了 memcached 容器名时，会打印该轮期间 get_hits/get_misses 的增量，
#     用命中率证明「读到的是缓存」而不是「数据库恰好也很快」
# ==============================================================================
set -u

URL="$1"
CONCURRENCY="${2:-10}"
TOTAL="${3:-100}"
LABEL="${4:-bench}"
MEMCACHED_CONTAINER="${5:-}"

# ---- Memcached 统计采集（可选）----
# 压测前后各取一次 stats，用增量而非累计值，避免受之前流量干扰。
read_memcached_stat() {
  local stat_key="$1"
  if [ -z "$MEMCACHED_CONTAINER" ]; then
    echo ""
    return
  fi
  docker exec "$MEMCACHED_CONTAINER" \
    sh -c "printf 'stats\r\nquit\r\n' | nc 127.0.0.1 11211" 2>/dev/null \
    | awk -v k="$stat_key" '$2 == k {print $3}' | head -1
}

HITS_BEFORE=$(read_memcached_stat get_hits)
MISSES_BEFORE=$(read_memcached_stat get_misses)

# 用当前目录的相对路径，不用 mktemp：
# Git Bash 的 /tmp 与 Windows Python 的路径解析不一致，会导致文件找不到。
RESULT_FILE="./bench_result_$$.txt"
trap 'rm -f "$RESULT_FILE"' EXIT

# ---- 预热 ----
# 让 JIT 编译、连接池、缓存都进入稳态，避免前几个请求的高延迟把分位数拉高。
WARMUP="${WARMUP:-10}"
echo "[$LABEL] 预热 ${WARMUP} 次..."
for _ in $(seq 1 "$WARMUP"); do
  curl -s -o /dev/null --max-time 10 "$URL" 2>/dev/null
done

PYTHON_BIN=$(command -v python3 || command -v python)
START=$(date +%s%N)

"$PYTHON_BIN" - "$URL" "$CONCURRENCY" "$TOTAL" "$RESULT_FILE" << 'PYCONC'
import sys
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor

url = sys.argv[1]
concurrency = int(sys.argv[2])
total = int(sys.argv[3])
result_path = sys.argv[4]


def one_request(_index):
    """发起一次请求，返回（耗时秒, HTTP 状态码）。状态码 0 表示连接层失败。"""
    started_at = time.time()
    status = 0
    try:
        with urllib.request.urlopen(url, timeout=30) as response:
            status = response.status
            response.read()
    except urllib.error.HTTPError as http_error:
        status = http_error.code
    except Exception:
        status = 0
    return time.time() - started_at, status


with ThreadPoolExecutor(max_workers=concurrency) as pool:
    outcomes = list(pool.map(one_request, range(total)))

with open(result_path, "w", encoding="utf-8") as sink:
    for duration_seconds, status_code in outcomes:
        sink.write("%.6f %d\n" % (duration_seconds, status_code))
PYCONC

END=$(date +%s%N)
ELAPSED_MS=$(( (END - START) / 1000000 ))

HITS_AFTER=$(read_memcached_stat get_hits)
MISSES_AFTER=$(read_memcached_stat get_misses)

if [ ! -s "$RESULT_FILE" ]; then
  echo "[$LABEL] 无有效响应"
  exit 1
fi

"$PYTHON_BIN" - "$RESULT_FILE" "$ELAPSED_MS" "$LABEL" "$CONCURRENCY" \
         "${HITS_BEFORE:-}" "${HITS_AFTER:-}" "${MISSES_BEFORE:-}" "${MISSES_AFTER:-}" << 'PYSTAT'
import io
import sys

(path, elapsed_ms, label, concurrency,
 hits_before, hits_after, misses_before, misses_after) = sys.argv[1:9]

elapsed_seconds = int(elapsed_ms) / 1000.0
durations = []
status_counts = {}
request_total = 0

for line in io.open(path, encoding="utf-8"):
    line = line.strip()
    if not line:
        continue
    parts = line.split()
    if len(parts) != 2:
        continue
    request_total += 1
    try:
        durations.append(float(parts[0]))
    except ValueError:
        continue
    status_counts[parts[1]] = status_counts.get(parts[1], 0) + 1

success_count = status_counts.get("200", 0)
error_count = request_total - success_count
error_rate = error_count / request_total * 100 if request_total else 0.0

print("[%s] 并发=%s 请求=%d 耗时=%.2fs QPS=%.1f"
      % (label, concurrency, request_total, elapsed_seconds,
         request_total / elapsed_seconds if elapsed_seconds > 0 else 0))
print("  状态码分布: %s" % (dict(sorted(status_counts.items())) or "-"))

# 错误率非 0 是数据不可信的信号，必须明确提示而不是静默带过。
if error_rate > 0:
    print("  !! 错误率 %.1f%% —— QPS 包含失败请求，本次数据不可用于对比" % error_rate)

if durations and success_count > 0:
    values = sorted(durations)
    count = len(values)

    def percentile(p):
        """按百分位取值，向上取整定位，避免小样本取到 0 号元素。"""
        index = min(count - 1, max(0, int(round(p / 100.0 * count)) - 1))
        return values[index] * 1000

    print("  平均=%.1fms  中位=%.1fms  P95=%.1fms  P99=%.1fms  Max=%.1fms"
          % (sum(values) / count * 1000, percentile(50), percentile(95),
             percentile(99), values[-1] * 1000))

# Memcached 命中率：证明读到的是缓存，而不是数据库恰好也很快
if hits_before and hits_after and misses_before and misses_after:
    try:
        hit_delta = int(hits_after) - int(hits_before)
        miss_delta = int(misses_after) - int(misses_before)
        lookups = hit_delta + miss_delta
        if lookups > 0:
            print("  Memcached: 命中 %d / 未命中 %d，命中率 %.1f%%"
                  % (hit_delta, miss_delta, hit_delta / lookups * 100))
        else:
            print("  Memcached: 本轮无读操作")
    except ValueError:
        print("  Memcached: 统计解析失败（原始值 %s/%s）" % (hits_after, misses_after))
PYSTAT
