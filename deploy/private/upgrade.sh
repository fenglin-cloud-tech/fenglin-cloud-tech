#!/usr/bin/env bash
# 私有化升级：滚动更新并保留上一版本用于回滚。
#
# 用法：
#   deploy/private/upgrade.sh --release fenglin --namespace fenglin \
#        --chart /opt/fenglin-cloud-hub-offline-0.2.0/chart/fenglin-cloud-hub \
#        --values values-offline.yaml [--license license.json] [--timeout 15m]
set -euo pipefail

RELEASE="fenglin"
NAMESPACE="fenglin"
CHART=""
VALUES=""
LICENSE=""
TIMEOUT="15m"

while [ $# -gt 0 ]; do
  case "$1" in
    --release) RELEASE="$2"; shift 2 ;;
    --namespace) NAMESPACE="$2"; shift 2 ;;
    --chart) CHART="$2"; shift 2 ;;
    --values) VALUES="$2"; shift 2 ;;
    --license) LICENSE="$2"; shift 2 ;;
    --timeout) TIMEOUT="$2"; shift 2 ;;
    -h|--help) sed -n '2,6p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

[ -n "$CHART" ] || { echo "--chart 必填" >&2; exit 1; }
[ -f "$VALUES" ] || { echo "values 不存在：$VALUES" >&2; exit 1; }

echo "==> 升级前记录当前 revision"
helm -n "$NAMESPACE" history "$RELEASE" | tail -5

ARGS=(-f "$VALUES" --timeout "$TIMEOUT" --wait --atomic)
if [ -n "$LICENSE" ]; then
  ARGS+=(--set license.enabled=true --set-file license.content="$LICENSE")
fi

echo "==> helm upgrade"
helm -n "$NAMESPACE" upgrade "$RELEASE" "$CHART" "${ARGS[@]}"

echo "==> 滚动状态"
kubectl -n "$NAMESPACE" rollout status deployment/fl-gateway --timeout="$TIMEOUT"
kubectl -n "$NAMESPACE" rollout status deployment/fl-gateway-admin --timeout="$TIMEOUT"
kubectl -n "$NAMESPACE" rollout status deployment/fl-web --timeout="$TIMEOUT"

echo "升级完成；如需回滚：deploy/private/rollback.sh --namespace $NAMESPACE --release $RELEASE"
