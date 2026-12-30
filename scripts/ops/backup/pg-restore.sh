#!/usr/bin/env bash
# 丰麟云枢 PostgreSQL 恢复脚本（用于恢复演练与故障恢复）
#
# 用法：
#   # 恢复到演练库（推荐：不覆盖生产）
#   ./scripts/ops/backup/pg-restore.sh --dir /var/backups/fenglin/20261219T020000Z \
#       --db fl_restore_drill --yes
#
#   # 恢复到指定库（必须显式 --force，且目标库会被删除重建）
#   ./scripts/ops/backup/pg-restore.sh --dir <备份目录> --db fl_fin --force --yes
#
#   # 单库文件
#   ./scripts/ops/backup/pg-restore.sh --file /path/fl_fin.dump --db fl_restore_drill --yes
#
# 安全约束：
#   1) 未指定 --yes 时只做预检，不执行任何写操作；
#   2) 目标库存在时必须 --force；
#   3) 对生产库名 + 非本机 PGHOST 的组合，额外要求 --allow-remote；
#   4) 加密备份需提供 BACKUP_PASSPHRASE_FILE。
#
# 退出码：0 成功；非 0 失败。
set -Eeuo pipefail

BACKUP_PASSPHRASE_FILE="${BACKUP_PASSPHRASE_FILE:-}"
PG_RESTORE="${PG_RESTORE:-pg_restore}"
PSQL="${PSQL:-psql}"
CREATEDB="${CREATEDB:-createdb}"
DROPDB="${DROPDB:-dropdb}"
JOBS="${JOBS:-4}"

SRC_DIR=""
SRC_FILE=""
TARGET_DB=""
FORCE=0
ASSUME_YES=0
ALLOW_REMOTE=0
RESTORE_GLOBALS=0

PROD_DBS="fl_iam fl_tenant fl_audit fl_expense fl_workbench fl_hcm fl_fin fl_eam fl_grc fl_pay fl_oac fl_scm fl_crm fl_pm fl_bi fl_mom fl_ai"

usage() {
    sed -n '2,30p' "$0" | sed 's/^# \{0,1\}//'
    exit "${1:-1}"
}
log()  { printf '[pg-restore] %s\n' "$*"; }
fail() { printf '[pg-restore] ERROR: %s\n' "$*" >&2; }

on_error() { fail "第 ${1} 行执行失败"; exit 1; }
trap 'on_error ${LINENO}' ERR

while [[ $# -gt 0 ]]; do
    case "$1" in
        --dir) SRC_DIR="${2:-}"; shift 2 ;;
        --file) SRC_FILE="${2:-}"; shift 2 ;;
        --db) TARGET_DB="${2:-}"; shift 2 ;;
        --force) FORCE=1; shift ;;
        --yes) ASSUME_YES=1; shift ;;
        --allow-remote) ALLOW_REMOTE=1; shift ;;
        --globals) RESTORE_GLOBALS=1; shift ;;
        -h|--help) usage 0 ;;
        *) fail "未知参数：$1"; usage 1 ;;
    esac
done

[[ -n "${TARGET_DB}" ]] || { fail "必须指定 --db"; usage 1; }
[[ -n "${SRC_DIR}" || -n "${SRC_FILE}" ]] || { fail "必须指定 --dir 或 --file"; usage 1; }

# 1) 定位备份文件
if [[ -n "${SRC_FILE}" ]]; then
    DUMP_FILE="${SRC_FILE}"
else
    [[ -d "${SRC_DIR}" ]] || { fail "目录不存在：${SRC_DIR}"; exit 1; }
    [[ ! -f "${SRC_DIR}/_FAILED" ]] || { fail "该备份带有 _FAILED 标记，拒绝恢复"; exit 1; }
    DUMP_FILE="${SRC_DIR}/${TARGET_DB}.dump"
    if [[ ! -f "${DUMP_FILE}" && -f "${DUMP_FILE}.enc" ]]; then
        DUMP_FILE="${DUMP_FILE}.enc"
    fi
fi
[[ -f "${DUMP_FILE}" ]] || { fail "备份文件不存在：${DUMP_FILE}"; exit 1; }

# 2) 生产库远程恢复护栏
DB_IS_PROD=0
for p in ${PROD_DBS}; do [[ "${TARGET_DB}" == "${p}" ]] && DB_IS_PROD=1; done
if [[ "${DB_IS_PROD}" == "1" ]]; then
    if [[ "${PGHOST:-localhost}" != "localhost" && "${PGHOST}" != "127.0.0.1" && "${ALLOW_REMOTE}" != "1" ]]; then
        fail "目标是生产库且 PGHOST=${PGHOST} 非本机；如确认请追加 --allow-remote"
        exit 1
    fi
    if [[ "${FORCE}" != "1" ]]; then
        fail "恢复到生产库名必须显式 --force（该库将被删除重建）"
        exit 1
    fi
fi

log "源文件：${DUMP_FILE}"
log "目标库：${TARGET_DB} @ ${PGHOST:-localhost}:${PGPORT:-5432}"
log "模式：$([[ ${ASSUME_YES} == 1 ]] && echo 执行 || echo 预检)"

if [[ "${ASSUME_YES}" != "1" ]]; then
    log "预检通过；未指定 --yes，不执行任何写操作。"
    exit 0
fi

# 3) 解密（如需要）
WORK_FILE="${DUMP_FILE}"
TMP_DIR=""
if [[ "${DUMP_FILE}" == *.enc ]]; then
    [[ -r "${BACKUP_PASSPHRASE_FILE}" ]] || { fail "加密备份需要可读的 BACKUP_PASSPHRASE_FILE"; exit 1; }
    TMP_DIR="$(mktemp -d)"
    WORK_FILE="${TMP_DIR}/restore.dump"
    log "解密备份"
    openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 \
        -in "${DUMP_FILE}" -out "${WORK_FILE}" -pass "file:${BACKUP_PASSPHRASE_FILE}"
fi

cleanup() { [[ -n "${TMP_DIR}" ]] && rm -rf "${TMP_DIR}"; }
trap cleanup EXIT

"${PG_RESTORE}" --list "${WORK_FILE}" > /dev/null
log "备份文件结构校验通过"

# 4) 重建目标库
EXISTS="$("${PSQL}" -Atc "select 1 from pg_database where datname = '${TARGET_DB}'" || true)"
if [[ "${EXISTS}" == "1" ]]; then
    [[ "${FORCE}" == "1" ]] || { fail "目标库已存在，追加 --force 才会删除重建"; exit 1; }
    log "删除已存在的目标库"
    "${DROPDB}" --if-exists --force "${TARGET_DB}"
fi
log "创建目标库"
"${CREATEDB}" "${TARGET_DB}"

START_TS="$(date +%s)"
log "执行恢复（jobs=${JOBS}）"
"${PG_RESTORE}" --dbname="${TARGET_DB}" --no-owner --no-privileges \
    --jobs="${JOBS}" --exit-on-error "${WORK_FILE}"
END_TS="$(date +%s)"
ELAPSED=$((END_TS - START_TS))

# 5) 可选恢复全局对象
if [[ "${RESTORE_GLOBALS}" == "1" && -n "${SRC_DIR}" ]]; then
    GLOBALS="${SRC_DIR}/globals.sql"
    [[ -f "${GLOBALS}" ]] || GLOBALS="${SRC_DIR}/globals.sql.enc"
    if [[ -f "${GLOBALS}" ]]; then
        log "恢复全局对象（角色/表空间），已存在的角色会报错但不中断"
        if [[ "${GLOBALS}" == *.enc ]]; then
            openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 \
                -in "${GLOBALS}" -pass "file:${BACKUP_PASSPHRASE_FILE}" \
                | "${PSQL}" -d postgres -v ON_ERROR_STOP=0 >/dev/null || true
        else
            "${PSQL}" -d postgres -v ON_ERROR_STOP=0 -f "${GLOBALS}" >/dev/null || true
        fi
    fi
fi

# 6) 恢复后校验
log "恢复耗时 ${ELAPSED}s（RTO 实测，不含 DNS/流量切换）"
TABLES="$("${PSQL}" -d "${TARGET_DB}" -Atc "select count(*) from information_schema.tables where table_schema='public'")"
SIZE="$("${PSQL}" -d "${TARGET_DB}" -Atc "select pg_size_pretty(pg_database_size('${TARGET_DB}'))")"
log "public 表数量：${TABLES}，库大小：${SIZE}"

"${PSQL}" -d "${TARGET_DB}" -c "ANALYZE;" >/dev/null
log "ANALYZE 完成"

cat <<EOF

恢复完成。建议继续执行：
  1) 关键表行数比对（源库 vs 恢复库），示例：
       psql -d ${TARGET_DB} -c "select 'fin_voucher', count(*) from fin_voucher union all select 'audit_event', count(*) from audit_event;"
  2) 抽样业务查询（登录、列表、报表）验证数据可用；
  3) 记录《恢复演练记录》：备份目录、耗时、校验结果、异常与改进项。
EOF
