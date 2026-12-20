#!/usr/bin/env bash
# 部署态验收：19 个前端入口、核心 API、套件安装与计费链路。
#
# 用法（默认在集群内 port-forward fl-web）：
#   deploy/private/verify.sh --namespace fenglin \
#        --user zhangsan --password '***' \
#        --admin-user tenantadmin --admin-password '***' [--suite-code construction] [--with-write]
#
# 也可直连已发布域名：
#   deploy/private/verify.sh --base-url https://hub.example.com --admin-url https://admin.example.com ...
set -uo pipefail

NAMESPACE="fenglin"
BASE=""
ADMIN=""
USER_NAME="${FL_VERIFY_USER:-}"
USER_PASS="${FL_VERIFY_PASSWORD:-}"
ADMIN_USER="${FL_VERIFY_ADMIN_USER:-}"
ADMIN_PASS="${FL_VERIFY_ADMIN_PASSWORD:-}"
SUITE_CODE=""
WITH_WRITE=0
FAIL=0
PF_PIDS=()

cleanup() { for pid in "${PF_PIDS[@]:-}"; do kill "$pid" >/dev/null 2>&1 || true; done; }
trap cleanup EXIT

while [ $# -gt 0 ]; do
  case "$1" in
    --namespace) NAMESPACE="$2"; shift 2 ;;
    --base-url) BASE="$2"; shift 2 ;;
    --admin-url) ADMIN="$2"; shift 2 ;;
    --user) USER_NAME="$2"; shift 2 ;;
    --password) USER_PASS="$2"; shift 2 ;;
    --admin-user) ADMIN_USER="$2"; shift 2 ;;
    --admin-password) ADMIN_PASS="$2"; shift 2 ;;
    --suite-code) SUITE_CODE="$2"; shift 2 ;;
    --with-write) WITH_WRITE=1; shift ;;
    -h|--help) sed -n '2,11p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

ok() { echo "  [PASS] $1"; }
bad() { echo "  [FAIL] $1"; FAIL=1; }

json_get() { python3 -c 'import json,sys;d=json.load(sys.stdin);
for k in sys.argv[1].split("."):
    d = d.get(k) if isinstance(d, dict) else None
    if d is None: break
print("" if d is None else d)' "$1"; }

if [ -z "$BASE" ]; then
  command -v kubectl >/dev/null 2>&1 || { echo "未找到 kubectl；请使用 --base-url" >&2; exit 2; }
  kubectl -n "$NAMESPACE" port-forward svc/fl-web 18080:5173 >/tmp/fl-verify-web.log 2>&1 &
  PF_PIDS+=($!)
  kubectl -n "$NAMESPACE" port-forward svc/fl-web 18081:5174 >/tmp/fl-verify-admin.log 2>&1 &
  PF_PIDS+=($!)
  for _ in $(seq 1 20); do curl -fsS http://127.0.0.1:18080/healthz >/dev/null 2>&1 && break; sleep 1; done
  BASE="http://127.0.0.1:18080"
  ADMIN="http://127.0.0.1:18081"
fi
[ -n "$ADMIN" ] || ADMIN="${BASE%:5173}:5174"

echo "== 1. 前端入口（19 个）"
for path in "/" "/micro/expense/expense-app.js" "/micro/hcm/hcm-app.js" "/micro/fin/fin-app.js" \
            "/micro/eam/eam-app.js" "/micro/grc/grc-app.js" "/micro/pay/pay-app.js" \
            "/micro/oac/oac-app.js" "/micro/scm/scm-app.js" "/micro/crm/crm-app.js" \
            "/micro/pm/pm-app.js" "/micro/bi/bi-app.js" "/micro/mom/mom-app.js" "/micro/ai/ai-app.js" \
            "/micro/cln/cln-app.js" "/micro/edu/edu-app.js" "/micro/tms/tms-app.js" \
            "/micro/pos/pos-app.js"; do
  code="$(curl -s -o /dev/null -w '%{http_code}' "$BASE$path")"
  [ "$code" = "200" ] && ok "user$path" || bad "user$path HTTP $code"
done
code="$(curl -s -o /dev/null -w '%{http_code}' "$ADMIN/")"
[ "$code" = "200" ] && ok "admin /" || bad "admin / HTTP $code"

echo "== 2. 核心 API"
code="$(curl -s -o /dev/null -w '%{http_code}' "$BASE/api/auth/me")"
[ "$code" = "401" ] && ok "未认证访问被拒绝（401）" || bad "未认证 /api/auth/me 期望 401，实际 $code"

TOKEN=""; TENANT_ID=""
if [ -n "$USER_NAME" ] && [ -n "$USER_PASS" ]; then
  login="$(curl -s -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
      -d "{\"username\":\"$USER_NAME\",\"password\":\"$USER_PASS\",\"clientId\":\"fl-work\"}")"
  TOKEN="$(printf '%s' "$login" | json_get data.token)"
  if [ -n "$TOKEN" ]; then
    ok "登录 /api/auth/login"
    FIRST_TENANT="$(printf '%s' "$login" | python3 -c 'import json,sys;d=json.load(sys.stdin).get("data") or {};ts=d.get("tenants") or [];print(ts[0].get("tenantId","") if ts else "")')"
    if [ -n "$FIRST_TENANT" ]; then
      switched="$(curl -s -X POST "$BASE/api/auth/switch-tenant" -H 'Content-Type: application/json' \
          -H "Authorization: Bearer $TOKEN" -d "{\"tenantId\":\"$FIRST_TENANT\"}")"
      TENANT_TOKEN="$(printf '%s' "$switched" | json_get data.token)"
      if [ -n "$TENANT_TOKEN" ]; then
        TOKEN="$TENANT_TOKEN"
        ok "选择租户 $FIRST_TENANT"
      else
        bad "选择租户失败：$switched"
      fi
    fi
  else
    bad "登录失败：$login"
  fi
else
  echo "  [SKIP] 未提供 --user/--password，跳过需认证的 API"
fi

request() {
  local method="$1" url="$2" token="${3:-}" body="${4:-}"
  local args=(-s -o /tmp/fl-verify-body -w '%{http_code}' -X "$method" "$url")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-H 'Content-Type: application/json' -d "$body")
  curl "${args[@]}"
}

if [ -n "$TOKEN" ]; then
  for path in "/api/auth/me" "/api/tenants/current" "/api/tenants/current/entitlements" \
              "/api/workbench/summary" "/api/workbench/apps" "/api/billing/subscription"; do
    code="$(request GET "$BASE$path" "$TOKEN")"
    if [ "$code" = "200" ]; then ok "GET $path"; else bad "GET $path HTTP $code $(head -c 200 /tmp/fl-verify-body)"; fi
  done
  TENANT_ID="$(curl -s "$BASE/api/tenants/current" -H "Authorization: Bearer $TOKEN" | json_get data.tenantId)"
  [ -n "$TENANT_ID" ] && ok "当前租户 $TENANT_ID" || bad "无法解析当前租户"
fi

echo "== 3. 管理端：套件与计费"
ADMIN_TOKEN=""
if [ -n "$ADMIN_USER" ] && [ -n "$ADMIN_PASS" ]; then
  login="$(curl -s -X POST "$ADMIN/api/auth/login" -H 'Content-Type: application/json' \
      -d "{\"username\":\"$ADMIN_USER\",\"password\":\"$ADMIN_PASS\",\"clientId\":\"fl-admin\"}")"
  ADMIN_TOKEN="$(printf '%s' "$login" | json_get data.token)"
  [ -n "$ADMIN_TOKEN" ] && ok "管理端登录" || bad "管理端登录失败：$login"
else
  echo "  [SKIP] 未提供 --admin-user/--admin-password，跳过管理端写链路"
fi

if [ -n "$ADMIN_TOKEN" ]; then
  hdr=(-H "Authorization: Bearer $ADMIN_TOKEN")
  [ -n "$TENANT_ID" ] && hdr+=(-H "X-FL-Tenant: $TENANT_ID")
  for path in "/api/admin/suites" "/api/admin/billing/plans"; do
    code="$(curl -s -o /tmp/fl-verify-body -w '%{http_code}' "${hdr[@]}" "$ADMIN$path")"
    if [ "$code" = "200" ]; then ok "GET $path"; else bad "GET $path HTTP $code $(head -c 200 /tmp/fl-verify-body)"; fi
  done

  if [ -n "$TENANT_ID" ] && [ -n "$SUITE_CODE" ] && [ "$WITH_WRITE" -eq 1 ]; then
    key="verify-$(date +%s)"
    code="$(curl -s -o /tmp/fl-verify-body -w '%{http_code}' -X POST \
      "$ADMIN/api/admin/tenants/$TENANT_ID/suite-installations" "${hdr[@]}" \
      -H "Idempotency-Key: $key" -H 'Content-Type: application/json' \
      -d "{\"suiteCode\":\"$SUITE_CODE\",\"mode\":\"PRODUCTION\"}")"
    install_id="$(cat /tmp/fl-verify-body | json_get data.installId)"
    if [ "$code" = "202" ] && [ -n "$install_id" ]; then
      ok "套件安装已受理 $SUITE_CODE ($install_id)"
      status=""
      for _ in $(seq 1 20); do
        status="$(curl -s "${hdr[@]}" "$ADMIN/api/admin/tenants/$TENANT_ID/suite-installations/$install_id" | json_get data.status)"
        case "$status" in INSTALLED|FAILED) break ;; esac
        sleep 3
      done
      [ "$status" = "INSTALLED" ] && ok "套件安装完成（$status）" || bad "套件安装未成功（$status）"
    else
      bad "套件安装受理失败 HTTP $code $(head -c 200 /tmp/fl-verify-body)"
    fi
  fi
fi

echo
if [ "$FAIL" -eq 0 ]; then echo "验收通过"; else echo "验收存在失败项" >&2; fi
exit "$FAIL"
