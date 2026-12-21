#!/usr/bin/env bash
# feat/qa-merge H2 冒烟栈：只启动冒烟所需服务（H2 内存库 + 真实网关签名）
set -uo pipefail
ROOT=/workspace/fenglin-cloud-tech-4pzdxu8p
RUN=/tmp/qa-merge/run
LOGS=$RUN/logs
mkdir -p "$LOGS"
cd "$ROOT"
export JAVA_HOME=/home/trae/.toolchain/jdk-21.0.13.1+2
JAVA=$JAVA_HOME/bin/java

[ -f "$RUN/env.sh" ] || {
  {
    echo "export FL_JWT_SECRET=$(python3 -c 'import secrets;print(secrets.token_hex(32))')"
    echo "export FL_CRYPTO_SALT=$(python3 -c 'import secrets;print(secrets.token_hex(16))')"
    echo "export FL_SERVICE_AUTH_SECRET=$(python3 -c 'import secrets;print(secrets.token_hex(32))')"
  } > "$RUN/env.sh"
}
. "$RUN/env.sh"
export FL_SEED_CREDENTIALS='platformadmin=Fl9@Platform#2026,tenantadmin=Fl9@Tenant#2026,zhangsan=Fl9@Emp#2026,caiwu=Fl9@Fin#2026'
printf '%s\n' 'platformadmin=Fl9@Platform#2026' 'tenantadmin=Fl9@Tenant#2026' 'zhangsan=Fl9@Emp#2026' 'caiwu=Fl9@Fin#2026' > "$RUN/credentials.env"
export FL_SEED_REQUIRE_CHANGE=false
export FL_SERVICE_AUTH_ENABLED=false
export FL_EVENTS_TRANSPORT=http
export FL_KMS_KEY=""
export FL_KMS_KEY_FILE=""

export FL_IAM_URI=http://localhost:8081
export FL_TENANT_URI=http://localhost:8082
export FL_AUDIT_URI=http://localhost:8084
export FL_AUTHZ_URI=http://localhost:8083
export FL_SUITE_URI=http://localhost:8103
export FL_SEARCH_URI=http://localhost:8102
export FL_WORKBENCH_URI=http://localhost:8086
export FL_EXPENSE_URI=http://localhost:8085
export FL_HCM_URI=http://localhost:9087
export FL_CLN_URI=http://localhost:8104
export FL_CRM_URI=http://localhost:8095
export FL_SCM_URI=http://localhost:8094
export FL_BILLING_URI=http://localhost:8100
export FL_CLN_EVENT_SUBSCRIBERS=http://localhost:8102/internal/events
export FL_SCM_EVENT_SUBSCRIBERS=http://localhost:8102/internal/events
export FL_CRM_EVENT_SUBSCRIBERS=http://localhost:8102/internal/events
export FL_EXPENSE_EVENT_SUBSCRIBERS=http://localhost:8086/internal/events
export FL_WORKBENCH_EVENT_SUBSCRIBERS=http://localhost:8085/internal/events
export FL_HCM_EVENT_SUBSCRIBERS=http://localhost:8086/internal/events

start() {
  local name=$1 port=$2 jar=$3 profile=${4:-}
  if curl -sf "http://localhost:$port/actuator/health" >/dev/null 2>&1; then
    echo "  - $name 已运行"
    return 0
  fi
  local args=(-Xmx384m -jar "$jar" "--server.port=$port")
  [ -n "$profile" ] && args+=("--spring.profiles.active=$profile")
  nohup "$JAVA" "${args[@]}" >"$LOGS/$name.log" 2>&1 &
  echo $! > "$RUN/$name.pid"
  echo "  - $name 启动 pid $(cat "$RUN/$name.pid")"
}

wait_health() {
  local name=$1 port=$2
  for _ in $(seq 1 120); do
    if curl -sf "http://localhost:$port/actuator/health" >/dev/null 2>&1; then
      echo "  ✓ $name $port"; return 0
    fi
    sleep 1
  done
  echo "  ✗ $name 启动超时"; tail -20 "$LOGS/$name.log"; return 1
}

start fl-mid-audit 8084 "$ROOT/platform/audit/target/fl-mid-audit-0.1.0-SNAPSHOT.jar"
start fl-mid-iam 8081 "$ROOT/platform/iam/target/fl-mid-iam-0.1.0-SNAPSHOT.jar"
start fl-mid-tenant 8082 "$ROOT/platform/tenant/target/fl-mid-tenant-0.1.0-SNAPSHOT.jar"
start fl-mid-authz 8083 "$ROOT/platform/authz/target/fl-mid-authz-0.1.0-SNAPSHOT.jar"
start fl-mid-suite 8103 "$ROOT/platform/suite/target/fl-mid-suite-0.1.0-SNAPSHOT.jar"
start fl-mid-search 8102 "$ROOT/platform/search/target/fl-mid-search-0.1.0-SNAPSHOT.jar"
start fl-biz-cln 8104 "$ROOT/domains/cln/target/fl-biz-cln-0.1.0-SNAPSHOT.jar"
start fl-biz-workbench 8086 "$ROOT/domains/workbench/target/fl-biz-workbench-0.1.0-SNAPSHOT.jar"
start fl-biz-expense 8085 "$ROOT/domains/expense/target/fl-biz-expense-0.1.0-SNAPSHOT.jar"
start fl-biz-hcm 9087 "$ROOT/domains/hcm/target/fl-biz-hcm-0.1.0-SNAPSHOT.jar"
start fl-biz-scm 8094 "$ROOT/domains/scm/target/fl-biz-scm-0.1.0-SNAPSHOT.jar"
start fl-biz-crm 8095 "$ROOT/domains/crm/target/fl-biz-crm-0.1.0-SNAPSHOT.jar"

for p in "fl-mid-audit 8084" "fl-mid-iam 8081" "fl-mid-tenant 8082" "fl-mid-authz 8083" \
         "fl-mid-suite 8103" "fl-mid-search 8102" "fl-biz-cln 8104" "fl-biz-workbench 8086" \
         "fl-biz-expense 8085" "fl-biz-hcm 9087" "fl-biz-scm 8094" "fl-biz-crm 8095"; do
  set -- $p
  wait_health "$1" "$2" || exit 1
done

export FL_ENTITLEMENT_ENABLED=true
export FL_TOKEN_STATUS_ENABLED=false
start fl-gateway 8080 "$ROOT/platform/gateway/target/fl-gateway-0.1.0-SNAPSHOT.jar"
start fl-gateway-admin 8090 "$ROOT/platform/gateway/target/fl-gateway-0.1.0-SNAPSHOT.jar" admin
wait_health fl-gateway 8080 || exit 1
wait_health fl-gateway-admin 8090 || exit 1
echo "STACK READY"
