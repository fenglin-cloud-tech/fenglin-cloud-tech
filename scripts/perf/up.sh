#!/usr/bin/env bash
# 丰麟云枢 · P3 性能压测环境启动脚本
# 目标：单机可重复拉起「12 个后端服务 + 网关 8080」，全部使用 postgres profile（Flyway 全量迁移 + RLS 生效）。
# 与 scripts/dev/start-local.sh 的差异：
#   1) 只拉起压测涉及的 12 个后端服务（iam/tenant/authz/audit/workbench/expense/hcm/fin/scm/mom/bi/ai）+ 网关；
#   2) 每个 JVM 显式限制堆与元空间，保证 13 个 JVM 在 8~9GB 单机上可共存；
#   3) 日志级别显式钉为 INFO（避免未配置 logback 时 JDBC/Spring 内部 DEBUG 打点污染压测数据）；
#   4) 失败即退出，输出每个服务的健康检查端口。
set -euo pipefail

# 沙箱/CI 常驻 DEBUG=true（第三方工具用），Spring Boot 会把同名环境变量当成 `debug` 开关，
# 导致 root=DEBUG、每条 JDBC 语句都打 SQL 日志（实测 200 VU 时单服务日志 40+ MB/min，污染 I/O 与 CPU）。
# 这里在拉起业务 JVM 前显式清掉，保证「日志级别 = INFO」这一压测前提真实生效。
unset DEBUG

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
RUN="${FL_PERF_RUN_DIR:-$ROOT/.run/perf}"
LOGS="$RUN/logs"
mkdir -p "$LOGS"

export SPRING_PROFILES_ACTIVE="${SPRING_PROFILES_ACTIVE:-postgres}"
export FL_DB_HOST="${FL_DB_HOST:-127.0.0.1}"
export FL_DB_PORT="${FL_DB_PORT:-5432}"
export FL_DB_USER="${FL_DB_USER:-fenglin}"
# 口令必须由环境变量/密钥管理注入（禁止硬编码）；需满足安全基线（≥12 字符且不得命中历史默认值/演示值）。
: "${FL_DB_PASSWORD:?请先注入 FL_DB_PASSWORD（压测库口令），禁止写入脚本或提交仓库}"
export FL_DB_PASSWORD
export FL_RLS_ENABLED="${FL_RLS_ENABLED:-true}"
export FL_EVENTS_TRANSPORT="${FL_EVENTS_TRANSPORT:-http}"

# 安全基线要求密钥显式注入：未提供时生成本次运行专用的一次性开发密钥（不落盘、禁用于生产）。
if [ -z "${FL_JWT_SECRET:-}" ]; then
  FL_JWT_SECRET="$(python3 -c 'import secrets;print(secrets.token_hex(32))')"
  export FL_JWT_SECRET
  echo "==> 已生成压测专用 JWT 密钥（仅本次运行有效）"
fi
if [ -z "${FL_CRYPTO_SALT:-}" ]; then
  FL_CRYPTO_SALT="$(python3 -c 'import secrets;print(secrets.token_hex(16))')"
  export FL_CRYPTO_SALT
fi

HCM_PORT="${FL_HCM_PORT:-8087}"
FIN_PORT="${FL_FIN_PORT:-8088}"
EAM_PORT="${FL_EAM_PORT:-8089}"
GRC_PORT="${FL_GRC_PORT:-8091}"
PAY_PORT="${FL_PAY_PORT:-8092}"
OAC_PORT="${FL_OAC_PORT:-8093}"
SCM_PORT="${FL_SCM_PORT:-8094}"
CRM_PORT="${FL_CRM_PORT:-8095}"
PM_PORT="${FL_PM_PORT:-8096}"
BI_PORT="${FL_BI_PORT:-8097}"
MOM_PORT="${FL_MOM_PORT:-8098}"
AI_PORT="${FL_AI_PORT:-8099}"

export FL_IAM_URI="http://localhost:8081"
export FL_TENANT_URI="http://localhost:8082"
export FL_AUTHZ_URI="http://localhost:8083"
export FL_AUDIT_URI="http://localhost:8084"
export FL_EXPENSE_URI="http://localhost:8085"
export FL_WORKBENCH_URI="http://localhost:8086"
export FL_HCM_URI="http://localhost:$HCM_PORT"
export FL_FIN_URI="http://localhost:$FIN_PORT"
export FL_SCM_URI="http://localhost:$SCM_PORT"
export FL_BI_URI="http://localhost:$BI_PORT"
export FL_MOM_URI="http://localhost:$MOM_PORT"
export FL_AI_URI="http://localhost:$AI_PORT"
export FL_SCM_INTERNAL_URI="$FL_SCM_URI"

JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"
HEAP="${FL_PERF_HEAP:-320m}"
# BI 堆单独放大到 512m（见 heap_for 注释）
FL_PERF_HEAP_FL_BIZ_BI="${FL_PERF_HEAP_FL_BIZ_BI:-512m}"
META="${FL_PERF_METASPACE:-192m}"
JVM_COMMON="-Xms96m -Xmx$HEAP -XX:MaxMetaspaceSize=$META -XX:+UseG1GC -XX:MaxGCPauseMillis=200 -Dfile.encoding=UTF-8"
LOG_ARGS="--logging.level.root=INFO --logging.level.com.fenglin=INFO --logging.level.org.springframework=INFO"

# 按服务覆盖堆：BI 需要容纳「数据集快照 + 聚合工作集」（10,000 行 Map ≈ 15MB/数据集），
# 默认 320m 在多组件并发刷新时余量不足（P4 复现 OOM），单独给 512m；
# 其它服务保持 320m，避免 13 个 JVM 把 9GB 机器吃满。
heap_for() {
  local key
  key="FL_PERF_HEAP_$(echo "$1" | tr 'a-z-' 'A-Z_')"
  echo "${!key:-$HEAP}"
}

start() {
  local name="$1" port="$2" jar="$3"
  shift 3
  if curl -sf "http://localhost:$port/actuator/health" >/dev/null 2>&1; then
    echo "  - $name 已在 $port 运行，跳过"
    return 0
  fi
  [ -f "$jar" ] || { echo "缺少构建产物：$jar，请先 mvn -B -DskipTests package"; exit 1; }
  local jvm="$JVM_COMMON" heap
  heap="$(heap_for "$name")"
  [ "$heap" != "$HEAP" ] && jvm="$jvm -Xmx$heap"
  # shellcheck disable=SC2086
  setsid nohup "$JAVA_BIN" $jvm -jar "$jar" "--server.port=$port" $LOG_ARGS "$@" \
    >"$LOGS/$name.log" 2>&1 &
  echo $! >"$RUN/$name.pid"
  echo "  - $name 启动中（pid $(cat "$RUN/$name.pid")，端口 $port）"
}

wait_health() {
  local name="$1" port="$2" timeout="${3:-120}"
  for _ in $(seq 1 "$timeout"); do
    if curl -sf "http://localhost:$port/actuator/health" >/dev/null 2>&1; then
      echo "  ✓ $name 就绪（$port）"
      return 0
    fi
    if [ -f "$RUN/$name.pid" ] && ! kill -0 "$(cat "$RUN/$name.pid")" 2>/dev/null; then
      echo "  ✗ $name 进程已退出，日志：$LOGS/$name.log"
      tail -40 "$LOGS/$name.log" || true
      exit 1
    fi
    sleep 1
  done
  echo "  ✗ $name 启动超时，日志：$LOGS/$name.log"
  tail -40 "$LOGS/$name.log" || true
  exit 1
}

echo "==> 平台中台（4）"
start fl-mid-audit 8084 "$ROOT/backend/platform/audit/target/fl-mid-audit-0.1.0-SNAPSHOT.jar"
start fl-mid-iam 8081 "$ROOT/backend/platform/iam/target/fl-mid-iam-0.1.0-SNAPSHOT.jar"
start fl-mid-tenant 8082 "$ROOT/backend/platform/tenant/target/fl-mid-tenant-0.1.0-SNAPSHOT.jar"
start fl-mid-authz 8083 "$ROOT/backend/platform/authz/target/fl-mid-authz-0.1.0-SNAPSHOT.jar"
for s in "fl-mid-audit 8084" "fl-mid-iam 8081" "fl-mid-tenant 8082" "fl-mid-authz 8083"; do wait_health $s; done

echo "==> 业务域（8）"
FL_WORKBENCH_EVENT_SUBSCRIBERS="http://localhost:8085/internal/events" \
  start fl-biz-workbench 8086 "$ROOT/backend/domains/workbench/target/fl-biz-workbench-0.1.0-SNAPSHOT.jar"
FL_HCM_EVENT_SUBSCRIBERS="http://localhost:8085/internal/events,http://localhost:8086/internal/events" \
  start fl-biz-hcm "$HCM_PORT" "$ROOT/backend/domains/hcm/target/fl-biz-hcm-0.1.0-SNAPSHOT.jar"
# 费用域启动时会从 HCM 同步员工投影，必须先等 HCM 就绪
wait_health fl-biz-hcm "$HCM_PORT"
start fl-biz-fin "$FIN_PORT" "$ROOT/backend/domains/fin/target/fl-biz-fin-0.1.0-SNAPSHOT.jar"
start fl-biz-scm "$SCM_PORT" "$ROOT/backend/domains/scm/target/fl-biz-scm-0.1.0-SNAPSHOT.jar"
start fl-biz-mom "$MOM_PORT" "$ROOT/backend/domains/mom/target/fl-biz-mom-0.1.0-SNAPSHOT.jar"
start fl-biz-bi "$BI_PORT" "$ROOT/backend/domains/bi/target/fl-biz-bi-0.1.0-SNAPSHOT.jar"
start fl-biz-ai "$AI_PORT" "$ROOT/backend/domains/ai/target/fl-biz-ai-0.1.0-SNAPSHOT.jar"
# 费用域 → 工作台/财务 的领域事件订阅方：财务端口必须跟随 $FIN_PORT（默认 8088 在云桌面被占用时
# 会改成 8188，写死 8088 会让投递打到无关进程，返回 405 并触发 Outbox 重试风暴，污染写链路压测）。
FL_EXPENSE_EVENT_SUBSCRIBERS="http://localhost:8086/internal/events,http://localhost:$FIN_PORT/internal/events" \
  FL_EXPENSE_HCM_SYNC_ENABLED="true" \
  start fl-biz-expense 8085 "$ROOT/backend/domains/expense/target/fl-biz-expense-0.1.0-SNAPSHOT.jar"
wait_health fl-biz-workbench 8086
wait_health fl-biz-expense 8085
wait_health fl-biz-hcm "$HCM_PORT"
wait_health fl-biz-fin "$FIN_PORT"
wait_health fl-biz-scm "$SCM_PORT"
wait_health fl-biz-mom "$MOM_PORT"
wait_health fl-biz-bi "$BI_PORT"
wait_health fl-biz-ai "$AI_PORT"

echo "==> 网关（用户端 8080）"
start fl-gateway 8080 "$ROOT/backend/platform/gateway/target/fl-gateway-0.1.0-SNAPSHOT.jar"
wait_health fl-gateway 8080

cat <<EOF

压测环境已就绪：
  网关              http://localhost:8080
  服务端口          iam 8081 / tenant 8082 / authz 8083 / audit 8084 / expense 8085 / workbench 8086
                    hcm $HCM_PORT / fin $FIN_PORT / scm $SCM_PORT / mom $MOM_PORT / bi $BI_PORT / ai $AI_PORT
  日志              $LOGS
  停止              scripts/perf/down.sh
EOF
