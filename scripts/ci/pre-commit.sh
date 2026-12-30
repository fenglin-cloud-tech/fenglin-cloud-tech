#!/usr/bin/env bash
# 提交前门禁（第 3 章代码规范的本地快速校验）。
#
# 安装：git config core.hooksPath githooks
# 跳过：git commit --no-verify（仅限紧急情况，CI 会再次拦截）
#
# 校验范围：本次暂存（staged）的 Java 文件 + 全仓密钥扫描 + 合规基线。
# 设计为秒级完成，不启动 Maven；完整规则以 mvn verify（Checkstyle/ArchUnit）为准。
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "${ROOT}"

FAILED=0

fail() {
  printf '  [FAIL] %s\n' "$1"
  FAILED=1
}

printf '== 1/3 暂存文件的代码卫生与命名 ==\n'
STAGED=()
JAVA_FILES=()
mapfile -t STAGED < <(git diff --cached --name-only --diff-filter=ACM)
for f in "${STAGED[@]}"; do
  [[ "${f}" == *.java ]] && JAVA_FILES+=("${f}")
done

if [[ ${#JAVA_FILES[@]} -gt 0 ]]; then
  if ! python3 scripts/ci/check-java-style.py "${JAVA_FILES[@]}"; then
    FAILED=1
  fi
  if ! python3 scripts/ci/check-package-naming.py "${JAVA_FILES[@]}"; then
    FAILED=1
  fi
else
  printf '  [SKIP] 本次提交没有 Java 文件\n'
fi

printf '== 2/3 硬编码密钥扫描 ==\n'
if [[ -x scripts/compliance/check-hardcoded-secrets.sh ]]; then
  if ! ./scripts/compliance/check-hardcoded-secrets.sh --strict >/tmp/fl-secret-scan.log 2>&1; then
    fail "疑似硬编码密钥/默认口令，详见 /tmp/fl-secret-scan.log"
  fi
else
  printf '  [SKIP] 缺少 scripts/compliance/check-hardcoded-secrets.sh\n'
fi

printf '== 3/3 合规基线（SELECT * / 端点鉴权）==\n'
if command -v python3 >/dev/null 2>&1; then
  if ! python3 scripts/ci/check-baselines.py; then
    fail "合规基线被突破"
  fi
else
  printf '  [SKIP] 未安装 python3\n'
fi

if [[ "${FAILED}" -ne 0 ]]; then
  printf '\n提交被拦截：请修复上述问题，或使用 git commit --no-verify 临时跳过（CI 仍会拦截）。\n'
  exit 1
fi
printf '\nPASS：提交前检查全部通过。\n'
