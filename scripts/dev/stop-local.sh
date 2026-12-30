#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
RUN="$ROOT/.run"

if [ ! -d "$RUN" ]; then
  echo "没有运行中的服务"
  exit 0
fi

for pidfile in "$RUN"/*.pid; do
  [ -e "$pidfile" ] || continue
  name="$(basename "$pidfile" .pid)"
  pid="$(cat "$pidfile")"
  if kill -0 "$pid" 2>/dev/null; then
    kill "$pid" 2>/dev/null || true
    echo "已停止 $name（pid $pid）"
  fi
  rm -f "$pidfile"
done

sleep 1
echo "完成。日志保留在 $RUN/logs"
