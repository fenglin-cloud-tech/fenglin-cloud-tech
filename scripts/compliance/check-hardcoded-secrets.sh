#!/usr/bin/env bash
# 硬编码密钥/默认口令检查（可接入 CI 的密钥门禁）
#
# 用法：
#   ./scripts/compliance/check-hardcoded-secrets.sh            # 报告模式，始终退出 0
#   ./scripts/compliance/check-hardcoded-secrets.sh --strict   # 门禁模式，发现即退出 1
#
# 说明：
#   - 仅扫描 Git 跟踪的文件；非 Git 目录退化为 find。
#   - 允许清单见 scripts/compliance/secret-scan-allowlist.txt（按正则匹配“模式:文件:行”）。
#   - 本脚本用于“已知模式”兜底，不能替代专业 Secret Scanning（熵检测）。
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
STRICT=0
[[ "${1:-}" == "--strict" ]] && STRICT=1

ALLOWLIST="${ROOT}/scripts/compliance/secret-scan-allowlist.txt"
TMP="$(mktemp)"
trap 'rm -f "${TMP}"' EXIT

# 名称|正则
PATTERNS=(
  "默认JWT密钥|fenglin-cloud-hub-p0-dev-secret-change-me"
  "数据库默认口令|fenglin_p0"
  "演示账号口令|(?i)(admin|user|tenant)@12345"
  "云厂商AccessKey|AKIA[0-9A-Z]{16}"
  "私钥内容|BEGIN (RSA |EC |OPENSSH |DSA )?PRIVATE KEY"
  "明文口令赋值|(password|passwd|secret|api[_-]?key|access[_-]?token)[[:space:]]*[:=][[:space:]]*[\"'][^\"']{6,}[\"']"
)

scan() {
  local pattern="$1"
  if git -C "${ROOT}" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    # core.quotepath=false：避免中文/特殊字符路径被转义加引号，导致允许清单无法按路径匹配
    git -C "${ROOT}" -c core.quotepath=false grep -nIE "${pattern}" -- \
      . \
      ':(exclude)docs/screenshots/*' \
      ':(exclude)**/target/*' \
      ':(exclude)**/node_modules/*' \
      ':(exclude)**/*.min.js' 2>/dev/null || true
  else
    grep -rnIE "${pattern}" "${ROOT}" \
      --exclude-dir=.git --exclude-dir=target --exclude-dir=node_modules \
      --exclude='*.min.js' 2>/dev/null || true
  fi
}

TOTAL=0
for entry in "${PATTERNS[@]}"; do
  name="${entry%%|*}"
  pattern="${entry#*|}"
  # 通用口令赋值只扫配置文件，避免误报业务代码
  if [[ "${name}" == "明文口令赋值" ]]; then
    raw="$(scan "${pattern}" | awk -F: '$1 ~ /\.(yml|yaml|properties|sh)$/ || $1 ~ /(^|\/)\.env/ {print}')"
  else
    raw="$(scan "${pattern}")"
  fi
  [[ -z "${raw}" ]] && continue

  filtered="${raw}"
  if [[ -f "${ALLOWLIST}" ]]; then
    while IFS= read -r allow; do
      [[ -z "${allow}" || "${allow}" == \#* ]] && continue
      filtered="$(printf '%s\n' "${filtered}" | grep -vE "${allow}" || true)"
    done < "${ALLOWLIST}"
  fi

  [[ -z "${filtered}" ]] && continue
  count="$(printf '%s\n' "${filtered}" | wc -l)"
  TOTAL=$((TOTAL + count))
  printf '\n[%s] 命中 %s 处：\n' "${name}" "${count}"
  printf '%s\n' "${filtered}" | sed 's/^/  /'
done

printf '\n==============================\n'
if [[ "${TOTAL}" -eq 0 ]]; then
  printf 'PASS：未发现已知硬编码密钥/默认口令模式。\n'
  exit 0
fi

printf 'FAIL：共发现 %s 处疑似硬编码密钥/默认口令。\n' "${TOTAL}"
printf '处置：改为环境变量/KMS 注入；演示值仅限 dev profile；历史值视同泄露需轮换。\n'
printf '允许清单：%s\n' "${ALLOWLIST}"
if [[ "${STRICT}" == "1" ]]; then
  exit 1
fi
exit 0
