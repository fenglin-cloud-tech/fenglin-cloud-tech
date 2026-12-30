#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
RUN="$ROOT/.run"
LOGS="$RUN/logs"
mkdir -p "$LOGS"

# 本地开发密钥引导：未显式注入时生成一次性随机值（不落盘、不用于生产）。
# 生产/私有化必须通过环境变量或密钥文件注入，缺失时服务会 fail-fast。
if [ -z "${FL_JWT_SECRET:-}" ]; then
  FL_JWT_SECRET="$(python3 -c 'import secrets;print(secrets.token_hex(32))')"
  export FL_JWT_SECRET
  echo "==> 已生成本地开发 JWT 密钥（仅本次运行有效）"
fi
if [ -z "${FL_CRYPTO_SALT:-}" ]; then
  FL_CRYPTO_SALT="$(python3 -c 'import secrets;print(secrets.token_hex(16))')"
  export FL_CRYPTO_SALT
  echo "==> 已生成本地开发字段加密盐（仅本次运行有效）"
fi

# 服务间凭据：本地默认关闭（H2 联调），PG/生产由编排注入并开启。
# 开启后 /internal/** 缺少有效服务令牌一律 401，直接访问服务端口无法伪造受信头。
if [ -z "${FL_SERVICE_AUTH_SECRET:-}" ]; then
  FL_SERVICE_AUTH_SECRET="$(python3 -c 'import secrets;print(secrets.token_hex(32))')"
  export FL_SERVICE_AUTH_SECRET
fi
export FL_SERVICE_AUTH_ENABLED="${FL_SERVICE_AUTH_ENABLED:-false}"

# 演示/种子账号口令（CE-10）：仓库不保存任何可登录口令。
# 本地首次启动按账号逐个生成一次性随机口令，写入 .run/local-credentials.env（权限 600），
# 并通过 FL_SEED_CREDENTIALS 注入 IAM；生产/私有化由交付侧显式注入，且默认强制首次改密。
SEED_USERS="platformadmin tenantadmin tenantadmin2 zhangsan lisi zhengshuang hradmin hrmanager caiwu caiwuzhuguan"
CRED_FILE="$RUN/local-credentials.env"
if [ -z "${FL_SEED_CREDENTIALS:-}" ]; then
  if [ ! -f "$CRED_FILE" ]; then
    python3 - "$CRED_FILE" $SEED_USERS <<'PY'
import os, secrets, string, sys
path, users = sys.argv[1], sys.argv[2:]
alphabet = string.ascii_letters + string.digits
lines = ["# 本地联调账号口令（自动生成，勿提交、勿外发；删除本文件后需重新初始化账号）"]
for user in users:
    while True:
        pwd = "Fl9@" + "".join(secrets.choice(alphabet) for _ in range(12))
        if (any(c.islower() for c in pwd) and any(c.isupper() for c in pwd)
                and any(c.isdigit() for c in pwd) and user not in pwd.lower()):
            break
    lines.append(f"{user}={pwd}")
open(path, "w", encoding="utf-8").write("\n".join(lines) + "\n")
os.chmod(path, 0o600)
PY
    echo "==> 已生成 $SEED_USERS 的一次性本地口令：$CRED_FILE（权限 600）"
  fi
  FL_SEED_CREDENTIALS="$(grep -E '^[a-z0-9._]+=' "$CRED_FILE" | paste -sd, -)"
  export FL_SEED_CREDENTIALS
  echo "==> 已加载本地演示账号口令（$CRED_FILE）"
fi
# 本地联调默认不强制首次改密（否则每次冒烟都要改密）；生产默认 true。
export FL_SEED_REQUIRE_CHANGE="${FL_SEED_REQUIRE_CHANGE:-false}"

# 把本次运行的本地凭据落到 .run/runtime.env（权限 600，已 gitignore）：
# 冒烟、取证、身份类实测脚本直接 `source` 即可，不必手工复制密钥。
{
  echo "export FL_JWT_SECRET='${FL_JWT_SECRET}'"
  echo "export FL_CRYPTO_SALT='${FL_CRYPTO_SALT}'"
  echo "export FL_SERVICE_AUTH_SECRET='${FL_SERVICE_AUTH_SECRET}'"
  echo "export FL_SEED_CREDENTIALS='${FL_SEED_CREDENTIALS:-}'"
  echo "export FL_SEED_REQUIRE_CHANGE='${FL_SEED_REQUIRE_CHANGE}'"
  echo "export FL_SERVICE_AUTH_ENABLED='${FL_SERVICE_AUTH_ENABLED}'"
  echo "export FL_MFA_ENABLED='${FL_MFA_ENABLED:-}'"
  echo "export FL_MFA_REQUIRED_FOR_ADMIN='${FL_MFA_REQUIRED_FOR_ADMIN:-}'"
  echo "export FL_KMS_KEY_FILE='${FL_KMS_KEY_FILE}'"
  echo "export FL_AUDIT_ANCHOR_DIR='${FL_AUDIT_ANCHOR_DIR:-}'"
} > "$RUN/runtime.env"
chmod 600 "$RUN/runtime.env"

# KMS：本地开发可用 FL_CRYPTO_SALT 派生兜底；生产挂载 FL_KMS_KEY_FILE 或注入 FL_KMS_KEY。
export FL_KMS_KEY_FILE="${FL_KMS_KEY_FILE:-}"
export FL_KMS_KEY="${FL_KMS_KEY:-}"

SKIP_BUILD=0
VERIFY=0
KEEP_ALIVE=0
for arg in "$@"; do
  case "$arg" in
    --no-build) SKIP_BUILD=1 ;;
    --verify) VERIFY=1 ;;
    --keep-alive) KEEP_ALIVE=1 ;;
    *) echo "未知参数：$arg"; exit 1 ;;
  esac
done

JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"
MVN_BIN="${MVN:-mvn}"

if ! command -v "$JAVA_BIN" >/dev/null 2>&1; then
  echo "未找到 java，请先安装 JDK 21 并设置 JAVA_HOME"
  exit 1
fi

if [ "$SKIP_BUILD" -eq 0 ]; then
  echo "==> 构建后端（Maven）"
  (cd "$ROOT" && "$MVN_BIN" -B -q -DskipTests package)
  echo "==> 构建前端（npm）"
  (cd "$ROOT" && npm install --no-audit --no-fund && npm run build)
fi

start_service() {
  local name="$1" port="$2" jar="$3" profile="${4:-}"
  if [ ! -f "$jar" ]; then
    echo "缺少构建产物：$jar，请去掉 --no-build 重新构建"
    exit 1
  fi
  if curl -sf "http://localhost:$port/actuator/health" >/dev/null 2>&1; then
    echo "  - $name 已在 $port 运行，跳过"
    return
  fi
  local args=(-jar "$jar" "--server.port=$port")
  if [ -n "$profile" ]; then
    args+=("--spring.profiles.active=$profile")
  fi
  nohup "$JAVA_BIN" "${args[@]}" >"$LOGS/$name.log" 2>&1 &
  echo $! >"$RUN/$name.pid"
  echo "  - $name 启动中（pid $(cat "$RUN/$name.pid")，端口 $port）"
}

wait_health() {
  local name="$1" port="$2" timeout="${3:-90}"
  for _ in $(seq 1 "$timeout"); do
    if curl -sf "http://localhost:$port/actuator/health" >/dev/null 2>&1; then
      echo "  ✓ $name 就绪（$port）"
      return 0
    fi
    sleep 1
  done
  echo "  ✗ $name 启动超时，日志：$LOGS/$name.log"
  tail -30 "$LOGS/$name.log" || true
  return 1
}

start_web() {
  local name="$1" dir="$2" port="$3" target="$4"
  if curl -sf "http://localhost:$port/" >/dev/null 2>&1; then
    echo "  - $name 已在 $port 运行，跳过"
    return
  fi
  nohup node "$ROOT/scripts/dev/serve-spa.mjs" "$dir" "$port" "$target" \
    >"$LOGS/$name.log" 2>&1 &
  echo $! >"$RUN/$name.pid"
  echo "  - $name 启动中（pid $(cat "$RUN/$name.pid")，端口 $port）"
}

echo "==> 启动平台服务"
# P1 本地默认使用 HTTP 事件投递打通工作台与费用域，已接入 Kafka 时设置 FL_EVENTS_TRANSPORT=kafka。
EVENT_TRANSPORT="${FL_EVENTS_TRANSPORT:-http}"
start_service fl-mid-audit 8084 "$ROOT/backend/platform/audit/target/fl-mid-audit-0.1.0-SNAPSHOT.jar"
start_service fl-mid-iam 8081 "$ROOT/backend/platform/iam/target/fl-mid-iam-0.1.0-SNAPSHOT.jar"
start_service fl-mid-tenant 8082 "$ROOT/backend/platform/tenant/target/fl-mid-tenant-0.1.0-SNAPSHOT.jar"
export FL_BILLING_URI="${FL_BILLING_URI:-http://localhost:8100}"
# 订阅/席位/套餐变更事件投递租户中台，触发租户状态与权益快照重算（跨端一致性）
export FL_BILLING_EVENT_SUBSCRIBERS="${FL_BILLING_EVENT_SUBSCRIBERS:-http://localhost:8082/internal/events}"
start_service fl-mid-billing 8100 "$ROOT/backend/platform/billing/target/fl-mid-billing-0.1.0-SNAPSHOT.jar"
unset FL_BILLING_EVENT_SUBSCRIBERS
# 套件工厂：bundle 导入/导出与市场审核，租户侧投影经 FL_TENANT_URI 回写
export FL_TENANT_URI="${FL_TENANT_URI:-http://localhost:8082}"
export FL_SUITE_URI="${FL_SUITE_URI:-http://localhost:8103}"
start_service fl-mid-suite 8103 "$ROOT/backend/platform/suite/target/fl-mid-suite-0.1.0-SNAPSHOT.jar"
# 连接器平台：开放入站 /api/open/** 由实例 HMAC + nonce 保护
export FL_INTEGRATION_URI="${FL_INTEGRATION_URI:-http://localhost:8101}"
start_service fl-mid-integration 8101 "$ROOT/backend/platform/integration/target/fl-mid-integration-0.1.0-SNAPSHOT.jar"
# 搜索中台：/api/search/** 跨域检索与索引任务
export FL_SEARCH_URI="${FL_SEARCH_URI:-http://localhost:8102}"
start_service fl-mid-search 8102 "$ROOT/backend/platform/search/target/fl-mid-search-0.1.0-SNAPSHOT.jar"
# 医疗 MVP：挂号/就诊/病历/收费与医保
export FL_CLN_URI="${FL_CLN_URI:-http://localhost:8104}"
# 事件投递必须先于服务启动注入，否则该服务按 logging 适配器运行、索引事件不会到搜索中台
export FL_EVENTS_TRANSPORT="$EVENT_TRANSPORT"
# 患者索引投影投递搜索中台（fl.search.document.changed.v1），统一搜索才能命中 cln.patient
export FL_CLN_EVENT_SUBSCRIBERS="${FL_CLN_EVENT_SUBSCRIBERS:-http://localhost:8102/internal/events}"
start_service fl-biz-cln 8104 "$ROOT/backend/domains/cln/target/fl-biz-cln-0.1.0-SNAPSHOT.jar"
unset FL_CLN_EVENT_SUBSCRIBERS
start_service fl-mid-authz 8083 "$ROOT/backend/platform/authz/target/fl-mid-authz-0.1.0-SNAPSHOT.jar"
export FL_EVENTS_TRANSPORT="$EVENT_TRANSPORT"
export FL_WORKBENCH_EVENT_SUBSCRIBERS="http://localhost:8085/internal/events"
start_service fl-biz-workbench 8086 "$ROOT/backend/domains/workbench/target/fl-biz-workbench-0.1.0-SNAPSHOT.jar"
unset FL_WORKBENCH_EVENT_SUBSCRIBERS
HCM_PORT="${FL_HCM_PORT:-8087}"
export FL_HCM_URI="${FL_HCM_URI:-http://localhost:$HCM_PORT}"
# HCM 员工事件同时投递费用域（员工投影）与工作台（离职提醒）
export FL_HCM_EVENT_SUBSCRIBERS="http://localhost:8085/internal/events,http://localhost:8086/internal/events"
start_service fl-biz-hcm "$HCM_PORT" "$ROOT/backend/domains/hcm/target/fl-biz-hcm-0.1.0-SNAPSHOT.jar"
unset FL_HCM_EVENT_SUBSCRIBERS
FIN_PORT="${FL_FIN_PORT:-8088}"
export FL_FIN_URI="${FL_FIN_URI:-http://localhost:$FIN_PORT}"
start_service fl-biz-fin "$FIN_PORT" "$ROOT/backend/domains/fin/target/fl-biz-fin-0.1.0-SNAPSHOT.jar"
EAM_PORT="${FL_EAM_PORT:-8089}"
export FL_EAM_URI="${FL_EAM_URI:-http://localhost:$EAM_PORT}"
# 折旧计提事件投递财务会计，自动生成折旧凭证
export FL_EAM_EVENT_SUBSCRIBERS="http://localhost:$FIN_PORT/internal/events"
start_service fl-biz-eam "$EAM_PORT" "$ROOT/backend/domains/eam/target/fl-biz-eam-0.1.0-SNAPSHOT.jar"
unset FL_EAM_EVENT_SUBSCRIBERS
GRC_PORT="${FL_GRC_PORT:-8091}"
export FL_GRC_URI="${FL_GRC_URI:-http://localhost:$GRC_PORT}"
start_service fl-biz-grc "$GRC_PORT" "$ROOT/backend/domains/grc/target/fl-biz-grc-0.1.0-SNAPSHOT.jar"
PAY_PORT="${FL_PAY_PORT:-8092}"
export FL_PAY_URI="${FL_PAY_URI:-http://localhost:$PAY_PORT}"
export FL_PAY_HCM_URI="${FL_PAY_HCM_URI:-http://localhost:$HCM_PORT}"
# 工资表审批通过事件投递财务会计，自动生成工资凭证
export FL_PAY_EVENT_SUBSCRIBERS="http://localhost:$FIN_PORT/internal/events"
start_service fl-biz-pay "$PAY_PORT" "$ROOT/backend/domains/pay/target/fl-biz-pay-0.1.0-SNAPSHOT.jar"
unset FL_PAY_EVENT_SUBSCRIBERS
unset FL_PAY_HCM_URI
OAC_PORT="${FL_OAC_PORT:-8093}"
export FL_OAC_URI="${FL_OAC_URI:-http://localhost:$OAC_PORT}"
start_service fl-biz-oac "$OAC_PORT" "$ROOT/backend/domains/oac/target/fl-biz-oac-0.1.0-SNAPSHOT.jar"
SCM_PORT="${FL_SCM_PORT:-8094}"
export FL_SCM_URI="${FL_SCM_URI:-http://localhost:$SCM_PORT}"
# 供应链事件：运单索引投影投递搜索中台；接入应付/工作台时再追加订阅方
export FL_SCM_EVENT_SUBSCRIBERS="${FL_SCM_EVENT_SUBSCRIBERS:-http://localhost:8102/internal/events}"
start_service fl-biz-scm "$SCM_PORT" "$ROOT/backend/domains/scm/target/fl-biz-scm-0.1.0-SNAPSHOT.jar"
unset FL_SCM_EVENT_SUBSCRIBERS
CRM_PORT="${FL_CRM_PORT:-8095}"
export FL_CRM_URI="${FL_CRM_URI:-http://localhost:$CRM_PORT}"
# 客户域事件默认仅落库与日志；接入下游（工作台/数据平台）时通过 FL_CRM_EVENT_SUBSCRIBERS 指定
export FL_CRM_EVENT_SUBSCRIBERS="${FL_CRM_EVENT_SUBSCRIBERS:-}"
start_service fl-biz-crm "$CRM_PORT" "$ROOT/backend/domains/crm/target/fl-biz-crm-0.1.0-SNAPSHOT.jar"
unset FL_CRM_EVENT_SUBSCRIBERS
PM_PORT="${FL_PM_PORT:-8096}"
export FL_PM_URI="${FL_PM_URI:-http://localhost:$PM_PORT}"
# 项目域事件默认仅落库与日志；接入下游（工作台/数据平台/财务）时通过 FL_PM_EVENT_SUBSCRIBERS 指定
export FL_PM_EVENT_SUBSCRIBERS="${FL_PM_EVENT_SUBSCRIBERS:-}"
start_service fl-biz-pm "$PM_PORT" "$ROOT/backend/domains/pm/target/fl-biz-pm-0.1.0-SNAPSHOT.jar"
unset FL_PM_EVENT_SUBSCRIBERS
BI_PORT="${FL_BI_PORT:-8097}"
export FL_BI_URI="${FL_BI_URI:-http://localhost:$BI_PORT}"
# 数据域事件默认仅落库与日志；接入下游（指标订阅/数据资产同步）时通过 FL_BI_EVENT_SUBSCRIBERS 指定
export FL_BI_EVENT_SUBSCRIBERS="${FL_BI_EVENT_SUBSCRIBERS:-}"
start_service fl-biz-bi "$BI_PORT" "$ROOT/backend/domains/bi/target/fl-biz-bi-0.1.0-SNAPSHOT.jar"
unset FL_BI_EVENT_SUBSCRIBERS
MOM_PORT="${FL_MOM_PORT:-8098}"
export FL_MOM_URI="${FL_MOM_URI:-http://localhost:$MOM_PORT}"
# 制造域事件默认仅落库与日志；接入下游（工作台/MES 执行/成本）时通过 FL_MOM_EVENT_SUBSCRIBERS 指定
export FL_MOM_EVENT_SUBSCRIBERS="${FL_MOM_EVENT_SUBSCRIBERS:-}"
# 库存/物料快照可引用供应链只读内部接口
export FL_SCM_URI="${FL_SCM_URI:-http://localhost:${FL_SCM_PORT:-8094}}"
start_service fl-biz-mom "$MOM_PORT" "$ROOT/backend/domains/mom/target/fl-biz-mom-0.1.0-SNAPSHOT.jar"
unset FL_MOM_EVENT_SUBSCRIBERS
AI_PORT="${FL_AI_PORT:-8099}"
export FL_AI_URI="${FL_AI_URI:-http://localhost:$AI_PORT}"
# 智能域消费 BI 指标变更事件维护口径版本；下游订阅方通过 FL_AI_EVENT_SUBSCRIBERS 指定
export FL_AI_EVENT_SUBSCRIBERS="${FL_AI_EVENT_SUBSCRIBERS:-}"
export FL_BI_URI="${FL_BI_URI:-http://localhost:${FL_BI_PORT:-8097}}"
start_service fl-biz-ai "$AI_PORT" "$ROOT/backend/domains/ai/target/fl-biz-ai-0.1.0-SNAPSHOT.jar"
unset FL_AI_EVENT_SUBSCRIBERS
EDU_PORT="${FL_EDU_PORT:-8105}"
export FL_EDU_URI="${FL_EDU_URI:-http://localhost:$EDU_PORT}"
start_service fl-biz-edu "$EDU_PORT" "$ROOT/backend/domains/edu/target/fl-biz-edu-0.1.0-SNAPSHOT.jar"
export FL_EXPENSE_EVENT_SUBSCRIBERS="http://localhost:8086/internal/events,http://localhost:$FIN_PORT/internal/events"
export FL_EXPENSE_HCM_SYNC_ENABLED="${FL_EXPENSE_HCM_SYNC_ENABLED:-true}"
start_service fl-biz-expense 8085 "$ROOT/backend/domains/expense/target/fl-biz-expense-0.1.0-SNAPSHOT.jar"
unset FL_EXPENSE_EVENT_SUBSCRIBERS
unset FL_EXPENSE_HCM_SYNC_ENABLED
unset FL_EVENTS_TRANSPORT

wait_health fl-mid-audit 8084
wait_health fl-mid-iam 8081
wait_health fl-mid-tenant 8082
wait_health fl-mid-authz 8083
wait_health fl-mid-suite 8103
wait_health fl-mid-integration 8101
wait_health fl-mid-search 8102
wait_health fl-biz-cln 8104
wait_health fl-biz-workbench 8086
wait_health fl-biz-expense 8085
wait_health fl-biz-hcm "$HCM_PORT"
wait_health fl-biz-fin "$FIN_PORT"
wait_health fl-biz-eam "$EAM_PORT"
wait_health fl-biz-grc "$GRC_PORT"
wait_health fl-biz-pay "$PAY_PORT"
wait_health fl-biz-oac "$OAC_PORT"
wait_health fl-biz-scm "$SCM_PORT"
wait_health fl-biz-crm "$CRM_PORT"
wait_health fl-biz-pm "$PM_PORT"
wait_health fl-biz-bi "$BI_PORT"
wait_health fl-biz-mom "$MOM_PORT"
wait_health fl-biz-ai "$AI_PORT"
wait_health fl-biz-edu "$EDU_PORT"

echo "==> 启动网关（用户端 8080 / 管理端 8090）"
export FL_HCM_URI="${FL_HCM_URI:-http://localhost:$HCM_PORT}"
export FL_FIN_URI="${FL_FIN_URI:-http://localhost:$FIN_PORT}"
export FL_EAM_URI="${FL_EAM_URI:-http://localhost:$EAM_PORT}"
export FL_GRC_URI="${FL_GRC_URI:-http://localhost:$GRC_PORT}"
export FL_OAC_URI="${FL_OAC_URI:-http://localhost:$OAC_PORT}"
export FL_SCM_URI="${FL_SCM_URI:-http://localhost:$SCM_PORT}"
export FL_CRM_URI="${FL_CRM_URI:-http://localhost:$CRM_PORT}"
export FL_PM_URI="${FL_PM_URI:-http://localhost:$PM_PORT}"
export FL_BI_URI="${FL_BI_URI:-http://localhost:$BI_PORT}"
export FL_MOM_URI="${FL_MOM_URI:-http://localhost:$MOM_PORT}"
export FL_AI_URI="${FL_AI_URI:-http://localhost:$AI_PORT}"
start_service fl-gateway 8080 "$ROOT/backend/platform/gateway/target/fl-gateway-0.1.0-SNAPSHOT.jar"
start_service fl-gateway-admin 8090 "$ROOT/backend/platform/gateway/target/fl-gateway-0.1.0-SNAPSHOT.jar" admin
wait_health fl-gateway 8080
wait_health fl-gateway-admin 8090

echo "==> 启动前端（工作台 / 管理端 / 费用微应用 / 组织人事微应用 / 财务会计微应用 / 固定资产微应用 / 合同微应用）"
start_web fl-workbench "$ROOT/frontend/workbench/dist" 5173 "http://localhost:8080"
start_web fl-admin "$ROOT/frontend/admin/dist" 5174 "http://localhost:8090"
start_web fl-expense-app "$ROOT/frontend/apps/expense-app/dist" 5175 ""
start_web fl-hcm-app "$ROOT/frontend/apps/hcm-app/dist" 5176 ""
start_web fl-fin-app "$ROOT/frontend/apps/fin-app/dist" 5177 ""
start_web fl-eam-app "$ROOT/frontend/apps/eam-app/dist" 5178 ""
start_web fl-grc-app "$ROOT/frontend/apps/grc-app/dist" 5179 ""
start_web fl-pay-app "$ROOT/frontend/apps/pay-app/dist" 5180 ""
start_web fl-oac-app "$ROOT/frontend/apps/oac-app/dist" 5181 ""
start_web fl-scm-app "$ROOT/frontend/apps/scm-app/dist" 5182 ""
CRM_APP_PORT="${FL_CRM_APP_PORT:-5183}"
start_web fl-crm-app "$ROOT/frontend/apps/crm-app/dist" "$CRM_APP_PORT" ""
PM_APP_PORT="${FL_PM_APP_PORT:-5184}"
start_web fl-pm-app "$ROOT/frontend/apps/pm-app/dist" "$PM_APP_PORT" ""
BI_APP_PORT="${FL_BI_APP_PORT:-5185}"
start_web fl-bi-app "$ROOT/frontend/apps/bi-app/dist" "$BI_APP_PORT" ""
start_web fl-mom-app "$ROOT/frontend/apps/mom-app/dist" 5186 ""
start_web fl-ai-app "$ROOT/frontend/apps/ai-app/dist" 5187 ""
sleep 1

cat <<EOF

丰麟云枢 P0 已启动：
  用户端统一工作台   http://localhost:5173
  管理端（独立）     http://localhost:5174
  费用微应用（独立） http://localhost:5175
  组织人事微应用     http://localhost:5176
  财务会计微应用     http://localhost:5177
  固定资产微应用     http://localhost:5178
  合同全生命周期微应用 http://localhost:5179
  薪酬与个税微应用   http://localhost:5180
  协同办公微应用     http://localhost:5181
  供应链微应用       http://localhost:5182
  客户域微应用       http://localhost:${CRM_APP_PORT}
  项目域微应用       http://localhost:${PM_APP_PORT}
  项目域服务         http://localhost:${PM_PORT}
  数据域微应用       http://localhost:${BI_APP_PORT}（/apps/bi?tab=dashboard|analysis|metric）
  数据域服务         http://localhost:${BI_PORT}（经营分析驾驶舱 /apps/bi?tab=dashboard）
  制造域微应用       http://localhost:5186（/apps/mom?tab=bom|planning）
  智能域微应用       http://localhost:5187（/apps/ai?tab=forecast|risk|audit|assistant）
  智能域服务         http://localhost:${AI_PORT}（经营预测 / 风险预警 / 智能审单 / 智能问答）
  制造域服务         http://localhost:${MOM_PORT}（/apps/mom?tab=bom|planning）
  用户端网关         http://localhost:8080
  管理端网关         http://localhost:8090
  工作台聚合服务     http://localhost:8086
  套件工厂服务       http://localhost:8103（bundle 导入/导出、市场审核）
  连接器平台服务     http://localhost:8101（/api/open/** 开放入站）
  搜索中台服务       http://localhost:8102（/api/search/**）
  医疗域服务         http://localhost:8104（挂号/就诊/病历/收费）
  组织人事服务       http://localhost:${HCM_PORT}
  财务会计服务       http://localhost:${FIN_PORT}
  固定资产服务       http://localhost:${EAM_PORT}
  合同全生命周期服务 http://localhost:${GRC_PORT}
  薪酬与个税服务     http://localhost:${PAY_PORT}
  协同办公服务       http://localhost:${OAC_PORT}
  供应链服务         http://localhost:${SCM_PORT}
  客户域服务         http://localhost:${CRM_PORT}
  日志目录           $LOGS

演示账号（口令不在仓库内，见 $CRED_FILE）：
  张三（员工）      zhangsan
  租户管理员        tenantadmin
  平台管理员        platformadmin（仅管理端）
  其余账号：lisi / zhengshuang / hradmin / hrmanager / caiwu / caiwuzhuguan / tenantadmin2
  ⚠ 这些口令为本地一次性随机值；生产环境须由交付侧注入并强制首次改密。

停止：scripts/dev/stop-local.sh
EOF

if [ "$VERIFY" -eq 1 ]; then
  echo "==> 执行冒烟测试"
  python3 "$ROOT/scripts/ci/smoke-test.py"
fi

if [ "$KEEP_ALIVE" -eq 1 ]; then
  echo "==> --keep-alive 模式：前台守护中（Ctrl+C 退出，或另开终端执行 stop-local.sh）"
  while true; do
    sleep 3600
  done
fi
