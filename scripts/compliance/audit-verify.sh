#!/usr/bin/env bash
# 审计哈希链校验（等保三级：审计记录完整性）
#
# 作用：
#   调用审计服务 /api/audit/chain/verify，逐租户重算 SHA-256 链，
#   检测内容篡改、序号断裂与前序哈希不一致；校验结果可作为测评证据留档。
#
# 用法：
#   export FL_AUDIT_URL=http://127.0.0.1:8084
#   export FL_AUDIT_TENANT=tnt_demo      # 可选；不填则校验全部作用域（平台管理员）
#   ./scripts/compliance/audit-verify.sh
#
# 说明：
#   - 脚本走内网直连审计服务，携带受信运维身份头；审计服务不得暴露到公网。
#   - 退出码：0 全部有效；1 存在断链/篡改；2 调用失败。
set -Eeuo pipefail

FL_AUDIT_URL="${FL_AUDIT_URL:-http://127.0.0.1:8084}"
FL_AUDIT_TENANT="${FL_AUDIT_TENANT:-}"
CURL="${CURL:-curl}"

URL="${FL_AUDIT_URL%/}/api/audit/chain/verify"
if [[ -n "${FL_AUDIT_TENANT}" ]]; then
    URL="${URL}?tenantId=${FL_AUDIT_TENANT}"
fi

command -v "${CURL}" >/dev/null || { echo "ERROR: 未找到 curl" >&2; exit 2; }

BODY="$(mktemp)"
trap 'rm -f "${BODY}"' EXIT

HTTP_CODE="$("${CURL}" -sS -o "${BODY}" -w '%{http_code}' "${URL}" \
    -H 'X-FL-User: ops-audit-verify' \
    -H 'X-FL-User-Name: b3BzLWF1ZGl0LXZlcmlmeQ==' \
    -H 'X-FL-Roles: PLATFORM_ADMIN' \
    -H 'X-FL-Perms: admin.audit.read' \
    -H 'X-FL-Client: fl-admin' || true)"

if [[ "${HTTP_CODE}" != "200" ]]; then
    echo "ERROR: 审计校验接口返回 HTTP ${HTTP_CODE}" >&2
    cat "${BODY}" >&2
    exit 2
fi

python3 - "${BODY}" <<'PY'
import json, sys

with open(sys.argv[1], encoding="utf-8") as handle:
    payload = json.load(handle)

reports = payload.get("data") or []
broken = [report for report in reports if not report.get("valid")]
for report in reports:
    state = "OK" if report.get("valid") else "BROKEN"
    print(f"[{state}] scope={report.get('scope')} checked={report.get('checked')} "
          f"legacy={report.get('legacyRows')} lastHash={report.get('lastHash')}")
    if not report.get("valid"):
        print(f"         brokenId={report.get('brokenId')} reason={report.get('reason')}")

if not reports:
    print("WARN: 未返回任何链（库中可能尚无带链记录）")
    sys.exit(0)

sys.exit(1 if broken else 0)
PY
