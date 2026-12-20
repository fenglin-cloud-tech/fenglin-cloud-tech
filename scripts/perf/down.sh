#!/usr/bin/env bash
# 停止 scripts/perf/up.sh 拉起的压测环境
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
RUN="${FL_PERF_RUN_DIR:-$ROOT/.run/perf}"

if [ ! -d "$RUN" ]; then
  echo "未找到 $RUN，无需停止"
  exit 0
fi

for pidfile in "$RUN"/*.pid; do
  [ -e "$pidfile" ] || continue
  name="$(basename "$pidfile" .pid)"
  pid="$(cat "$pidfile" 2>/dev/null || true)"
  if [ -n "${pid:-}" ] && kill -0 "$pid" 2>/dev/null; then
    kill "$pid" 2>/dev/null || true
    for _ in $(seq 1 20); do
      kill -0 "$pid" 2>/dev/null || break
      sleep 1
    done
    kill -9 "$pid" 2>/dev/null || true
    echo "  - 已停止 $name（pid $pid）"
  fi
  rm -f "$pidfile"
done
echo "压测环境已停止"
