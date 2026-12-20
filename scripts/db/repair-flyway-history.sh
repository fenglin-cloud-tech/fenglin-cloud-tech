#!/usr/bin/env bash
# 修正存量库 flyway_schema_history 中的低号段版本，配合《数据库迁移版本规范》使用。
#
# 背景：postgres profile 会同时加载 db/migration 与 db/postgresql，实际版本已到 V100+；
# 若新增脚本仍用低号段（IAM V36 / AI V4 / MOM V6），Flyway 会拒绝启动。
# 本脚本把这三条历史记录改写到重编号后的版本（SQL 内容与 checksum 不变）。
#
# 用法：
#   scripts/db/repair-flyway-history.sh --dry-run
#   scripts/db/repair-flyway-history.sh --yes
#
# 连接参数：FL_DB_HOST / FL_DB_PORT / FL_DB_USER / FL_DB_PASSWORD（或标准 PG* 变量）。
# 依赖：psql。
set -euo pipefail

HOST="${FL_DB_HOST:-localhost}"
PORT="${FL_DB_PORT:-5432}"
USER_NAME="${FL_DB_USER:-${PGUSER:-fenglin}}"
DRY_RUN=false
ASSUME_YES=false

for arg in "$@"; do
  case "$arg" in
    --dry-run) DRY_RUN=true ;;
    --yes|-y) ASSUME_YES=true ;;
    -h|--help)
      grep '^#' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "未知参数：$arg" >&2
      exit 2
      ;;
  esac
done

if ! command -v psql >/dev/null 2>&1; then
  echo "未找到 psql，请先安装 PostgreSQL 客户端" >&2
  exit 1
fi

export PGPASSWORD="${FL_DB_PASSWORD:-${PGPASSWORD:-}}"

if [[ "$DRY_RUN" == false && "$ASSUME_YES" == false ]]; then
  echo "将修改 fl_iam / fl_ai / fl_mom 的 flyway_schema_history。"
  read -r -p "确认执行？输入 yes 继续：" reply
  [[ "$reply" == "yes" ]] || { echo "已取消"; exit 1; }
fi

psql_cmd() {
  local db="$1"
  shift
  psql -h "$HOST" -p "$PORT" -U "$USER_NAME" -d "$db" -v ON_ERROR_STOP=1 -qAt "$@"
}

repair() {
  local db="$1" old_version="$2" new_version="$3" description="$4"
  echo "== ${db}: ${old_version} -> ${new_version} (${description})"

  local has_table
  has_table=$(psql_cmd "$db" -c "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL")
  if [[ "$has_table" != "t" ]]; then
    echo "   跳过：库中不存在 flyway_schema_history（尚未初始化）"
    return 0
  fi

  local target_count
  target_count=$(psql_cmd "$db" -c \
    "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '${new_version}'")
  if [[ "$target_count" != "0" ]]; then
    echo "   跳过：目标版本 ${new_version} 已存在"
    return 0
  fi

  local source_count
  source_count=$(psql_cmd "$db" -c \
    "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '${old_version}'")
  if [[ "$source_count" == "0" ]]; then
    echo "   跳过：未找到版本 ${old_version}"
    return 0
  fi

  if [[ "$DRY_RUN" == true ]]; then
    echo "   [dry-run] 将执行：UPDATE flyway_schema_history SET version='${new_version}',"
    echo "             description='${description}' WHERE version='${old_version}'"
    return 0
  fi

  psql_cmd "$db" -c "UPDATE flyway_schema_history
      SET version = '${new_version}', description = '${description}'
      WHERE version = '${old_version}'" >/dev/null
  echo "   已修正"
  psql_cmd "$db" -c "SELECT installed_rank || ' | ' || version || ' | ' || description
      FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 3" | sed 's/^/   /'
}

repair fl_iam 36 102 "mfa secret ciphertext"
repair fl_ai 4 103 "ai run sequence"
repair fl_mom 6 103 "mom mrp run lock"
# 依赖顺序调整：AI/MOM 的 RLS 原本是 V102，重编号后表结构为 V103，RLS 必须后置到 V104。
# 旧库已执行过 V102，改写历史版本避免重复执行（脚本本身幂等，改写与重跑都安全）。
repair fl_ai 102 104 "ai run sequence rls"
repair fl_mom 102 104 "mom mrp run lock rls"

echo "完成。$([[ "$DRY_RUN" == true ]] && echo '（dry-run，未写入）')"
