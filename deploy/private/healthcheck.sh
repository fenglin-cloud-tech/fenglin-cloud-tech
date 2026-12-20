#!/usr/bin/env bash
# 私有化部署健康检查：工作负载、基础设施、入口与 19 个前端产物。
#
# 用法：
#   deploy/private/healthcheck.sh --namespace fenglin --release fenglin
#   deploy/private/healthcheck.sh --base-url https://hub.example.com --admin-url https://admin.example.com
set -uo pipefail

NAMESPACE="fenglin"
RELEASE="fenglin"
BASE=""
ADMIN=""
FAIL=0
PF_PIDS=()

cleanup() {
  for pid in "${PF_PIDS[@]:-}"; do
    kill "$pid" >/dev/null 2>&1 || true
  done
}
trap cleanup EXIT

while [ $# -gt 0 ]; do
  case "$1" in
    --namespace) NAMESPACE="$2"; shift 2 ;;
    --release) RELEASE="$2"; shift 2 ;;
    --base-url) BASE="$2"; shift 2 ;;
    --admin-url) ADMIN="$2"; shift 2 ;;
    -h|--help) sed -n '2,7p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

ok() { echo "  [OK]   $1"; }
bad() { echo "  [FAIL] $1"; FAIL=1; }

if [ -z "$BASE" ]; then
  command -v kubectl >/dev/null 2>&1 || { echo "未找到 kubectl；可改用 --base-url" >&2; exit 2; }
  echo "==> 工作负载"
  not_ready="$(kubectl -n "$NAMESPACE" get deploy -o jsonpath='{range .items[*]}{.metadata.name}{" "}{.status.readyReplicas}{" "}{.spec.replicas}{"\n"}{end}' 2>/dev/null | awk 'NF==3 && ($2=="" || $2!=$3){print $1" "$2"/"$3}')"
  if [ -z "$not_ready" ]; then ok "全部 Deployment 就绪"; else bad "未就绪 Deployment：$not_ready"; fi

  echo "==> 基础设施"
  for sts in postgres redis kafka minio; do
    ready="$(kubectl -n "$NAMESPACE" get statefulset "$sts" -o jsonpath='{.status.readyReplicas}' 2>/dev/null || true)"
    if [ "${ready:-0}" -ge 1 ]; then ok "$sts ready"; else bad "$sts 未就绪"; fi
  done

  echo "==> 建立临时端口转发"
  kubectl -n "$NAMESPACE" port-forward svc/fl-web 18080:5173 >/tmp/fl-hc-web.log 2>&1 &
  PF_PIDS+=($!)
  kubectl -n "$NAMESPACE" port-forward svc/fl-web 18081:5174 >/tmp/fl-hc-admin.log 2>&1 &
  PF_PIDS+=($!)
  for _ in $(seq 1 20); do
    curl -fsS http://127.0.0.1:18080/healthz >/dev/null 2>&1 && break
    sleep 1
  done
  BASE="http://127.0.0.1:18080"
  ADMIN="http://127.0.0.1:18081"
fi

[ -n "$ADMIN" ] || ADMIN="${BASE%:5173}:5174"

echo "==> 入口健康"
code="$(curl -s -o /dev/null -w '%{http_code}' "$BASE/healthz" || true)"
[ "$code" = "200" ] && ok "用户端 /healthz" || bad "用户端 /healthz HTTP $code"
code="$(curl -s -o /dev/null -w '%{http_code}' "$ADMIN/healthz" || true)"
[ "$code" = "200" ] && ok "管理端 /healthz" || bad "管理端 /healthz HTTP $code"

echo "==> 19 个前端产物"
code="$(curl -s -o /dev/null -w '%{http_code}' "$BASE/")"
[ "$code" = "200" ] && ok "workbench /" || bad "workbench / HTTP $code"
code="$(curl -s -o /dev/null -w '%{http_code}' "$ADMIN/")"
[ "$code" = "200" ] && ok "admin /" || bad "admin / HTTP $code"
for app in expense hcm fin eam grc pay oac scm crm pm bi mom ai cln edu tms pos; do
  url="$BASE/micro/$app/$app-app.js"
  code="$(curl -s -o /tmp/fl-micro.js -w '%{http_code}' "$url")"
  if [ "$code" = "200" ] && grep -q "mount" /tmp/fl-micro.js; then
    ok "micro/$app"
  else
    bad "micro/$app HTTP $code"
  fi
done

echo "==> 网关"
code="$(curl -s -o /dev/null -w '%{http_code}' "$BASE/api/auth/me")"
if [ "$code" -ge 200 ] && [ "$code" -lt 500 ]; then ok "用户端 /api 可达（HTTP $code）"; else bad "用户端 /api HTTP $code"; fi
code="$(curl -s -o /dev/null -w '%{http_code}' "$ADMIN/api/auth/me")"
if [ "$code" -ge 200 ] && [ "$code" -lt 500 ]; then ok "管理端 /api 可达（HTTP $code）"; else bad "管理端 /api HTTP $code"; fi

if [ "$FAIL" -eq 0 ]; then
  echo "健康检查通过"
else
  echo "健康检查存在失败项" >&2
fi
exit "$FAIL"
