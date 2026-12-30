#!/usr/bin/env bash
# 丰麟云枢 PostgreSQL 备份脚本（等保三级：数据备份与恢复）
#
# 功能：
#   1) 导出全局对象（角色/表空间）与各业务库的自定义格式备份；
#   2) 备份列表校验（pg_restore --list）；
#   3) 可选 AES-256 加密（提供 BACKUP_PASSPHRASE_FILE）；
#   4) 生成 SHA256SUMS 与 manifest（库大小、版本、时间）；
#   5) 按保留天数清理本脚本生成的旧目录；
#   6) 可选通过 rclone 复制到异地/对象存储。
#
# 用法：
#   export PGHOST=127.0.0.1 PGPORT=5432 PGUSER=backup
#   export PGPASSWORD='...'                 # 或使用 ~/.pgpass
#   export BACKUP_ROOT=/var/backups/fenglin
#   export BACKUP_PASSPHRASE_FILE=/etc/fenglin/backup.pass
#   ./scripts/ops/backup/pg-backup.sh
#
# 退出码：0 成功；非 0 失败（并写入 _FAILED 标记，便于监控告警）。
set -Eeuo pipefail

BACKUP_ROOT="${BACKUP_ROOT:-/var/backups/fenglin}"
RETENTION_DAYS="${RETENTION_DAYS:-30}"
DATABASES="${DATABASES:-fl_iam fl_tenant fl_audit fl_expense fl_workbench fl_hcm fl_fin fl_eam fl_grc fl_pay fl_oac fl_scm fl_crm fl_pm fl_bi fl_mom fl_ai}"
BACKUP_PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-}"
RCLONE_REMOTE="${RCLONE_REMOTE:-}"
SKIP_GLOBALS="${SKIP_GLOBALS:-0}"
PG_DUMP="${PG_DUMP:-pg_dump}"
PG_DUMPALL="${PG_DUMPALL:-pg_dumpall}"
PG_RESTORE="${PG_RESTORE:-pg_restore}"
PSQL="${PSQL:-psql}"

STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
DEST="${BACKUP_ROOT}/${STAMP}"
LOG_PREFIX="[pg-backup ${STAMP}]"

log()  { printf '%s %s\n' "${LOG_PREFIX}" "$*"; }
fail() { printf '%s ERROR: %s\n' "${LOG_PREFIX}" "$*" >&2; }

on_error() {
    local line="$1"
    fail "第 ${line} 行执行失败，标记本次备份为失败"
    mkdir -p "${DEST}" 2>/dev/null || true
    date -u +%FT%TZ > "${DEST}/_FAILED" 2>/dev/null || true
    exit 1
}
trap 'on_error ${LINENO}' ERR

command -v "${PG_DUMP}" >/dev/null || { fail "未找到 ${PG_DUMP}"; exit 1; }

# 单实例并发保护
if command -v flock >/dev/null 2>&1; then
    mkdir -p "${BACKUP_ROOT}"
    exec 9>"${BACKUP_ROOT}/.pg-backup.lock"
    flock -n 9 || { fail "已有备份任务在运行"; exit 1; }
fi

mkdir -p "${DEST}"
chmod 700 "${BACKUP_ROOT}" "${DEST}"

log "开始备份，目标目录 ${DEST}"

# 1) 全局对象
if [[ "${SKIP_GLOBALS}" != "1" ]]; then
    log "导出全局对象（角色/表空间）"
    "${PG_DUMPALL}" --globals-only --no-role-passwords > "${DEST}/globals.sql"
else
    log "跳过全局对象导出（SKIP_GLOBALS=1）"
fi

# 2) 逐库备份
for db in ${DATABASES}; do
    log "备份数据库 ${db}"
    "${PG_DUMP}" --format=custom --compress=6 --no-owner --no-privileges \
        --dbname="${db}" --file="${DEST}/${db}.dump"
    "${PG_RESTORE}" --list "${DEST}/${db}.dump" > /dev/null
    log "校验通过 ${db}"
done

# 3) 元数据
{
    echo "stamp=${STAMP}"
    echo "host=${PGHOST:-localhost}"
    echo "port=${PGPORT:-5432}"
    echo "databases=${DATABASES}"
    echo "retention_days=${RETENTION_DAYS}"
    "${PSQL}" -d postgres -Atc "select version();" 2>/dev/null || true
    echo "--- database sizes ---"
    # shellcheck disable=SC2086
    "${PSQL}" -d postgres -Atc "select datname || ' ' || pg_size_pretty(pg_database_size(datname)) from pg_database where datname in ($(printf "'%s'," ${DATABASES} | sed 's/,$//')) order by datname;" 2>/dev/null || true
} > "${DEST}/manifest.txt"

# 4) 可选加密（加密后删除明文）
if [[ -n "${BACKUP_PASSPHRASE_FILE}" ]]; then
    [[ -r "${BACKUP_PASSPHRASE_FILE}" ]] || { fail "无法读取口令文件 ${BACKUP_PASSPHRASE_FILE}"; exit 1; }
    log "使用 AES-256-CBC 加密备份文件"
    for f in "${DEST}"/*.dump "${DEST}/globals.sql"; do
        [[ -f "$f" ]] || continue
        openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt \
            -in "$f" -out "${f}.enc" -pass "file:${BACKUP_PASSPHRASE_FILE}"
        rm -f "$f"
    done
fi

# 5) 校验和
( cd "${DEST}" && sha256sum ./* > SHA256SUMS )
log "已生成 SHA256SUMS"

# 6) 异地复制
if [[ -n "${RCLONE_REMOTE}" ]]; then
    command -v rclone >/dev/null || { fail "未找到 rclone"; exit 1; }
    log "复制到异地 ${RCLONE_REMOTE}/${STAMP}"
    rclone copy "${DEST}" "${RCLONE_REMOTE}/${STAMP}" --checksum
fi

# 7) 保留策略（仅清理本脚本命名格式的目录）
log "清理超过 ${RETENTION_DAYS} 天的备份"
find "${BACKUP_ROOT}" -mindepth 1 -maxdepth 1 -type d -name '20*T*Z' \
    -mtime +"${RETENTION_DAYS}" -print -exec rm -rf {} +

log "备份完成：$(du -sh "${DEST}" | cut -f1)"
