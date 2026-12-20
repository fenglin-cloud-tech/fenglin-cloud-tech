#!/usr/bin/env bash
# 私有化回滚：默认回滚到上一个 revision，也可指定 --revision。
#
# 用法：
#   deploy/private/rollback.sh --namespace fenglin --release fenglin [--revision 3] [--timeout 10m]
set -euo pipefail

RELEASE="fenglin"
NAMESPACE="fenglin"
REVISION=""
TIMEOUT="10m"

while [ $# -gt 0 ]; do
  case "$1" in
    --release) RELEASE="$2"; shift 2 ;;
    --namespace) NAMESPACE="$2"; shift 2 ;;
    --revision) REVISION="$2"; shift 2 ;;
    --timeout) TIMEOUT="$2"; shift 2 ;;
    -h|--help) sed -n '2,6p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

echo "==> 当前发布历史"
helm -n "$NAMESPACE" history "$RELEASE"

if [ -n "$REVISION" ]; then
  echo "==> 回滚到 revision $REVISION"
  helm -n "$NAMESPACE" rollback "$RELEASE" "$REVISION" --wait --timeout "$TIMEOUT"
else
  echo "==> 回滚到上一个 revision"
  helm -n "$NAMESPACE" rollback "$RELEASE" --wait --timeout "$TIMEOUT"
fi

kubectl -n "$NAMESPACE" rollout status deployment/fl-gateway --timeout="$TIMEOUT"
kubectl -n "$NAMESPACE" rollout status deployment/fl-gateway-admin --timeout="$TIMEOUT"
kubectl -n "$NAMESPACE" rollout status deployment/fl-web --timeout="$TIMEOUT"
echo "回滚完成"
