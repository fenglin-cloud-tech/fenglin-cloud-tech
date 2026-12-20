#!/usr/bin/env bash
# 丰麟云枢 · 第二轮性能补强 · 瓶颈定位取证脚本
#
# 目的：在同一次加压窗口内同时采集三类证据，保证「结论 → 证据」可对齐：
#   1) PostgreSQL：`pg_stat_statements` 按总耗时排序的 SQL 榜单（含 calls / mean / rows）
#                  与 `pg_stat_activity` 等待事件快照（区分锁等待 lock / IO / CPU）；
#   2) JVM：目标服务 3 次线程转储（间隔 3s，用于识别热点方法与被阻塞线程栈）；
#   3) 连接池与资源：复用 docs/perf/collect-metrics.py（CPU / 内存 / PG 连接数）。
#
# 用法：
#   docs/perf/p52-profiling.sh bi 50          # 场景脚本名 + 并发档位
#   docs/perf/p52-profiling.sh mom-mrp 6
#   docs/perf/p52-profiling.sh expense-submit 200
# 环境变量：
#   FL_LABEL     结果目录名（默认 p52-profiling）
#   FL_HOLD      稳态时长秒（默认 90）
#   FL_JAVA_HOME JDK 路径（jstack 用，默认 ~/tools/jdk-21.0.13.1+2）
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SCENARIO="${1:?用法: p52-profiling.sh <scenario> <vus>}"
VUS="${2:?用法: p52-profiling.sh <scenario> <vus>}"
LABEL="${FL_LABEL:-p52-profiling}"
HOLD="${FL_HOLD:-90}"
OUT="$ROOT/docs/perf/results/$LABEL"
mkdir -p "$OUT/threads"

# PATH：JDK 用 FL_JAVA_HOME，k6 优先 FL_K6，其次 PATH 里的 k6，最后回落 ~/tools 约定目录
K6_BIN="${FL_K6:-$(command -v k6 || echo "$HOME/tools/k6-v0.54.0-linux-amd64/k6")}"
JAVA_PREFIX="${FL_JAVA_HOME:-$HOME/tools/jdk-21.0.13.1+2}"
export PATH="$JAVA_PREFIX/bin:$(dirname "$K6_BIN"):$HOME/bin:$PATH"
[ -x "$K6_BIN" ] || { echo "找不到 k6（设置 FL_K6 指向二进制）"; exit 1; }
export FL_DB_USER="${FL_DB_USER:-flperf}"
# pg_stat_statements / pg_stat_activity 全量视图需要超级用户或 pg_read_all_stats 角色，
# 业务账号（flperf）只有自身会话可见，因此取证用管理账号，业务请求仍走 flperf（RLS 生效）。
STATS_USER="${FL_PGSTAT_USER:-pgadmin}"
STATS_PASSWORD="${FL_PGSTAT_PASSWORD:-PgAdmin#2026fl}"
PSQL_ARGS=(-h "${FL_DB_HOST:-127.0.0.1}" -p "${FL_DB_PORT:-5432}" -U "$STATS_USER" -d postgres)

# 场景 → 需要抓线程栈的服务进程（按 jar 名匹配，不依赖 PID 文件）
declare -A SERVICES=(
  [bi]="fl-biz-bi"
  [mom-mrp]="fl-biz-mom"
  [expense-submit]="fl-biz-expense fl-biz-workbench fl-mid-audit"
  [write-mix]="fl-biz-expense fl-biz-workbench fl-mid-audit fl-biz-ai"
  [read-mix]="fl-biz-workbench fl-biz-fin fl-biz-hcm"
)
TARGETS="${SERVICES[$SCENARIO]:-fl-biz-workbench}"

pg() { PGPASSWORD="$STATS_PASSWORD" psql "${PSQL_ARGS[@]}" -tA -F '|' -c "$1"; }

# 同机只允许一个压测进程：否则两个 k6 抢 5 vCPU，采到的分位没有可比性。
for _ in $(seq 1 120); do
  if ! pgrep -f "k6 run" >/dev/null 2>&1; then break; fi
  echo "  · 等待其他 k6 压测结束（同机并行会互相污染）"
  sleep 10
done

echo "==> 清零 pg_stat_statements"
pg "select pg_stat_statements_reset()" >/dev/null

echo "==> 启动资源采样"
python3 "$ROOT/docs/perf/collect-metrics.py" --out "$OUT/$SCENARIO-$VUS-metrics.csv" --interval 5 &
SAMPLER=$!

echo "==> 加压：$SCENARIO @ $VUS VU（稳态 ${HOLD}s）"
FL_STAGES="${VUS}:${HOLD}" k6 run \
  --summary-export "$OUT/$SCENARIO-$VUS-summary.json" \
  --out "csv=$OUT/$SCENARIO-$VUS-requests.csv" \
  --quiet "$ROOT/docs/perf/k6/$SCENARIO.js" > "$OUT/$SCENARIO-$VUS-k6.txt" 2>&1 &
K6_PID=$!

# k6 先跑 15s ramp + 15s 稳态再抓栈，避免抓到启动抖动
sleep 30
for round in 1 2 3; do
  for name in $TARGETS; do
    pid="$(pgrep -f "$name-0.1.0-SNAPSHOT.jar" | head -1)"
    if [ -n "${pid:-}" ]; then
      jstack -l "$pid" > "$OUT/threads/$name-$round.txt" 2>/dev/null
      # 统计该服务 RUNNABLE / WAITING / 锁等待 TOP 栈帧，便于报告直接引用
      grep -A6 '"http-nio' "$OUT/threads/$name-$round.txt" 2>/dev/null | head -40 \
        > "$OUT/threads/$name-$round-http.txt"
    fi
  done
  # 数据库侧等待事件快照：区分 lock / IO / CPU
  pg "select coalesce(wait_event_type,'CPU'), coalesce(wait_event,'-'), count(*)
      from pg_stat_activity where datname like 'fl\_%' group by 1,2 order by 3 desc" \
    > "$OUT/$SCENARIO-$VUS-wait-$round.txt"
  sleep 3
done

wait "$K6_PID"
kill "$SAMPLER" 2>/dev/null; wait "$SAMPLER" 2>/dev/null

echo "==> PostgreSQL 慢 SQL 榜单（按总耗时，含 calls/mean/rows）"
pg "select round(total_exec_time::numeric,1) as total_ms, calls,
           round(mean_exec_time::numeric,2) as mean_ms, rows,
           left(regexp_replace(query, '\s+', ' ', 'g'), 220)
    from pg_stat_statements
    where query not like '%pg_stat_statements%'
    order by total_exec_time desc limit 25" > "$OUT/$SCENARIO-$VUS-pgstat.txt"
cat "$OUT/$SCENARIO-$VUS-pgstat.txt"

echo "==> 连接池/锁等待（运行结束后剩余状态）"
pg "select state, wait_event_type, wait_event, count(*) from pg_stat_activity
    where datname like 'fl\_%' group by 1,2,3 order by 4 desc" \
  > "$OUT/$SCENARIO-$VUS-pg-activity.txt"

echo "==> 结果：$OUT（summary / pgstat / wait / threads）"
