#!/usr/bin/env bash
# 审计归档（等保三级：审计记录保存不少于 6 个月）
#
# 作用：
#   调用数据库受控函数 fl_audit_archive(cutoff, batch, operator)，
#   把早于 cutoff 的审计事件移入 audit_event_archive，并登记 audit_archive_batch。
#   函数内部强制 cutoff <= now() - 180 天，防止误删留存期内数据。
#
# 用法：
#   export PGHOST=127.0.0.1 PGPORT=5432 PGDATABASE=fl_audit PGUSER=fenglin
#   export PGPASSWORD='...'                 # 或使用 ~/.pgpass / 服务文件
#   ./scripts/compliance/audit-archive.sh --dry-run
#   ./scripts/compliance/audit-archive.sh                 # 默认归档 7 个月前
#   ./scripts/compliance/audit-archive.sh --months 8
#
# 建议：每天 02:00 由 cron/systemd timer 执行，产出写入归档日志目录留档。
# 退出码：0 成功；非 0 失败（便于监控告警）。
set -Eeuo pipefail

PSQL="${PSQL:-psql}"
PGDATABASE="${PGDATABASE:-fl_audit}"
OPERATOR="${OPERATOR:-$(whoami)}"
MONTHS=7
DRY_RUN=0

usage() {
    sed -n '2,20p' "$0" | sed 's/^# \{0,1\}//'
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --dry-run) DRY_RUN=1; shift ;;
        --months) MONTHS="${2:?--months 需要数值}"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "未知参数：$1" >&2; usage >&2; exit 2 ;;
    esac
done

if ! [[ "${MONTHS}" =~ ^[0-9]+$ ]] || [[ "${MONTHS}" -lt 6 ]]; then
    echo "ERROR: --months 必须为 ≥6 的整数（审计留存不少于 6 个月）" >&2
    exit 2
fi

command -v "${PSQL}" >/dev/null || { echo "ERROR: 未找到 ${PSQL}" >&2; exit 1; }

CUTOFF="((now() - interval '${MONTHS} months')::timestamp)"
BATCH="audit-archive-$(date -u +%Y%m%dT%H%M%SZ)"

if [[ "${DRY_RUN}" == "1" ]]; then
    echo "[audit-archive] dry-run：统计早于 ${MONTHS} 个月的数据（不移动）"
    "${PSQL}" -v ON_ERROR_STOP=1 -d "${PGDATABASE}" -At -c "
        SELECT format('scope=%s rows=%s', chain_scope, count(*))
        FROM audit_event
        WHERE occurred_at < ${CUTOFF}
        GROUP BY chain_scope ORDER BY chain_scope;"
    "${PSQL}" -v ON_ERROR_STOP=1 -d "${PGDATABASE}" -At -c "
        SELECT format('total=%s earliest=%s', count(*), min(occurred_at))
        FROM audit_event WHERE occurred_at < ${CUTOFF};"
    exit 0
fi

echo "[audit-archive] batch=${BATCH} cutoff=${MONTHS} months operator=${OPERATOR}"
"${PSQL}" -v ON_ERROR_STOP=1 -d "${PGDATABASE}" -At -c "
    SELECT fl_audit_archive(${CUTOFF}, '${BATCH}', '${OPERATOR}');" \
    | sed 's/^/[audit-archive] moved=/'

"${PSQL}" -v ON_ERROR_STOP=1 -d "${PGDATABASE}" -c "
    SELECT batch_id, cutoff_at, rows_moved, operator, created_at
    FROM audit_archive_batch WHERE batch_id = '${BATCH}';"

echo "[audit-archive] 完成；保留期内的审计事件未受影响。"
