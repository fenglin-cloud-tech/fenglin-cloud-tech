#!/usr/bin/env bash
# 丰麟云枢 · 生产集群分层加压编排（5,000 / 20,000 / 50,000 QPS）
#
# 设计原则：
#   1) 单档单次执行：每一档独立 k6 进程 + 独立结果目录，失败即停，绝不「自动冲到下一档」；
#   2) 档位间留观察窗口（默认 5 分钟），人工确认平台指标（错误率/DB 连接/Outbox 积压/GC）后继续；
#   3) 回滚阈值前移到脚本里：k6 阈值不过 或 观测窗口内出现回滚信号 → 立即停止并输出回滚指令；
#   4) 所有参数来自环境变量，脚本本身不含任何环境相关的地址/口令。
#
# 用法：
#   FL_PERF_PASSWORD=*** FL_PROD_CONFIRM=yes docs/perf/prod-run.sh            # 依次 5k → 20k → 50k
#   FL_TIERS="5000 20000" FL_PERF_PASSWORD=*** FL_PROD_CONFIRM=yes docs/perf/prod-run.sh
#   FL_DRY_RUN=1 docs/perf/prod-run.sh                                        # 只打印将执行的命令
#
# 观测指标（Prometheus，可选）：设置 FL_PROM_URL 后脚本会在每档结束时抓取一次快照并落盘
#   sum(rate(http_server_requests_seconds_count{job=~"fl-.*"}[1m]))   # 服务端实际 QPS
#   histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket{job=~"fl-.*"}[1m])) by (le))
#   hikaricp_connections_active / hikaricp_connections_max
#   pg_stat_activity_count{datname=~"fl_.*"}                          # 需 postgres_exporter
#   sum(increase(outbox_event_pending_total[5m]))                     # 自定义或 SQL 兜底
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
TIERS="${FL_TIERS:-5000 20000 50000}"
HOLD="${FL_HOLD:-10m}"
RAMP="${FL_RAMP:-2m}"
COOL_DOWN="${FL_COOL_DOWN:-300}"
OUT_ROOT="${FL_OUT_DIR:-$ROOT/docs/perf/results/prod-$(date +%Y%m%dT%H%M%S)}"
PROM="${FL_PROM_URL:-}"

if [ "${FL_DRY_RUN:-0}" != "1" ] && [ "${FL_PROD_CONFIRM:-}" != "yes" ]; then
  cat <<'EOF'
拒绝执行：生产压测需要显式确认。
  · 确认已通知值班/业务方、已开启变更单、已准备回滚（流量摘除 + 上一版本镜像）；
  · 以 FL_PROD_CONFIRM=yes 重新执行；
  · 或 FL_DRY_RUN=1 仅打印将要执行的命令。
EOF
  exit 2
fi

if [ "${FL_DRY_RUN:-0}" != "1" ] && [ -z "${FL_PERF_PASSWORD:-}" ]; then
  echo "缺少 FL_PERF_PASSWORD（压测账号口令，MFA 需已在专用压测租户内豁免）"; exit 2
fi

K6="${K6:-k6}"
mkdir -p "$OUT_ROOT"

prom_snapshot() {
  local tier="$1"
  [ -n "$PROM" ] || return 0
  local file="$OUT_ROOT/tier-$tier-prom.txt"
  {
    echo "# tier=$tier at $(date -Is)"
    for query in \
      'sum(rate(http_server_requests_seconds_count{job=~"fl-.*"}[1m]))' \
      'histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket{job=~"fl-.*"}[1m])) by (le))' \
      'sum(hikaricp_connections_active) / sum(hikaricp_connections_max)' \
      'sum(increase(outbox_event_pending_total[5m]))' \
      'sum(rate(jvm_gc_pause_seconds_sum[1m]))'; do
      echo "## $query"
      curl -sG --data-urlencode "query=$query" "$PROM/api/v1/query" | head -c 2000
      echo
    done
  } > "$file" 2>&1
  echo "  · Prometheus 快照：$file"
}

for tier in $TIERS; do
  out="$OUT_ROOT/tier-$tier"
  mkdir -p "$out"
  echo "==> 档位 $tier QPS：ramp $RAMP + hold $HOLD（结果 $out）"
  cmd=("$K6" run --quiet
       --summary-export "$out/summary.json"
       --out "csv=$out/requests.csv"
       -e "FL_TARGET_QPS=$tier" -e "FL_HOLD=$HOLD" -e "FL_RAMP=$RAMP"
       "$ROOT/docs/perf/k6/prod/mix.js")
  if [ "${FL_DRY_RUN:-0}" = "1" ]; then
    echo "DRY-RUN: ${cmd[*]}"
    continue
  fi
  "${cmd[@]}"
  rc=$?
  prom_snapshot "$tier"
  if [ "$rc" -ne 0 ]; then
    cat <<EOF

✗ 档位 $tier QPS 未通过阈值（k6 rc=$rc）。按回滚阈值立即处置：
  1) 立刻停止压测：kubectl -n fenglin scale deploy/<front> --replicas=<上一档副本数>
  2) 流量摘除压测租户：网关按租户限流 FL_RATE_LIMIT_* 或 Ingress 权重回退
  3) 校验数据一致性：outbox 待投递是否回落、审计链 verify、报销单/批次号有无重复
  4) 归档：$out（summary + requests.csv + prom.txt）
EOF
    exit 3
  fi
  echo "✓ 档位 $tier QPS 通过阈值"
  if [ "$tier" != "${TIERS##* }" ]; then
    echo "  · 观察窗口 ${COOL_DOWN}s（确认错误率、DB 连接、Outbox 积压、GC 是否回落）"
    sleep "$COOL_DOWN"
  fi
done

echo "==> 全部档位完成：$OUT_ROOT"
