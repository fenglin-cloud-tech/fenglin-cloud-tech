#!/usr/bin/env bash
# 丰麟云枢 · P3 压测执行器
# 一条命令重跑：读取 docs/perf/k6/*.js，按「读/写分离」顺序执行，落原始结果与系统指标。
#
#   docs/perf/run-scenarios.sh baseline                  # 跑全部场景，结果落 docs/perf/results/baseline
#   docs/perf/run-scenarios.sh after --only read-mix,fin # 优化后回归指定场景
#   FL_STAGES="10:60,50:60" docs/perf/run-scenarios.sh smoke --only read-mix
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
LABEL="${1:-baseline}"
shift || true
ONLY=""
RESEED="${FL_RESEED:-0}"
while [ $# -gt 0 ]; do
  case "$1" in
    --only) ONLY="$2"; shift 2 ;;
    --reseed) RESEED=1; shift ;;
    *) echo "未知参数：$1"; exit 1 ;;
  esac
done

K6="${K6:-k6}"
OUT="$ROOT/docs/perf/results/$LABEL"
mkdir -p "$OUT"
INTERVAL="${FL_SAMPLE_INTERVAL:-5}"

ALL="auth workbench hcm fin scm bi expense ai mom-mrp read-mix write-mix"
if [ -n "$ONLY" ]; then
  ALL="$(echo "$ONLY" | tr ',' ' ')"
fi

echo "==> 场景：$ALL"
echo "==> 结果目录：$OUT"

for scenario in $ALL; do
  script="$ROOT/docs/perf/k6/$scenario.js"
  [ -f "$script" ] || { echo "缺少脚本 $script"; exit 1; }
  echo
  echo "===== [$scenario] $(date '+%H:%M:%S') ====="
  if [ "$RESEED" = "1" ]; then
    # 读/写隔离：每个场景前把数据恢复到同一规模，避免上一个写场景把待办/报销灌大后污染下一场景
    python3 "$ROOT/scripts/perf/seed.py" --reset \
      --out "$ROOT/docs/perf/results/seed-summary.json" >/dev/null || exit 1
    echo "  · 数据已重置到基线规模"
  fi
  python3 "$ROOT/docs/perf/collect-metrics.py" \
    --out "$OUT/$scenario-metrics.csv" --interval "$INTERVAL" &
  SAMPLER=$!
  sleep 2
  "$K6" run \
    --summary-export "$OUT/$scenario-summary.json" \
    --out "csv=$OUT/$scenario-requests.csv" \
    --tag "run=$LABEL" \
    --quiet \
    "$script" 2>&1 | tail -40
  kill "$SAMPLER" 2>/dev/null
  wait "$SAMPLER" 2>/dev/null
  echo "----- [$scenario] 完成 $(date '+%H:%M:%S') -----"
done

# 汇总本次全部场景的关键分位到一张 CSV，便于报告直接引用
python3 "$ROOT/docs/perf/summarize.py" --dir "$OUT" || true
echo "==> 全部完成：$OUT"
