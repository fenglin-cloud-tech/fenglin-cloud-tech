#!/usr/bin/env bash
# 构建丰麟云枢私有化离线安装包：21 个业务镜像 + 4 个基础设施镜像 + Helm Chart + 安装脚本。
#
# 用法：
#   deploy/private/build-offline-bundle.sh --tag 0.1.0 [--registry fenglin] [--output dist/offline]
#   deploy/private/build-offline-bundle.sh --dry-run          # 仅校验并生成清单，不构建镜像
#
# 产物：<output>/fenglin-cloud-hub-offline-<tag>.tar.gz
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
TAG="0.1.0"
REGISTRY="fenglin"
OUTPUT="$ROOT/dist/offline"
DRY_RUN=0

while [ $# -gt 0 ]; do
  case "$1" in
    --tag) TAG="$2"; shift 2 ;;
    --registry) REGISTRY="$2"; shift 2 ;;
    --output) OUTPUT="$2"; shift 2 ;;
    --dry-run) DRY_RUN=1; shift ;;
    -h|--help) sed -n '2,12p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

PLATFORM_MODULES=(backend/platform/audit backend/platform/iam backend/platform/tenant backend/platform/billing backend/platform/authz backend/platform/gateway)
DOMAIN_MODULES=(backend/domains/workbench backend/domains/expense backend/domains/hcm backend/domains/fin backend/domains/eam backend/domains/grc backend/domains/pay backend/domains/oac backend/domains/scm backend/domains/crm backend/domains/pm backend/domains/bi backend/domains/mom backend/domains/ai)
INFRA_IMAGES=(postgres:16-alpine redis:7-alpine apache/kafka:3.7.0 minio/minio:RELEASE.2024-10-13T13-34-11Z)

app_image() {
  local module="$1" name
  name="$(basename "$module")"
  case "$module" in
    backend/platform/audit) echo "fl-mid-audit" ;;
    backend/platform/iam) echo "fl-mid-iam" ;;
    backend/platform/tenant) echo "fl-mid-tenant" ;;
    backend/platform/billing) echo "fl-mid-billing" ;;
    backend/platform/authz) echo "fl-mid-authz" ;;
    backend/platform/gateway) echo "fl-gateway" ;;
    backend/domains/*) echo "fl-biz-$name" ;;
    *) echo "fl-$name" ;;
  esac
}

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
BUNDLE="$WORK/fenglin-cloud-hub-offline-$TAG"
mkdir -p "$BUNDLE/scripts" "$BUNDLE/chart" "$OUTPUT"

echo "==> 生成镜像清单"
: > "$BUNDLE/images.txt"
for module in "${PLATFORM_MODULES[@]}" "${DOMAIN_MODULES[@]}"; do
  echo "$REGISTRY/$(app_image "$module"):$TAG" >> "$BUNDLE/images.txt"
done
echo "$REGISTRY/fl-web:$TAG" >> "$BUNDLE/images.txt"
printf '%s\n' "${INFRA_IMAGES[@]}" >> "$BUNDLE/images.txt"

if [ "$DRY_RUN" -eq 1 ]; then
  echo "==> dry-run：跳过镜像构建"
else
  command -v docker >/dev/null 2>&1 || { echo "未找到 docker，离线包构建需在联网构建机执行" >&2; exit 1; }
  echo "==> 构建后端服务镜像（19 个）"
  for module in "${PLATFORM_MODULES[@]}" "${DOMAIN_MODULES[@]}"; do
    image="$REGISTRY/$(app_image "$module"):$TAG"
    echo "  - $image"
    docker build -f "$ROOT/infra/images/Dockerfile.service" --build-arg "MODULE=$module" -t "$image" "$ROOT"
  done
  echo "==> 构建 Web 镜像（19 个前端）"
  docker build -f "$ROOT/infra/images/Dockerfile.web" -t "$REGISTRY/fl-web:$TAG" "$ROOT"
  echo "==> 拉取基础设施镜像"
  for image in "${INFRA_IMAGES[@]}"; do
    docker pull "$image"
  done
fi

echo "==> 打包 Chart"
cp -R "$ROOT/infra/manifests/helm/fenglin-cloud-hub" "$BUNDLE/chart/"
cp -R "$ROOT/deploy/private/." "$BUNDLE/scripts/"
cp "$ROOT/deploy/docker-compose.yml" "$BUNDLE/docker-compose.yml"
cp "$ROOT/infra/database/postgres/init.sql" "$BUNDLE/init.sql"

cat > "$BUNDLE/manifest.json" <<EOF
{
  "product": "Fenglin Cloud Hub",
  "edition": "private",
  "version": "$TAG",
  "createdAt": "$(date -u +%Y-%m-%dT%H:%M:%SZ)",
  "frontends": 19,
  "microApps": 17,
  "backendServices": 19,
  "gateways": 2,
  "infrastructure": ["postgresql", "redis", "kafka", "minio"],
  "helmChart": "chart/fenglin-cloud-hub"
}
EOF

if [ "$DRY_RUN" -eq 0 ]; then
  echo "==> 保存镜像归档 images.tar（体积较大）"
  docker save -o "$BUNDLE/images.tar" $(cat "$BUNDLE/images.txt")
fi

echo "==> 生成校验和"
(cd "$BUNDLE" && sha256sum images.txt manifest.json chart/fenglin-cloud-hub/Chart.yaml > SHA256SUMS)
if [ -f "$BUNDLE/images.tar" ]; then
  (cd "$BUNDLE" && sha256sum images.tar >> SHA256SUMS)
fi

echo "==> 生成交付包"
tar -C "$WORK" -czf "$OUTPUT/fenglin-cloud-hub-offline-$TAG.tar.gz" "fenglin-cloud-hub-offline-$TAG"
sha256sum "$OUTPUT/fenglin-cloud-hub-offline-$TAG.tar.gz" | tee "$OUTPUT/fenglin-cloud-hub-offline-$TAG.tar.gz.sha256"

echo "完成：$OUTPUT/fenglin-cloud-hub-offline-$TAG.tar.gz"
