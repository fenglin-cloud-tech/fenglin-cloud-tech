#!/usr/bin/env bash
# 丰麟云枢私有化安装（离线可用，幂等：重复执行等价于 helm upgrade --install）。
#
# 用法：
#   sudo deploy/private/install.sh --bundle /opt/fenglin-cloud-hub-offline-0.1.0 \
#        --namespace fenglin --release fenglin [--values values-offline.yaml] [--license license.json]
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
BUNDLE=""
NAMESPACE="fenglin"
RELEASE="fenglin"
VALUES=""
LICENSE=""
TIMEOUT="10m"

while [ $# -gt 0 ]; do
  case "$1" in
    --bundle) BUNDLE="$2"; shift 2 ;;
    --namespace) NAMESPACE="$2"; shift 2 ;;
    --release) RELEASE="$2"; shift 2 ;;
    --values) VALUES="$2"; shift 2 ;;
    --license) LICENSE="$2"; shift 2 ;;
    --timeout) TIMEOUT="$2"; shift 2 ;;
    -h|--help) sed -n '2,8p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

command -v kubectl >/dev/null 2>&1 || { echo "未找到 kubectl" >&2; exit 1; }
command -v helm >/dev/null 2>&1 || { echo "未找到 helm" >&2; exit 1; }

SCRIPTS_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -z "$BUNDLE" ]; then
  if [ -d "$SCRIPTS_DIR/../chart/fenglin-cloud-hub" ]; then
    BUNDLE="$(cd "$SCRIPTS_DIR/.." && pwd)"
  else
    BUNDLE="$ROOT"
  fi
fi

if [ -d "$BUNDLE/chart/fenglin-cloud-hub" ]; then
  CHART="$BUNDLE/chart/fenglin-cloud-hub"
elif [ -d "$ROOT/infra/manifests/helm/fenglin-cloud-hub" ]; then
  CHART="$ROOT/infra/manifests/helm/fenglin-cloud-hub"
else
  echo "未找到 Chart：$BUNDLE/chart/fenglin-cloud-hub" >&2
  exit 1
fi

echo "==> 校验离线包"
if [ -f "$BUNDLE/SHA256SUMS" ]; then
  (cd "$BUNDLE" && sha256sum -c SHA256SUMS --ignore-missing)
fi

echo "==> 导入镜像"
if [ -f "$BUNDLE/images.tar" ]; then
  if command -v nerdctl >/dev/null 2>&1; then
    nerdctl -n k8s.io load -i "$BUNDLE/images.tar"
  elif command -v ctr >/dev/null 2>&1; then
    ctr -n k8s.io images import "$BUNDLE/images.tar"
  elif command -v docker >/dev/null 2>&1; then
    docker load -i "$BUNDLE/images.tar"
  else
    echo "未找到 nerdctl/ctr/docker，无法导入镜像" >&2
    exit 1
  fi
else
  echo "  未发现 images.tar（dry-run 包），跳过镜像导入"
fi

if [ -z "$VALUES" ]; then
  VALUES="$BUNDLE/values-offline.yaml"
fi
if [ ! -f "$VALUES" ]; then
  echo "未找到 values 文件：$VALUES（可执行 $SCRIPTS_DIR/gen-values.sh 生成）" >&2
  exit 1
fi

HELM_ARGS=(-f "$VALUES" --timeout "$TIMEOUT" --wait --atomic)
if [ -n "$LICENSE" ]; then
  [ -f "$LICENSE" ] || { echo "许可文件不存在：$LICENSE" >&2; exit 1; }
  HELM_ARGS+=(--set license.enabled=true --set-file license.content="$LICENSE")
fi

echo "==> helm upgrade --install"
helm upgrade --install "$RELEASE" "$CHART" \
  --namespace "$NAMESPACE" --create-namespace \
  "${HELM_ARGS[@]}"

echo "==> 等待基础组件"
kubectl -n "$NAMESPACE" rollout status statefulset/postgres --timeout="$TIMEOUT" || true
kubectl -n "$NAMESPACE" rollout status deployment/fl-gateway --timeout="$TIMEOUT"
kubectl -n "$NAMESPACE" rollout status deployment/fl-gateway-admin --timeout="$TIMEOUT"
kubectl -n "$NAMESPACE" rollout status deployment/fl-web --timeout="$TIMEOUT"

echo "==> 健康检查"
"$SCRIPTS_DIR/healthcheck.sh" --namespace "$NAMESPACE" --release "$RELEASE" || true

echo "安装完成。用户端：kubectl -n $NAMESPACE port-forward svc/fl-web 5173:5173"
