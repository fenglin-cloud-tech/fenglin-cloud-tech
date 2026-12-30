#!/usr/bin/env bash
# P49 缺陷修复 · H2 profile 全量冒烟（单次调用内完成启动/冒烟/停止）
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"
export JAVA_HOME=/home/trae/tools/jdk-21.0.13.1+2
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p .run/p49
export FL_HCM_PORT=18087
export FL_FIN_PORT=18088

cleanup() {
  bash scripts/dev/stop-local.sh >/dev/null 2>&1 || true
}
trap cleanup EXIT

echo '==> 启动 H2 profile 本地环境'
bash scripts/dev/start-local.sh --no-build > .run/p49/h2-start.log 2>&1
start_rc=$?
echo "start-local rc=$start_rc"
if [ "$start_rc" -ne 0 ]; then
  tail -60 .run/p49/h2-start.log
  exit "$start_rc"
fi

export FL_HCM_HEALTH_URL="http://127.0.0.1:$FL_HCM_PORT"
export FL_FIN_HEALTH_URL="http://127.0.0.1:$FL_FIN_PORT"
echo '==> 运行 H2 全量冒烟'
python3 scripts/ci/smoke-test.py > .run/p49/h2-smoke.log 2>&1
smoke_rc=$?
tail -25 .run/p49/h2-smoke.log
echo "H2_SMOKE_RC=$smoke_rc"
exit "$smoke_rc"
