#!/usr/bin/env bash
# 丰麟云枢 · 门禁 1：Outbox 分片中继排空能力与积压回压测量
#
# 口径：单独拉起一个费用域实例（PG profile），把审计与领域事件订阅方都指向本地 stub，
# 这样测到的是「中继 + Outbox 表（claim/mark）」的排空能力，不含订阅方写库成本；
# 端到端（含工作台/审计落库）的排空速率由 expense-submit 200 VU 场景的 SENT 速率给出。
#
# 用法：
#   scripts/perf/outbox-drain.sh                       # 默认 4 worker / 500 批 / 200ms，10 万条
#   FL_RELAY_WORKERS=8 scripts/perf/outbox-drain.sh    # 测 8 分片
#   FL_DRAIN_EVENTS=200000 scripts/perf/outbox-drain.sh
#
# 依赖：PostgreSQL 已启动且 17 个库已迁移（先跑 scripts/perf/up.sh 或至少费用域启动过一次）、
#       backend/domains/expense/target/fl-biz-expense-0.1.0-SNAPSHOT.jar 已构建（mvn -DskipTests package）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DB="${FL_DRAIN_DB:-fl_expense}"
TENANTS="${FL_DRAIN_TENANTS:-16}"
EVENTS="${FL_DRAIN_EVENTS:-100000}"
WORKERS="${FL_RELAY_WORKERS:-4}"
BATCH="${FL_RELAY_BATCH:-500}"
POLL_MS="${FL_RELAY_POLL_MS:-200}"
STUB_PORT="${FL_DRAIN_STUB_PORT:-18099}"
SVC_PORT="${FL_DRAIN_SVC_PORT:-18105}"
TIMEOUT_S="${FL_DRAIN_TIMEOUT_S:-300}"
OUT="${FL_DRAIN_OUT:-$ROOT/docs/perf/results/p54-gate/outbox-drain.csv}"

PGHOST="${FL_DB_HOST:-127.0.0.1}"
PGPORT="${FL_DB_PORT:-5432}"
PGUSER="${FL_DB_USER:-fenglin}"
export PGPASSWORD="${FL_DB_PASSWORD:?请先注入 FL_DB_PASSWORD（压测库口令），禁止硬编码}"
PSQL="$(command -v psql || echo /home/trae/bin/psql)"
JAR="$ROOT/backend/domains/expense/target/fl-biz-expense-0.1.0-SNAPSHOT.jar"
[ -f "$JAR" ] || { echo "缺少 $JAR，请先 mvn -DskipTests package"; exit 1; }

mkdir -p "$(dirname "$OUT")"
STUB_LOG="$(mktemp)"
SVC_LOG="$(mktemp)"
SVC_PID=""
STUB_PID=""

cleanup() {
  [ -n "$SVC_PID" ] && kill "$SVC_PID" 2>/dev/null || true
  [ -n "$STUB_PID" ] && kill "$STUB_PID" 2>/dev/null || true
  sleep 1
  [ -n "$SVC_PID" ] && kill -9 "$SVC_PID" 2>/dev/null || true
  [ -n "$STUB_PID" ] && kill -9 "$STUB_PID" 2>/dev/null || true
  rm -f "$STUB_LOG" "$SVC_LOG"
}
trap cleanup EXIT

psql_db() {
  "$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$DB" -v ON_ERROR_STOP=1 -tAc "$1"
}

echo "==> 启动事件订阅 stub :$STUB_PORT"
python3 "$ROOT/scripts/perf/event-stub.py" "$STUB_PORT" >"$STUB_LOG" 2>&1 &
STUB_PID=$!
sleep 1

echo "==> 启动被测费用域实例 :$SVC_PORT（workers=$WORKERS batch=$BATCH poll=${POLL_MS}ms）"
export SPRING_PROFILES_ACTIVE=postgres
export FL_DB_HOST="$PGHOST" FL_DB_PORT="$PGPORT" FL_DB_USER="$PGUSER"
export FL_RLS_ENABLED="${FL_RLS_ENABLED:-true}"
export FL_EVENTS_TRANSPORT=http
export FL_AUDIT_URI="http://127.0.0.1:$STUB_PORT"
export FL_EXPENSE_EVENT_SUBSCRIBERS="http://127.0.0.1:$STUB_PORT/internal/events"
export FL_EXPENSE_HCM_SYNC_ENABLED=false
export FL_JWT_SECRET="${FL_JWT_SECRET:-$(python3 -c 'import secrets;print(secrets.token_hex(32))')}"
export FL_CRYPTO_SALT="${FL_CRYPTO_SALT:-$(python3 -c 'import secrets;print(secrets.token_hex(16))')}"
JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"
setsid nohup "$JAVA_BIN" -Xms96m -Xmx320m -XX:MaxMetaspaceSize=192m -jar "$JAR" \
  "--server.port=$SVC_PORT" \
  "--fl.events.relay.workers=$WORKERS" \
  "--fl.events.relay.batch-size=$BATCH" \
  "--fl.events.relay.poll-interval=$POLL_MS" \
  "--fl.events.relay.initial-delay=0" \
  --logging.level.root=INFO --logging.level.org.springframework.web.client=INFO \
  >"$SVC_LOG" 2>&1 &
SVC_PID=$!

for _ in $(seq 1 120); do
  if curl -sf "http://localhost:$SVC_PORT/actuator/health" >/dev/null 2>&1; then break; fi
  if ! kill -0 "$SVC_PID" 2>/dev/null; then echo "实例启动失败："; tail -30 "$SVC_LOG"; exit 1; fi
  sleep 1
done
curl -sf "http://localhost:$SVC_PORT/actuator/health" >/dev/null || { echo "实例健康检查超时"; tail -30 "$SVC_LOG"; exit 1; }

echo "==> 清空 Outbox 并灌入 $EVENTS 条 PENDING（$TENANTS 个租户）"
psql_db "DELETE FROM outbox_event" >/dev/null
psql_db "
INSERT INTO outbox_event (id, topic, event_type, tenant_id, payload, status, attempts,
                          next_attempt_at, created_at, updated_at)
SELECT 'drain_' || g,
       CASE WHEN g % 3 = 0 THEN 'fl.audit.event' ELSE 'fl.expense.report.submitted' END,
       'fl.expense.report.submitted',
       'tnt_drain_' || (g % $TENANTS),
       '{"eventId":"drain_' || g || '","eventType":"fl.expense.report.submitted",'
         || '"schemaVersion":1,"source":"drain-bench","tenantId":"tnt_drain_'
         || (g % $TENANTS) || '","actorId":"u_perf","actorName":"perf","clientId":"fl-work",'
         || '"requestId":"req_drain_' || g || '","occurredAt":"2026-12-20T00:00:00Z",'
         || '"payload":{"reportId":"drain_' || g || '"}}',
       'PENDING', 0, now(), now(), now()
FROM generate_series(1, $EVENTS) g" >/dev/null

TOTAL=$(psql_db "SELECT COUNT(*) FROM outbox_event")
START=$(date +%s)
echo "==> 开始排空（初始 PENDING=$TOTAL），超时 ${TIMEOUT_S}s"
printf 'elapsed_s,pending,sending,sent,rate_per_s\n' | tee "$OUT"

LAST_SENT=0
while :; do
  IFS='|' read -r PENDING SENDING SENT <<<"$(psql_db "SELECT
      COUNT(*) FILTER (WHERE status='PENDING'),
      COUNT(*) FILTER (WHERE status='SENDING'),
      COUNT(*) FILTER (WHERE status='SENT')
      FROM outbox_event")"
  NOW=$(date +%s)
  ELAPSED=$((NOW - START))
  RATE=0
  if [ "$ELAPSED" -gt 0 ]; then RATE=$(( (SENT - LAST_SENT) / 1 )); fi
  printf '%s,%s,%s,%s,%s\n' "$ELAPSED" "$PENDING" "$SENDING" "$SENT" "$RATE" | tee -a "$OUT"
  LAST_SENT=$SENT
  if [ "$PENDING" -eq 0 ] && [ "$SENDING" -eq 0 ]; then
    echo "==> 排空完成：${ELAPSED}s，平均 $(( SENT / (ELAPSED == 0 ? 1 : ELAPSED) )) 条/s"
    break
  fi
  if [ "$ELAPSED" -ge "$TIMEOUT_S" ]; then
    echo "==> 超时：剩余 PENDING=$PENDING SENDING=$SENDING，已排 $SENT"
    break
  fi
  sleep 1
done

DEAD=$(psql_db "SELECT COUNT(*) FROM outbox_event WHERE status='DEAD'")
echo "DEAD=$DEAD"
echo "==> 结果写入 $OUT"
