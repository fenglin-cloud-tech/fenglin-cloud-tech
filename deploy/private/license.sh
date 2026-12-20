#!/usr/bin/env bash
# 私有化许可配置：生成与校验 license.json（随 Helm 注入到 /etc/fl/license/license.json）。
#
# 用法：
#   deploy/private/license.sh generate --customer "某某集团" --expires-at 2027-12-31 \
#        --tenant-limit 50 --seat-limit 5000 --output license.json
#   deploy/private/license.sh validate license.json
set -euo pipefail

CMD="${1:-}"
shift || true
OUTPUT="license.json"
CUSTOMER=""
EXPIRES_AT=""
TENANT_LIMIT=0
SEAT_LIMIT=0
INPUT=""

case "$CMD" in
  generate)
    while [ $# -gt 0 ]; do
      case "$1" in
        --customer) CUSTOMER="$2"; shift 2 ;;
        --expires-at) EXPIRES_AT="$2"; shift 2 ;;
        --tenant-limit) TENANT_LIMIT="$2"; shift 2 ;;
        --seat-limit) SEAT_LIMIT="$2"; shift 2 ;;
        --output) OUTPUT="$2"; shift 2 ;;
        *) echo "未知参数：$1" >&2; exit 1 ;;
      esac
    done
    [ -n "$CUSTOMER" ] || { echo "--customer 必填" >&2; exit 1; }
    [ -n "$EXPIRES_AT" ] || { echo "--expires-at 必填（YYYY-MM-DD）" >&2; exit 1; }
    python3 - "$OUTPUT" "$CUSTOMER" "$EXPIRES_AT" "$TENANT_LIMIT" "$SEAT_LIMIT" <<'PY'
import json, sys, datetime
out, customer, expires, tenants, seats = sys.argv[1:6]
data = {
    "product": "Fenglin Cloud Hub",
    "edition": "private",
    "customer": customer,
    "issuedAt": datetime.date.today().isoformat(),
    "expiresAt": expires,
    "tenantLimit": int(tenants),
    "seatLimit": int(seats),
}
with open(out, "w", encoding="utf-8") as fh:
    json.dump(data, fh, ensure_ascii=False, indent=2)
    fh.write("\n")
print(f"已生成 {out}")
PY
    ;;
  validate)
    INPUT="${1:-}"
    [ -n "$INPUT" ] || { echo "用法：license.sh validate license.json" >&2; exit 1; }
    python3 - "$INPUT" <<'PY'
import json, sys, datetime
path = sys.argv[1]
with open(path, encoding="utf-8") as fh:
    data = json.load(fh)
missing = [k for k in ("product", "customer", "expiresAt") if not data.get(k)]
if missing:
    raise SystemExit(f"许可缺少字段：{', '.join(missing)}")
expires = datetime.date.fromisoformat(data["expiresAt"])
today = datetime.date.today()
if expires < today:
    raise SystemExit(f"许可已过期：{expires}")
print(f"许可有效：{data['customer']}，到期 {expires}（剩余 {(expires - today).days} 天）")
PY
    ;;
  *)
    sed -n '2,9p' "$0"
    exit 1
    ;;
esac
