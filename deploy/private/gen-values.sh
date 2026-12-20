#!/usr/bin/env bash
# 生成私有化 values-offline.yaml（含一次性随机密钥，权限 600）。
#
# 用法：
#   deploy/private/gen-values.sh --output values-offline.yaml \
#        --public-host hub.example.com --admin-host admin.example.com [--tag 0.1.0]
set -euo pipefail

OUTPUT="./values-offline.yaml"
PUBLIC_HOST="hub.example.com"
ADMIN_HOST="admin.example.com"
TAG="0.1.0"
REGISTRY=""
CUSTOMER=""
EXPIRES_AT=""

while [ $# -gt 0 ]; do
  case "$1" in
    --output) OUTPUT="$2"; shift 2 ;;
    --public-host) PUBLIC_HOST="$2"; shift 2 ;;
    --admin-host) ADMIN_HOST="$2"; shift 2 ;;
    --tag) TAG="$2"; shift 2 ;;
    --registry) REGISTRY="$2"; shift 2 ;;
    --customer) CUSTOMER="$2"; shift 2 ;;
    --expires-at) EXPIRES_AT="$2"; shift 2 ;;
    -h|--help) sed -n '2,7p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 1 ;;
  esac
done

gen() { python3 -c 'import secrets;print(secrets.token_hex(int(__import__("sys").argv[1])))' "$1"; }

umask 077
cat > "$OUTPUT" <<EOF
# 由 deploy/private/gen-values.sh 生成；含明文密钥，禁止提交仓库或外发。
global:
  imageTag: "$TAG"
  imageRegistry: "$REGISTRY"
security:
  jwtSecret: "$(gen 32)"
  jwtPreviousSecrets: ""
  cryptoSalt: "$(gen 16)"
  serviceAuthSecret: "$(gen 32)"
  dbPassword: "$(gen 24)"
redis:
  password: "$(gen 24)"
minio:
  rootUser: "fl-minio-admin"
  rootPassword: "$(gen 24)"
license:
  enabled: true
  customer: "$CUSTOMER"
  expiresAt: "$EXPIRES_AT"
  tenantLimit: 0
  seatLimit: 0
ingress:
  enabled: true
  publicHost: "$PUBLIC_HOST"
  adminHost: "$ADMIN_HOST"
EOF
chmod 600 "$OUTPUT"
echo "已生成：$OUTPUT"
echo "下一步：deploy/private/install.sh --bundle <离线包> --values $OUTPUT --license license.json"
