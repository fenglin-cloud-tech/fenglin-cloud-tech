#!/usr/bin/env bash
# 审计锚定补采与校验脚本（供日终任务/季度抽样复核使用）。
#
# 用法：
#   FL_AUDIT_TOKEN=<审计管理员 JWT> scripts/compliance/audit-anchor-verify.sh
#   FL_AUDIT_TOKEN=... ANCHOR_DATE=2026-12-18 scripts/compliance/audit-anchor-verify.sh
#
# 说明：脚本只调用审计服务 API，不直接连库；未能取得令牌时以非 0 退出，便于流水线卡点。
set -euo pipefail

BASE="${FL_AUDIT_URL:-http://localhost:8084}"
TOKEN="${FL_AUDIT_TOKEN:-}"
DATE="${ANCHOR_DATE:-}"
SERVICE_TOKEN="${FL_SERVICE_AUTH_TOKEN:-}"

if [[ -z "$TOKEN" ]]; then
  echo "缺少 FL_AUDIT_TOKEN（审计管理员访问令牌）" >&2
  exit 2
fi

headers=(-H "Authorization: Bearer ${TOKEN}")
if [[ -n "$SERVICE_TOKEN" ]]; then
  headers+=(-H "X-FL-Service-Token: ${SERVICE_TOKEN}")
fi

echo "== 1/3 触发日终锚定（date=${DATE:-今天}）"
curl -fsS -X POST "${BASE}/api/audit/anchor/run${DATE:+?date=${DATE}}" "${headers[@]}" \
  | python3 -c 'import sys,json;d=json.load(sys.stdin);print("新增锚定记录：",len(d.get("data") or []))'

echo "== 2/3 校验全部锚定"
curl -fsS "${BASE}/api/audit/anchor/verify" "${headers[@]}" > /tmp/anchor-verify.json
python3 - <<'PY'
import json
data=json.load(open('/tmp/anchor-verify.json')).get('data') or []
failed=[r for r in data if not r.get('anchorMatched')]
print(f"锚定总数 {len(data)}，失败 {len(failed)}")
for r in failed:
    print("  FAIL:", r.get('scope'), r.get('reason'))
raise SystemExit(1 if failed else 0)
PY

echo "== 3/3 完成：锚定链完整、签名与链尾哈希均匹配"
