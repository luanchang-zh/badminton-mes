#!/bin/bash
# ==============================================================================
# 简易压测脚本：用 curl 串行/并发打指定接口，统计 QPS 与延迟分位。
#
# 为什么不用 ab/wrk：Windows 开发环境通常没有这两个工具，curl 是唯一保证可用的。
# 代价是 curl 每次都要新建进程，绝对 QPS 会低于专业压测工具，
# 但基线/优化两组的测量方式完全一致，相对对比仍然有效。
#
# 用法：./bench.sh <URL> <并发数> <总请求数> <标签>
# ==============================================================================
set -u

URL="$1"
CONCURRENCY="${2:-10}"
TOTAL="${3:-100}"
LABEL="${4:-bench}"

TMPDIR="$(mktemp -d)"
trap 'rm -rf "$TMPDIR"' EXIT

PER_WORKER=$(( (TOTAL + CONCURRENCY - 1) / CONCURRENCY ))

START=$(date +%s%N)

for w in $(seq 1 "$CONCURRENCY"); do
  (
    for i in $(seq 1 "$PER_WORKER"); do
      curl -s -o /dev/null -w "%{time_total}\n" "$URL" >> "$TMPDIR/w$w.txt" 2>/dev/null
    done
  ) &
done
wait

END=$(date +%s%N)
ELAPSED_MS=$(( (END - START) / 1000000 ))

cat "$TMPDIR"/w*.txt > "$TMPDIR/all.txt" 2>/dev/null
COUNT=$(wc -l < "$TMPDIR/all.txt" | tr -d ' ')

if [ "$COUNT" -eq 0 ]; then
  echo "[$LABEL] 无有效响应"
  exit 1
fi

python - "$TMPDIR/all.txt" "$ELAPSED_MS" "$COUNT" "$LABEL" "$CONCURRENCY" << 'PY'
import sys, io
path, elapsed_ms, count, label, concurrency = sys.argv[1:6]
vals = sorted(float(x) for x in io.open(path, encoding='utf-8').read().split() if x.strip())
n = len(vals)
elapsed_s = int(elapsed_ms) / 1000.0
def pct(p):
    idx = min(n - 1, max(0, int(round(p / 100.0 * n)) - 1))
    return vals[idx] * 1000
print("[%s] 并发=%s 请求=%d 耗时=%.2fs QPS=%.1f" % (
    label, concurrency, n, elapsed_s, n / elapsed_s if elapsed_s > 0 else 0))
print("  平均=%.1fms  中位=%.1fms  P95=%.1fms  P99=%.1fms  Max=%.1fms" % (
    sum(vals) / n * 1000, pct(50), pct(95), pct(99), vals[-1] * 1000))
PY
