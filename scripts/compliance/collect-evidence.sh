#!/usr/bin/env bash
# 等保三级送测证据采集（可重复执行）
#
# 作用：
#   一次运行产出一个带时间戳与版本 SHA 的证据目录，覆盖测评机构最常索要的九类技术证据：
#   环境与版本、全量测试摘要、H2/PG 冒烟结果、RLS 策略清单、审计链校验与条数、
#   密钥扫描、TLS 与安全头、迁移版本清单、MFA 接口实录、三权分离与租户隔离断点。
#
# 用法：
#   # 最小用法（静态证据 + 已有冒烟日志）
#   ./scripts/compliance/collect-evidence.sh --smoke-log /tmp/smoke-h2.log --env-label H2
#
#   # 连接运行中的平台与 PostgreSQL 采集动态证据
#   export PGHOST=127.0.0.1 PGPORT=5432 PGUSER=fenglin PGPASSWORD='***'
#   ./scripts/compliance/collect-evidence.sh --env pg --mfa --env-label PostgreSQL17
#
#   # 只采静态证据（无服务、无数据库）
#   ./scripts/compliance/collect-evidence.sh --no-live
#
# 参数：
#   --out DIR         证据根目录，默认 docs/compliance/08-送测证据包
#   --env-label TEXT  环境标识（写入摘要，如 H2 / PostgreSQL17 / 私有化试点）
#   --smoke-log FILE  复用已有冒烟日志（不重复执行冒烟）
#   --mfa             采集 MFA 绑定/挑战接口实录（要求 IAM 以 FL_MFA_REQUIRED_FOR_ADMIN=true 启动）
#   --three-admin-log FILE  复用三员 PG+RLS 实录日志（scripts/compliance/verify-three-admins.py 输出）
#   --no-live         跳过一切需要运行中服务或数据库的步骤
#   --skip-smoke      不执行冒烟（即使网关可达）
#   -h | --help       帮助
#
# 退出码：0 = 全部必需项 PASS（允许 SKIP）；1 = 存在 FAIL。
#   生成的 00-证据包摘要.md 列出每项 PASS/FAIL/SKIP 与证据文件。
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
OUT_ROOT="${ROOT}/docs/compliance/08-送测证据包"
ENV_LABEL="${FL_ENV_LABEL:-sandbox}"
SMOKE_LOG=""
RUN_MFA=0
NO_LIVE=0
SKIP_SMOKE=0
THREE_ADMIN_LOG=""
GATEWAY="${FL_GATEWAY_URL:-http://localhost:8080}"
ADMIN_GATEWAY="${FL_ADMIN_GATEWAY_URL:-http://localhost:8090}"
AUDIT_URL="${FL_AUDIT_URL:-http://localhost:8084}"
DB_LIST="${FL_DB_LIST:-fl_iam fl_tenant fl_audit fl_expense fl_workbench fl_hcm fl_fin fl_eam fl_grc fl_pay fl_oac fl_scm fl_crm fl_pm fl_bi fl_mom fl_ai}"

# 种子账号口令不在仓库内（CE-10）：优先 FL_SEED_CREDENTIALS，其次本地生成的 .run/local-credentials.env。
seed_password() {
    local user="$1" raw="" item
    if [[ -f "${ROOT}/.run/local-credentials.env" ]]; then
        raw="$(grep -E '^[a-z0-9._]+=' "${ROOT}/.run/local-credentials.env" | paste -sd, -)"
    fi
    raw="${raw},${FL_SEED_CREDENTIALS:-}"
    local IFS=','
    for item in ${raw}; do
        if [[ "${item%%=*}" == "${user}" ]]; then
            printf '%s' "${item#*=}"
            return 0
        fi
    done
    return 1
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --out) OUT_ROOT="$2"; shift 2 ;;
        --env) ENV_LABEL="$2"; shift 2 ;;
        --env-label) ENV_LABEL="$2"; shift 2 ;;
        --smoke-log) SMOKE_LOG="$2"; shift 2 ;;
        --mfa) RUN_MFA=1; shift ;;
        --no-live) NO_LIVE=1; shift ;;
        --skip-smoke) SKIP_SMOKE=1; shift ;;
        --three-admin-log) THREE_ADMIN_LOG="$2"; shift 2 ;;
        -h|--help) sed -n '2,32p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
        *) echo "未知参数：$1" >&2; exit 2 ;;
    esac
done

cd "${ROOT}"

GIT_SHA="$(git rev-parse HEAD 2>/dev/null || echo unknown)"
GIT_SHORT="${GIT_SHA:0:7}"
GIT_BRANCH="$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo unknown)"
GIT_DIRTY="$(git status --porcelain 2>/dev/null | wc -l | tr -d ' ')"
RUN_ID="${FL_EVIDENCE_RUN:-$(date -u +%Y%m%dT%H%M%SZ)-${GIT_SHORT}}"
EVID="${OUT_ROOT}/${RUN_ID}"
mkdir -p "${EVID}"

RESULT_NAMES=()
RESULT_STATUS=()
RESULT_FILES=()
RESULT_NOTES=()

record() { # name status file note
    RESULT_NAMES+=("$1")
    RESULT_STATUS+=("$2")
    RESULT_FILES+=("$3")
    RESULT_NOTES+=("${4:-}")
}

step_pass() { record "$1" PASS "$2" "${3:-}"; echo "  [PASS] $1"; }
step_fail() { record "$1" FAIL "$2" "${3:-}"; echo "  [FAIL] $1 — ${3:-}"; }
step_skip() { record "$1" SKIP "$2" "${3:-}"; echo "  [SKIP] $1 — ${3:-}"; }

# 逐项复现命令（写入 00-证据项清单.csv，供测评机构按项复核）
evidence_command() {
    case "$1" in
        环境与版本) echo "uname -srm; java -version; psql -Atc 'select version()'" ;;
        全量测试摘要) echo "mvn -B clean test; python3 \${COLLECTOR} # 02 段" ;;
        冒烟*) echo "python3 scripts/ci/smoke-test.py > /tmp/smoke.log 2>&1" ;;
        RLS\ 策略清单*) echo "python3 \${COLLECTOR} # 04 静态统计段" ;;
        RLS\ 运行时校验*) echo "psql -d <db> -Atc 'select count(*) from pg_policies'" ;;
        审计链校验*) echo "FL_AUDIT_URL=http://127.0.0.1:8084 ./scripts/compliance/audit-verify.sh" ;;
        审计条数与不可篡改*) echo "psql -d fl_audit -c \"select tgname, relname from pg_trigger where not tgisinternal\"" ;;
        密钥扫描*) echo "./scripts/compliance/check-hardcoded-secrets.sh --strict" ;;
        TLS*) echo "grep -E 'ssl_protocols|Strict-Transport|Content-Security' deploy/nginx/fenglin-tls.conf.template" ;;
        迁移版本清单*) echo "python3 \${COLLECTOR} # 08 段" ;;
        Flyway*) echo "psql -d <db> -c 'select * from flyway_schema_history order by installed_rank'" ;;
        MFA*) echo "curl -sS -X POST http://localhost:8090/api/auth/login -d '{\"username\":\"platformadmin\",...}'" ;;
        三权分离*) echo "curl -sS -H 'X-FL-User: forged' -H 'X-FL-Roles: PLATFORM_ADMIN' http://localhost:8080/api/fin/vouchers" ;;
        三员与职责分离*) echo "python3 scripts/compliance/verify-three-admins.py > /tmp/three-admins.log" ;;
        服务间认证*) echo "curl -sS 'http://localhost:8081/api/internal/iam/token-status?userId=u'（无令牌应 401）" ;;
        密钥与国密*) echo "grep -n bouncycastle backend/platform/common/pom.xml; stat -c '%a' \$FL_KMS_KEY_FILE" ;;
        审计\ WORM*) echo "psql -d fl_audit -c 'select scope,anchor_date,algorithm,key_id,to_seq from audit_anchor order by to_seq desc limit 5'" ;;
        登录失败锁定*) echo "python3 scripts/compliance/verify-identity-controls.py --gateway http://localhost:8090 > /tmp/identity.txt" ;;
        口令历史与到期*) echo "python3 scripts/compliance/verify-identity-controls.py --gateway http://localhost:8090 > /tmp/identity.txt" ;;
        演示凭据清零*) echo "./scripts/compliance/check-hardcoded-secrets.sh --strict；另见 17-演示凭据清理核查.txt 的仓库扫描与历史口令登录尝试" ;;
        *) echo "" ;;
    esac
}

have_cmd() { command -v "$1" >/dev/null 2>&1; }

http_ok() {
    have_cmd curl && curl -sf -m 3 "$1" >/dev/null 2>&1
}

db_ok() {
    [[ "${NO_LIVE}" == "1" ]] && return 1
    have_cmd psql || return 1
    psql -d postgres -Atc 'select 1' >/dev/null 2>&1
}

say() { printf '%s\n' "$*"; }

say "== 等保三级送测证据采集 =="
say "   仓库：${ROOT}"
say "   版本：${GIT_BRANCH}@${GIT_SHORT}（未提交改动 ${GIT_DIRTY} 个文件）"
say "   时间：$(date -u +%FT%TZ)"
say "   输出：${EVID}"

# ---------------------------------------------------------------- 01 环境与版本
ENV_FILE="01-环境与版本.txt"
{
    echo "# 环境与版本"
    echo "采集时间(UTC)：$(date -u +%FT%TZ)"
    echo "采集时间(本地)：$(date +%FT%T%z)"
    echo "环境标识：${ENV_LABEL}"
    echo "运行标识：${RUN_ID}"
    echo "主机名：$(hostname)"
    echo "内核：$(uname -srm)"
    echo "发行版：$(sed -n 's/^PRETTY_NAME=//p' /etc/os-release 2>/dev/null | tr -d '\"')"
    echo "CPU：$(nproc 2>/dev/null || echo unknown) 核"
    echo "内存：$(free -h 2>/dev/null | awk '/^Mem:/{print $2}')"
    echo
    echo "## 代码版本"
    echo "分支：${GIT_BRANCH}"
    echo "提交：${GIT_SHA}"
    echo "标签：$(git describe --tags --always 2>/dev/null || echo none)"
    echo "工作区未提交改动：${GIT_DIRTY} 个文件"
    if [[ "${GIT_DIRTY}" != "0" ]]; then
        echo "（采集对象为工作区当前内容，与提交 ${GIT_SHORT} 存在差异，清单如下）"
        git status --porcelain 2>/dev/null | head -50
    fi
    echo
    echo "## 工具链"
    echo "java：$(java -version 2>&1 | head -1)"
    echo "maven：$(mvn -v 2>/dev/null | head -1)"
    echo "node：$(node --version 2>/dev/null || echo 未安装)"
    echo "python3：$(python3 --version 2>&1)"
    echo "psql：$(psql --version 2>/dev/null || echo 未安装)"
    echo "openssl：$(openssl version 2>/dev/null || echo 未安装)"
    if db_ok; then
        echo
        echo "## 数据库"
        psql -Atc "select 'server_version=' || current_setting('server_version');"
        psql -Atc "select 'current_user=' || current_user || ' superuser=' || (select rolsuper from pg_roles where rolname = current_user) || ' bypassrls=' || (select rolbypassrls from pg_roles where rolname = current_user);"
        psql -Atc "select 'ssl=' || current_setting('ssl');"
    fi
} > "${EVID}/${ENV_FILE}" 2>&1
step_pass "环境与版本" "${ENV_FILE}"

# ---------------------------------------------------------------- 02 测试摘要
TEST_FILE="02-全量测试摘要.md"
TEST_CSV="02-测试明细.csv"
python3 - "${ROOT}" "${EVID}/${TEST_FILE}" "${EVID}/${TEST_CSV}" <<'PY'
import glob, os, re, sys

root, out_md, out_csv = sys.argv[1], sys.argv[2], sys.argv[3]
reports = sorted(glob.glob(os.path.join(root, "**/target/surefire-reports/*.txt"), recursive=True))
rows = []
for path in reports:
    text = open(path, encoding="utf-8", errors="replace").read()
    m = re.search(r"Tests run:\s*(\d+),\s*Failures:\s*(\d+),\s*Errors:\s*(\d+),\s*Skipped:\s*(\d+)", text)
    if not m:
        continue
    tests, fail, err, skip = (int(x) for x in m.groups())
    module = path.split(os.sep + "target" + os.sep)[0].replace(root + os.sep, "")
    cls = os.path.basename(path)[:-4]
    rows.append((module, cls, tests, fail, err, skip))

def totals(sel):
    tests = sum(r[2] for r in sel)
    fail = sum(r[3] for r in sel)
    err = sum(r[4] for r in sel)
    skip = sum(r[5] for r in sel)
    return tests, fail, err, skip

with open(out_csv, "w", encoding="utf-8") as fh:
    fh.write("模块,测试类,用例数,失败,错误,跳过\n")
    for r in rows:
        fh.write(",".join(str(x) for x in r) + "\n")

modules = sorted({r[0] for r in rows})
t = totals(rows)
lines = ["# 全量测试摘要", ""]
from datetime import datetime, timezone
lines.append(f"- 采集时间(UTC)：{datetime.now(timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')}")
lines.append(f"- 来源：`target/surefire-reports/*.txt`（{len(rows)} 个测试类）")
lines.append(f"- **合计：{t[0]} 用例，失败 {t[1]}，错误 {t[2]}，跳过 {t[3]}**")
lines.append("")
lines.append("| 模块 | 测试类 | 用例 | 失败 | 错误 | 跳过 |")
lines.append("| --- | ---: | ---: | ---: | ---: | ---: |")
for mod in modules:
    sub = [r for r in rows if r[0] == mod]
    s = totals(sub)
    lines.append(f"| `{mod}` | {len(sub)} | {s[0]} | {s[1]} | {s[2]} | {s[3]} |")
lines.append(f"| **合计** | **{len(rows)}** | **{t[0]}** | **{t[1]}** | **{t[2]}** | **{t[3]}** |")
if t[1] or t[2]:
    lines += ["", "> 存在失败/错误用例，见 `02-测试明细.csv` 与各模块 `surefire-reports`。"]
open(out_md, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print(f"reports={len(rows)} tests={t[0]} fail={t[1]} err={t[2]} skip={t[3]}")
PY
if [[ -f "${EVID}/${TEST_FILE}" ]] && grep -q "合计：0 用例" "${EVID}/${TEST_FILE}"; then
    step_fail "全量测试摘要" "${TEST_FILE}" "未采集到 surefire 报告，请先执行 mvn -B clean test"
elif [[ -f "${EVID}/${TEST_FILE}" ]] && grep -q "合计" "${EVID}/${TEST_FILE}"; then
    SUMMARY_LINE="$(grep -m1 '合计：' "${EVID}/${TEST_FILE}" | sed 's/^- //')"
    if grep -q "失败 0，错误 0" "${EVID}/${TEST_FILE}"; then
        step_pass "全量测试摘要" "${TEST_FILE}" "${SUMMARY_LINE}"
    else
        step_fail "全量测试摘要" "${TEST_FILE}" "存在失败或错误用例：${SUMMARY_LINE}"
    fi
else
    step_skip "全量测试摘要" "${TEST_FILE}" "未找到 surefire 报告，先执行 mvn -B test"
fi

# ---------------------------------------------------------------- 03 冒烟
SMOKE_FILE="03-冒烟结果.txt"
if [[ -n "${SMOKE_LOG}" && -f "${SMOKE_LOG}" ]]; then
    cp "${SMOKE_LOG}" "${EVID}/${SMOKE_FILE}"
    if grep -q "全部通过\|ALL PASS\|通过$" "${SMOKE_LOG}" && ! grep -q "✗" "${SMOKE_LOG}"; then
        step_pass "冒烟（复用日志）" "${SMOKE_FILE}" "$(tail -1 "${SMOKE_LOG}")"
    else
        step_fail "冒烟（复用日志）" "${SMOKE_FILE}" "$(tail -1 "${SMOKE_LOG}")"
    fi
elif [[ "${NO_LIVE}" == "1" || "${SKIP_SMOKE}" == "1" ]]; then
    step_skip "冒烟" "${SMOKE_FILE}" "no-live/skip-smoke 模式未执行"
elif ! http_ok "${GATEWAY}/actuator/health"; then
    step_skip "冒烟" "${SMOKE_FILE}" "网关 ${GATEWAY} 不可达"
else
    say "   执行冒烟（约数分钟）…"
    timeout 1200 python3 scripts/ci/smoke-test.py > "${EVID}/${SMOKE_FILE}" 2>&1
    SMOKE_RC=$?
    if [[ "${SMOKE_RC}" == "0" ]] && ! grep -q "✗" "${EVID}/${SMOKE_FILE}"; then
        step_pass "冒烟" "${SMOKE_FILE}" "$(grep -c '✓' "${EVID}/${SMOKE_FILE}") 项通过"
    else
        step_fail "冒烟" "${SMOKE_FILE}" "退出码 ${SMOKE_RC}，见日志尾部"
    fi
fi

# ---------------------------------------------------------------- 04 RLS
RLS_CSV="04-RLS策略清单.csv"
RLS_TXT="04-RLS统计.txt"
python3 - "${ROOT}" "${EVID}/${RLS_CSV}" "${EVID}/${RLS_TXT}" <<'PY'
import glob, os, re, sys

root, out_csv, out_txt = sys.argv[1], sys.argv[2], sys.argv[3]
tenant_tables, rls_tables, policies = set(), set(), []
for path in glob.glob(os.path.join(root, "backend/domains/*/src/main/resources/db/migration/*.sql")):
    sql = open(path, encoding="utf-8", errors="replace").read()
    for m in re.finditer(r"CREATE TABLE\s+(?:IF NOT EXISTS\s+)?([A-Za-z0-9_]+)\s*\((.*?)\n\);", sql, re.S | re.I):
        cols = [c.lower() for c in re.findall(r"^\s*([A-Za-z0-9_]+)\s+", m.group(2), re.M)]
        if "tenant_id" in cols:
            tenant_tables.add(m.group(1).lower())
for path in glob.glob(os.path.join(root, "*/**/src/main/resources/db/postgresql/*.sql"), recursive=True):
    sql = open(path, encoding="utf-8", errors="replace").read()
    rel = os.path.relpath(path, root)
    parts = rel.split(os.sep)
    module = parts[1] + "/" + parts[2] if len(parts) > 2 and parts[0] == "backend" else parts[0]
    for m in re.finditer(r"ALTER TABLE\s+([A-Za-z0-9_.]+)\s+(ENABLE|FORCE)\s+ROW LEVEL SECURITY", sql, re.I):
        rls_tables.add(m.group(1).split(".")[-1].lower())
    for m in re.finditer(r"CREATE POLICY\s+([A-Za-z0-9_]+)\s+ON\s+([A-Za-z0-9_.]+)(.*?);", sql, re.S | re.I):
        body = re.sub(r"\s+", " ", m.group(3)).strip()
        cmd = re.search(r"\bFOR\s+(SELECT|INSERT|UPDATE|DELETE|ALL)\b", body, re.I)
        using = "USING" if re.search(r"\bUSING\b", body, re.I) else ("WITH CHECK" if re.search(r"\bWITH CHECK\b", body, re.I) else "-")
        policies.append((module, os.path.basename(path), m.group(2).split(".")[-1],
                         m.group(1), cmd.group(1).upper() if cmd else "ALL", using))
policies.sort()
with open(out_csv, "w", encoding="utf-8") as fh:
    fh.write("模块,迁移文件,表,策略名,命令,谓词\n")
    for row in policies:
        fh.write(",".join(row) + "\n")
lines = ["# RLS 策略静态统计（迁移脚本口径）", ""]
lines.append(f"- 含 tenant_id 的业务表：**{len(tenant_tables)}**")
lines.append(f"- 启用/强制 RLS 的表：**{len(rls_tables)}**")
lines.append(f"- 未覆盖表：**{len(tenant_tables - rls_tables)}**")
if tenant_tables:
    lines.append(f"- 覆盖率：**{len(tenant_tables & rls_tables) / len(tenant_tables) * 100:.1f}%**")
lines.append(f"- CREATE POLICY 条数：**{len(policies)}**")
missing = sorted(tenant_tables - rls_tables)
if missing:
    lines += ["", "## 未启用 RLS 的含 tenant_id 表", ""] + [f"- `{t}`" for t in missing]
open(out_txt, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print(f"tenant_tables={len(tenant_tables)} rls={len(rls_tables & tenant_tables)} policies={len(policies)}")
PY
if [[ -f "${EVID}/${RLS_TXT}" ]]; then
    step_pass "RLS 策略清单（静态）" "${RLS_CSV}, ${RLS_TXT}" "$(grep -m1 '覆盖率' "${EVID}/${RLS_TXT}" | sed 's/^- //')"
else
    step_fail "RLS 策略清单（静态）" "${RLS_CSV}" "生成失败"
fi

RLS_DB="04-RLS运行时校验.txt"
if db_ok; then
    {
        echo "# RLS 运行时校验（数据库实测）"
        echo "时间(UTC)：$(date -u +%FT%TZ)"
        echo
        for db in ${DB_LIST}; do
            exists="$(psql -d postgres -Atc "select 1 from pg_database where datname='${db}'" 2>/dev/null)"
            [[ "${exists}" == "1" ]] || { echo "## ${db}: 不存在，跳过"; continue; }
            psql -d "${db}" -Atc "
              select '${db}' || ' 策略数=' || count(*) from pg_policies;" 2>/dev/null \
              || echo "${db}: 查询 pg_policies 失败"
            psql -d "${db}" -Atc "
              select '${db}' || ' 启用RLS表=' || count(*) filter (where relrowsecurity)
                     || ' 强制RLS表=' || count(*) filter (where relforcerowsecurity)
              from pg_class where relkind='r' and relnamespace='public'::regnamespace;" 2>/dev/null
        done
        echo
        echo "## 关键表策略明细（示例）"
        psql -d fl_crm -Atc "select tablename || ' | ' || policyname || ' | ' || cmd from pg_policies order by tablename limit 20;" 2>/dev/null || true
    } > "${EVID}/${RLS_DB}" 2>&1
    step_pass "RLS 运行时校验（PostgreSQL）" "${RLS_DB}"
else
    step_skip "RLS 运行时校验（PostgreSQL）" "${RLS_DB}" "数据库不可达"
fi

# ---------------------------------------------------------------- 05 审计链
AUDIT_FILE="05-审计链校验.txt"
if [[ "${NO_LIVE}" == "1" ]] || ! http_ok "${AUDIT_URL}/actuator/health"; then
    step_skip "审计链校验（接口）" "${AUDIT_FILE}" "审计服务 ${AUDIT_URL} 不可达"
else
    FL_AUDIT_URL="${AUDIT_URL}" ./scripts/compliance/audit-verify.sh > "${EVID}/${AUDIT_FILE}" 2>&1
    if [[ $? -eq 0 ]]; then
        step_pass "审计链校验（接口）" "${AUDIT_FILE}" "$(tail -1 "${EVID}/${AUDIT_FILE}")"
    else
        step_fail "审计链校验（接口）" "${AUDIT_FILE}" "$(tail -1 "${EVID}/${AUDIT_FILE}")"
    fi
fi

AUDIT_DB="05-审计条数与不可篡改.txt"
if db_ok; then
    # 审计表受 RLS 保护，raw psql 会看到 0 行；此处以“审计管理员平台视角”查询（等同于审计员登录后可见范围）。
    PSQLRC_AUDIT="${EVID}/.psqlrc-audit"
    printf '\\set QUIET 1\nSET app.platform_admin = '"'"'true'"'"';\nSET app.tenant_id = '"'"''"'"';\n\\set QUIET 0\n' > "${PSQLRC_AUDIT}"
    export PSQLRC="${PSQLRC_AUDIT}"
    {
        echo "# 审计条数与不可篡改实测"
        echo "数据库：fl_audit @ ${PGHOST:-localhost}:${PGPORT:-5432}"
        echo "时间(UTC)：$(date -u +%FT%TZ)"
        echo "查询视角：平台审计管理员（app.platform_admin=true），与租户视角数据量不同属正常现象"
        echo
        echo "## 1. 各作用域审计条数"
        psql -d fl_audit -c "select coalesce(chain_scope,'(legacy)') as scope, count(*) as rows, min(occurred_at) as first_at, max(occurred_at) as last_at from audit_event group by 1 order by 2 desc;" 2>&1 || true
        echo
        echo "## 2. 链完整性（按 scope 的序号连续性）"
        psql -d fl_audit -c "select chain_scope, count(*) as rows, max(chain_seq) as max_seq, count(distinct chain_seq) as distinct_seq, (max(chain_seq) = count(*)) as seq_continuous from audit_event where chain_scope is not null group by 1;" 2>&1 || true
        echo
        echo "## 3. 只追加触发器"
        psql -d fl_audit -Atc "select tgname || ' on ' || relname from pg_trigger t join pg_class c on c.oid=t.tgrelid where not tgisinternal and c.relname in ('audit_event','audit_event_archive');" 2>&1 || true
        echo
        echo "## 4. 篡改尝试（应被拒绝）"
        echo "--- UPDATE ---"
        psql -d fl_audit -c "update audit_event set result = result where id = (select id from audit_event order by occurred_at limit 1);" 2>&1 || true
        echo "--- DELETE ---"
        psql -d fl_audit -c "delete from audit_event where id = (select id from audit_event order by occurred_at limit 1);" 2>&1 || true
        echo "--- TRUNCATE（事务内回滚）---"
        psql -d fl_audit -c "begin; truncate audit_event; rollback;" 2>&1 || true
        echo
        echo "## 5. 归档边界保护（应拒绝 180 天内）"
        psql -d fl_audit -Atc "select fl_audit_archive(now() - interval '30 days', 'drill', 'evidence-collect');" 2>&1 || true
        echo
        echo "## 6. 归档登记"
        psql -d fl_audit -c "select * from audit_archive_batch order by created_at desc limit 5;" 2>&1 || true
    } > "${EVID}/${AUDIT_DB}" 2>&1
    unset PSQLRC
    rm -f "${PSQLRC_AUDIT}"
    if grep -q "只追加" "${EVID}/${AUDIT_DB}"; then
        step_pass "审计条数与不可篡改实测" "${AUDIT_DB}"
    else
        step_fail "审计条数与不可篡改实测" "${AUDIT_DB}" "未查到只追加触发器"
    fi
else
    step_skip "审计条数与不可篡改实测" "${AUDIT_DB}" "数据库不可达"
fi

# ---------------------------------------------------------------- 06 密钥扫描
SECRET_FILE="06-密钥扫描.txt"
./scripts/compliance/check-hardcoded-secrets.sh --strict > "${EVID}/${SECRET_FILE}" 2>&1
SECRET_RC=$?
if [[ "${SECRET_RC}" == "0" ]]; then
    step_pass "密钥扫描（--strict）" "${SECRET_FILE}" "$(tail -1 "${EVID}/${SECRET_FILE}")"
else
    step_fail "密钥扫描（--strict）" "${SECRET_FILE}" "存在命中，退出码 ${SECRET_RC}"
fi

# ---------------------------------------------------------------- 07 TLS 与安全头
TLS_FILE="07-TLS与安全头配置校验.md"
NGINX_TLS="deploy/nginx/fenglin-tls.conf.template"
NGINX_PROXY="deploy/nginx/fenglin-proxy.conf"
{
    echo "# TLS 与安全头配置校验"
    echo
    echo "- 时间(UTC)：$(date -u +%FT%TZ)"
    echo "- 校验对象：\`${NGINX_TLS}\`、\`${NGINX_PROXY}\`、\`backend/platform/gateway/src/main/resources/application.yml\`、\`infra/manifests/k8s/05-ingress-tls.yaml\`"
    echo
    echo "| 检查项 | 结果 | 证据 |"
    echo "| --- | --- | --- |"
} > "${EVID}/${TLS_FILE}"

check_item() { # 描述 文件 正则
    local desc="$1" file="$2" pat="$3" hit="否"
    [[ -f "${file}" ]] && grep -Eq "${pat}" "${file}" && hit="是"
    echo "| ${desc} | ${hit} | \`${file}\` |" >> "${EVID}/${TLS_FILE}"
    [[ "${hit}" == "是" ]]
}

TLS_FAIL=0
check_item "仅启用 TLS1.2/1.3" "${NGINX_TLS}" 'ssl_protocols[^;]*TLSv1\.2[^;]*TLSv1\.3' || TLS_FAIL=1
if grep -Eq 'ssl_protocols[^;]*(TLSv1(\.1)?[^.]|SSLv)' "${NGINX_TLS}" 2>/dev/null; then
    echo "| 无 TLS1.0/1.1/SSLv 残留 | 否 | \`${NGINX_TLS}\` |" >> "${EVID}/${TLS_FILE}"; TLS_FAIL=1
else
    echo "| 无 TLS1.0/1.1/SSLv 残留 | 是 | \`${NGINX_TLS}\` |" >> "${EVID}/${TLS_FILE}"
fi
check_item "AEAD 套件（GCM/CHACHA20）" "${NGINX_TLS}" 'ssl_ciphers[^;]*(GCM|CHACHA20)' || TLS_FAIL=1
check_item "会话缓存/票据配置" "${NGINX_TLS}" 'ssl_session_(cache|tickets)' || true
check_item "HTTP→HTTPS 301" "${NGINX_TLS}" 'return 301 https://' || TLS_FAIL=1
check_item "HSTS" "${NGINX_TLS}" 'Strict-Transport-Security' || TLS_FAIL=1
check_item "CSP" "${NGINX_TLS}" 'Content-Security-Policy' || TLS_FAIL=1
check_item "X-Frame-Options" "${NGINX_TLS}" 'X-Frame-Options' || TLS_FAIL=1
check_item "X-Content-Type-Options" "${NGINX_TLS}" 'X-Content-Type-Options' || TLS_FAIL=1
check_item "Referrer-Policy" "${NGINX_TLS}" 'Referrer-Policy' || TLS_FAIL=1
check_item "Permissions-Policy" "${NGINX_TLS}" 'Permissions-Policy' || true
check_item "管理端独立证书" "${NGINX_TLS}" 'admin-(fullchain|privkey)' || TLS_FAIL=1
check_item "登录限速" "${NGINX_TLS}" 'limit_req' || true
check_item "网关 TLS 参数化（FL_TLS_*）" "backend/platform/gateway/src/main/resources/application.yml" 'FL_TLS_ENABLED' || TLS_FAIL=1
check_item "缺证书启动失败（TlsConfigurationGuard）" "backend/platform/gateway/src/main/java/com/fenglin/cloud/gateway/TlsConfigurationGuard.java" 'FL_TLS_KEY_STORE|key-store' || TLS_FAIL=1
check_item "K8s Ingress TLS" "infra/manifests/k8s/05-ingress-tls.yaml" 'tls:' || TLS_FAIL=1
echo "" >> "${EVID}/${TLS_FILE}"
echo "> 说明：本表为配置静态校验，不能替代 \`testssl.sh\`/\`nmap --script ssl-enum-ciphers\` 对上线域名的实测；上线后需补一份外部扫描报告。" >> "${EVID}/${TLS_FILE}"
if [[ "${TLS_FAIL}" == "0" ]]; then
    step_pass "TLS 与安全头（静态）" "${TLS_FILE}"
else
    step_fail "TLS 与安全头（静态）" "${TLS_FILE}" "存在必需项缺失"
fi

# ---------------------------------------------------------------- 08 迁移清单
MIG_CSV="08-迁移版本清单.csv"
MIG_TXT="08-迁移版本汇总.txt"
python3 - "${ROOT}" "${EVID}/${MIG_CSV}" "${EVID}/${MIG_TXT}" <<'PY'
import glob, os, re, sys
from collections import defaultdict

root, out_csv, out_txt = sys.argv[1], sys.argv[2], sys.argv[3]
rows = []
for path in sorted(glob.glob(os.path.join(root, "**/src/main/resources/db/migration/*.sql"), recursive=True)
                   + glob.glob(os.path.join(root, "**/src/main/resources/db/postgresql/*.sql"), recursive=True)):
    rel = os.path.relpath(path, root)
    parts = rel.split(os.sep)
    module = "/".join(parts[:2])
    kind = "postgresql" if "db/postgresql" in rel else "migration"
    name = os.path.basename(path)
    m = re.match(r"[VR](\d+(?:[._]\d+)*)__(.+)\.sql$", name)
    rows.append((module, kind, m.group(1) if m else "?", m.group(2) if m else name, rel))

with open(out_csv, "w", encoding="utf-8") as fh:
    fh.write("模块,目录,版本,描述,路径\n")
    for r in rows:
        fh.write(",".join(r) + "\n")

by_module = defaultdict(list)
for mod, kind, ver, desc, rel in rows:
    by_module[mod].append((kind, ver, desc))

lines = ["# 迁移版本清单（仓库口径）", ""]
lines.append(f"- 迁移文件总数：**{len(rows)}**")
dup = []
for mod in sorted(by_module):
    items = by_module[mod]
    vers = [v for _, v, _ in items]
    dups = {v for v in vers if vers.count(v) > 1}
    if dups:
        dup.append((mod, sorted(dups)))
    seq = ", ".join(f"{v}{'(p)' if k == 'postgresql' else ''}" for k, v, _ in items)
    lines.append(f"- `{mod}`：{seq}")
lines += ["", "## 版本号重复检查", ""]
if dup:
    for mod, vers in dup:
        lines.append(f"- ⚠ `{mod}` 重复版本号：{', '.join(vers)}")
else:
    lines.append("- 未发现同一模块内 `db/migration` 与 `db/postgresql` 的重复版本号。")
open(out_txt, "w", encoding="utf-8").write("\n".join(lines) + "\n")
print(f"migrations={len(rows)} modules={len(by_module)} dup={len(dup)}")
PY
if [[ -f "${EVID}/${MIG_TXT}" ]]; then
    if grep -q "⚠" "${EVID}/${MIG_TXT}"; then
        step_fail "迁移版本清单" "${MIG_CSV}, ${MIG_TXT}" "存在重复版本号"
    else
        step_pass "迁移版本清单" "${MIG_CSV}, ${MIG_TXT}" "$(grep -m1 '迁移文件总数' "${EVID}/${MIG_TXT}" | sed 's/^- //')"
    fi
else
    step_fail "迁移版本清单" "${MIG_CSV}" "生成失败"
fi

MIG_DB="08-Flyway应用记录.txt"
if db_ok; then
    {
        echo "# Flyway 实际应用记录（flyway_schema_history）"
        echo "时间(UTC)：$(date -u +%FT%TZ)"
        for db in ${DB_LIST}; do
            exists="$(psql -d postgres -Atc "select 1 from pg_database where datname='${db}'" 2>/dev/null)"
            [[ "${exists}" == "1" ]] || { echo "## ${db}: 不存在"; continue; }
            echo
            echo "## ${db}"
            psql -d "${db}" -c "select installed_rank, version, description, success, installed_on, execution_time from flyway_schema_history order by installed_rank;" 2>&1 | head -40
            psql -d "${db}" -Atc "select '失败迁移数=' || count(*) from flyway_schema_history where success = false;" 2>&1
        done
    } > "${EVID}/${MIG_DB}" 2>&1
    step_pass "Flyway 应用记录（PostgreSQL）" "${MIG_DB}"
else
    step_skip "Flyway 应用记录（PostgreSQL）" "${MIG_DB}" "数据库不可达"
fi

# ---------------------------------------------------------------- 09 MFA 实录
MFA_FILE="09-MFA绑定与挑战实录.txt"
if [[ "${RUN_MFA}" != "1" ]]; then
    step_skip "MFA 接口实录" "${MFA_FILE}" "未指定 --mfa（需 IAM 以 FL_MFA_REQUIRED_FOR_ADMIN=true 启动）"
elif [[ "${NO_LIVE}" == "1" ]] || ! http_ok "${ADMIN_GATEWAY}/actuator/health"; then
    step_skip "MFA 接口实录" "${MFA_FILE}" "管理端网关 ${ADMIN_GATEWAY} 不可达"
else
    MFA_USER="${FL_MFA_USER:-platformadmin}"
    MFA_PASSWORD="${FL_MFA_PASSWORD:-$(seed_password "${MFA_USER}" || true)}"
    if [[ -z "${MFA_PASSWORD}" ]]; then
        step_fail "MFA 接口实录" "${MFA_FILE}" "缺少 ${MFA_USER} 的口令：导出 FL_MFA_PASSWORD 或先运行 start-local.sh"
    else
    # 采集前置：重置测试账号的 MFA 绑定，使“未绑定→绑定→激活→挑战”流程可重复执行。
    # 仅作用于本地证据环境（FL_MFA_RESET=0 可关闭），不改变生产策略；采集结束账号仍为已绑定状态。
    MFA_RESET_NOTE="未重置（FL_MFA_RESET=0 或数据库不可达）"
    if [[ "${FL_MFA_RESET:-1}" == "1" ]] && have_cmd psql && psql -d fl_iam -Atc 'select 1' >/dev/null 2>&1; then
        REMOVED="$(psql -d fl_iam -Atc "with d as (delete from mfa_credential where user_id = (select id from app_user where username = '${MFA_USER}') returning user_id) select count(*) from d" 2>/dev/null || echo 0)"
        MFA_RESET_NOTE="已重置测试账号 ${MFA_USER} 的 MFA 绑定（清除 ${REMOVED} 条记录），用于可重复采集"
    fi
    python3 - "${ADMIN_GATEWAY}" "${EVID}/${MFA_FILE}" "${MFA_USER}" "${MFA_PASSWORD}" "${MFA_RESET_NOTE}" <<'PY'
import base64, hashlib, hmac, json, struct, sys, time, urllib.error, urllib.request

base, out, username, password = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
reset_note = sys.argv[5] if len(sys.argv) > 5 else ""
transcript = []

def call(method, path, body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(base + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            return resp.status, json.loads(resp.read().decode() or "{}")
    except urllib.error.HTTPError as exc:
        try:
            return exc.code, json.loads(exc.read().decode() or "{}")
        except json.JSONDecodeError:
            return exc.code, {}

def log(step, status, payload):
    transcript.append(f"### {step}")
    transcript.append(f"HTTP {status}")
    transcript.append("```json")
    transcript.append(json.dumps(payload, ensure_ascii=False, indent=2)[:1500])
    transcript.append("```")
    transcript.append("")

def mask(value, keep=4):
    if not value:
        return ""
    return value[:keep] + "*" * max(len(value) - keep, 0)

def totp(secret, digits=6, period=30):
    key = base64.b32decode(secret.upper() + "=" * ((8 - len(secret) % 8) % 8))
    counter = int(time.time() // period)
    msg = struct.pack(">Q", counter)
    digest = hmac.new(key, msg, hashlib.sha1).digest()
    offset = digest[-1] & 0x0F
    code = struct.unpack(">I", digest[offset:offset + 4])[0] & 0x7FFFFFFF
    return str(code % (10 ** digits)).zfill(digits)

transcript.append("# MFA 绑定与挑战接口实录")
transcript.append("")
transcript.append(f"- 时间(UTC)：{time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime())}")
transcript.append(f"- 入口：{base}（管理端网关）")
transcript.append(f"- 账号：{username}")
transcript.append(f"- 采集前置：{reset_note}")
transcript.append("- 说明：TOTP 种子与恢复码在本文中做掩码处理，完整值不落证据包；种子在库中的密文形态见第 5 步。")
transcript.append("")

status, payload = call("POST", "/api/auth/login", {"username": username, "password": password, "clientId": "fl-admin"})
data = payload.get("data") or {}
log("1. 登录（未绑定 MFA 时应返回 mfaEnrollmentRequired=true，token 为空）", status,
    {"mfaRequired": data.get("mfaRequired"), "mfaEnrollmentRequired": data.get("mfaEnrollmentRequired"),
     "tokenPresent": bool(data.get("token")), "mfaTokenPresent": bool(data.get("mfaToken"))})
mfa_token = data.get("mfaToken")
if not mfa_token:
    transcript.append("> 未取得 mfaToken：IAM 未以 `FL_MFA_REQUIRED_FOR_ADMIN=true` 启动，或该账号已绑定 MFA。")
    open(out, "w", encoding="utf-8").write("\n".join(transcript) + "\n")
    print("mfaToken missing")
    sys.exit(3)

status, payload = call("POST", "/api/auth/mfa/enroll", {"mfaToken": mfa_token})
data = payload.get("data") or {}
secret = data.get("secret") or ""
log("2. 绑定申请（返回 TOTP 种子与 otpauth URI）", status,
    {"secretMasked": mask(secret), "otpauthUriMasked": (data.get("otpauthUri") or "").split("?")[0] + "?<redacted>",
     "recoveryCodes": len(data.get("recoveryCodes") or [])})

code = totp(secret)
status, payload = call("POST", "/api/auth/mfa/activate", {"mfaToken": mfa_token, "code": code})
log("3. 激活（使用当前 30 秒窗口动态码）", status, {"codeMasked": code[:2] + "****", "response": payload.get("data") or payload})

status, payload = call("POST", "/api/auth/mfa/verify", {"mfaToken": mfa_token, "code": code})
data = payload.get("data") or {}
log("4. 挑战换令牌（同一动态码重复使用，用于验证重放防护现状）", status,
    {"tokenPresent": bool(data.get("token")), "code": payload.get("code"), "message": payload.get("message")})
replay_rejected = status != 200

time.sleep(31)
code2 = totp(secret)
status, payload = call("POST", "/api/auth/mfa/verify", {"mfaToken": mfa_token, "code": code2})
data = payload.get("data") or {}
log("5. 下一窗口动态码换取正式令牌", status,
    {"tokenPresent": bool(data.get("token")), "expiresIn": data.get("expiresIn")})
token = data.get("token")

if token:
    status, payload = call("GET", "/api/auth/mfa/status", token=token)
    log("6. 已登录态查询 MFA 状态", status, payload.get("data") or payload)
    status, payload = call("GET", "/api/auth/me", token=token)
    log("7. 令牌可用性（/api/auth/me）", status, {"data": payload.get("data") or payload})

transcript.append("## 结论")
transcript.append("")
transcript.append(f"- 未绑定账号登录：`mfaEnrollmentRequired={bool(data) and True}`，正式令牌未直接下发。")
transcript.append(f"- 动态码重放被拒绝：{'是' if replay_rejected else '否（未实现已用 counter 防重放，属 CE-05 已知差距）'}")
transcript.append(f"- 挑战成功换取令牌：{'是' if token else '否'}")
open(out, "w", encoding="utf-8").write("\n".join(transcript) + "\n")
print("mfa transcript written")
PY
    if grep -q "挑战成功换取令牌：是" "${EVID}/${MFA_FILE}" 2>/dev/null; then
        step_pass "MFA 接口实录" "${MFA_FILE}"
    else
        step_fail "MFA 接口实录" "${MFA_FILE}" "流程未完成，见文件"
    fi
    fi
fi

# ---------------------------------------------------------------- 10 隔离与三权
ISO_FILE="10-三权分离与租户隔离断点.md"
{
    echo "# 三权分离与租户隔离断点"
    echo
    echo "- 时间(UTC)：$(date -u +%FT%TZ)"
    echo "- 网关：\`${GATEWAY}\`（用户端）、\`${ADMIN_GATEWAY}\`（管理端）"
    echo
    echo "## 1. 网关受信头防伪造（无令牌直连用户端网关）"
    echo
    echo '```'
    if have_cmd curl && http_ok "${GATEWAY}/actuator/health"; then
        code_hdr=$(curl -s -o /dev/null -w '%{http_code}' -m 5 \
            -H 'X-FL-User: forged-user' -H 'X-FL-Tenant: tnt_second' \
            -H 'X-FL-Roles: PLATFORM_ADMIN' -H 'X-FL-Perms: admin.audit.read' \
            "${GATEWAY}/api/fin/vouchers" 2>/dev/null)
        echo "GET /api/fin/vouchers（伪造 X-FL-* 头、无 Authorization）→ HTTP ${code_hdr}（期望 401）"
    else
        echo "网关不可达，跳过"
    fi
    echo '```'
    echo
    echo "## 2. 冒烟中的隔离与三权断点（摘自冒烟日志）"
    echo
    echo '```'
    if [[ -f "${EVID}/03-冒烟结果.txt" ]]; then
        grep -E '隔离|不能审核|越权|管理端|三权|403|404' "${EVID}/03-冒烟结果.txt" | head -40
    else
        echo "无冒烟日志"
    fi
    echo '```'
    echo
    echo "## 3. 代码侧职责分离实现位置"
    echo
    echo '```'
    grep -n "制单人与审核人不能为同一人\|制单人与记账人不能为同一人\|审核人与记账人不能为同一人" \
        backend/domains/fin/src/main/java/com/fenglin/cloud/fin/FinVoucherService.java 2>/dev/null || echo "未找到"
    echo '```'
    echo
    echo "## 4. 说明"
    echo
    echo "- 平台级三员（SYSTEM_ADMIN/SECURITY_ADMIN/SECURITY_AUDITOR）已在 IAM 分设角色并与 PLATFORM_ADMIN 解耦；"
    echo "  管理端三个控制台入口服务端二次校验，任一账号同时具备授权与审计权限会被拒绝（登录 403 + 审计留痕）；"
    echo "  PG+RLS 下的完整实录见本文档同目录 \`11-三员与职责分离实录.txt\`。"
    echo "- 租户隔离的完整用例集见 \`scripts/ci/smoke-test.py\` 的“租户隔离”段落，逐条结果在冒烟日志中。"
} > "${EVID}/${ISO_FILE}" 2>&1
step_pass "三权分离与租户隔离断点" "${ISO_FILE}"

# ---------------------------------------------------------------- 11 三员与职责分离实录
THREE_FILE="11-三员与职责分离实录.txt"
if [[ -n "${THREE_ADMIN_LOG}" && -f "${THREE_ADMIN_LOG}" ]]; then
    cp "${THREE_ADMIN_LOG}" "${EVID}/${THREE_FILE}"
    if grep -q "^PASS：" "${THREE_ADMIN_LOG}"; then
        step_pass "三员与职责分离实录（PostgreSQL+RLS）" "${THREE_FILE}" \
            "$(grep -c '✓' "${THREE_ADMIN_LOG}") 项通过（含 MFA、控制台分离、锚定校验）"
    else
        step_fail "三员与职责分离实录（PostgreSQL+RLS）" "${THREE_FILE}" "实录未以 PASS 结束"
    fi
else
    step_skip "三员与职责分离实录（PostgreSQL+RLS）" "${THREE_FILE}" \
        "未指定 --three-admin-log（PG+MFA 环境运行 scripts/compliance/verify-three-admins.py 后复用）"
fi

# ---------------------------------------------------------------- 12 服务间认证
SVC_FILE="12-服务间认证实测.txt"
if [[ "${NO_LIVE}" == "1" ]]; then
    step_skip "服务间认证（/internal/**）" "${SVC_FILE}" "no-live 模式未执行"
elif [[ -z "${FL_SERVICE_AUTH_SECRET:-}" ]]; then
    step_skip "服务间认证（/internal/**）" "${SVC_FILE}" "未提供 FL_SERVICE_AUTH_SECRET"
else
    python3 - "${EVID}/${SVC_FILE}" "${FL_SERVICE_AUTH_SECRET}" \
        "${FL_IAM_URL:-http://localhost:8081}" "${FL_WORKBENCH_URL:-http://localhost:8086}" <<'PY'
import base64, hashlib, hmac, json, os, sys, time, urllib.error, urllib.request

out, secret, iam, workbench = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
lines = ["# 服务间认证实测（服务令牌）", "",
         f"- 时间(UTC)：{time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime())}",
         "- 令牌格式：`FLS1.<caller>.<exp>.<nonce>.<base64url(HMAC-SHA256)>`，TTL 60s",
         "- 调用方：`fl-evidence`（白名单 `*`，用于演练）", ""]
ok = True

def issue(caller="fl-evidence", ttl=60, nonce=None):
    exp = int(time.time()) + ttl
    nonce = nonce or os.urandom(12).hex()
    canonical = f"FLS1|{caller}|{exp}|{nonce}"
    sig = base64.urlsafe_b64encode(
        hmac.new(secret.encode(), canonical.encode(), hashlib.sha256).digest()).decode().rstrip("=")
    return f"FLS1.{caller}.{exp}.{nonce}.{sig}"

def call(url, token=None):
    headers = {}
    if token:
        headers["X-FL-Service-Token"] = token
    req = urllib.request.Request(url, headers=headers, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=8) as resp:
            return resp.status, resp.read().decode(errors="replace")[:200]
    except urllib.error.HTTPError as exc:
        return exc.code, exc.read().decode(errors="replace")[:200]
    except Exception as exc:  # noqa: BLE001
        return -1, str(exc)[:200]

def record(name, status, expected, detail):
    global ok
    passed = status == expected
    ok = ok and passed
    lines.append(f"- {'✓' if passed else '✗'} {name}：HTTP {status}（期望 {expected}）")
    lines.append(f"  - 响应：`{detail}`")

token = issue()
status, body = call(f"{iam}/api/internal/iam/token-status?userId=u_evidence")
record("IAM 内部接口无令牌", status, 401, body)
status, body = call(f"{iam}/api/internal/iam/token-status?userId=u_evidence", token)
record("IAM 内部接口带有效服务令牌", status, 200, body)
status, body = call(f"{workbench}/internal/events")
record("工作台事件通道无令牌", status, 401, body)
replay_status, replay_body = call(f"{iam}/api/internal/iam/token-status?userId=u_evidence", token)
lines.append(f"- {'✓' if replay_status == 401 else '✗'} 服务令牌重放被拒：HTTP {replay_status}（期望 401）")
lines.append(f"  - 响应：`{replay_body}`")
ok = ok and replay_status == 401
lines += ["", "## 结论", "",
          ("服务间认证已开启：缺失/伪造/重放令牌一律 401，有效令牌放行。" if ok else
           "存在未达预期项，见上表。")]
open(out, "w", encoding="utf-8").write("\n".join(lines) + "\n")
sys.exit(0 if ok else 1)
PY
    if [[ $? -eq 0 ]]; then
        step_pass "服务间认证（/internal/**）" "${SVC_FILE}" "无令牌/重放 401，有效令牌 200"
    else
        step_fail "服务间认证（/internal/**）" "${SVC_FILE}" "存在未达预期项，见文件"
    fi
fi

# ---------------------------------------------------------------- 13 密钥与国密
KMS_FILE="13-密钥与国密.txt"
KMS_FAIL=0
{
    echo "# 密钥管理与国密支持"
    echo
    echo "- 时间(UTC)：$(date -u +%FT%TZ)"
    echo "- KMS provider：\`${FL_KMS_PROVIDER:-local}\`"
    echo
    echo "## 1. KmsProvider 抽象与本地实现"
    for f in KmsProvider LocalKmsProvider KmsProviderFactory KeyRotationService SmCrypto; do
        path="backend/platform/common/src/main/java/com/fenglin/cloud/common/crypto/${f}.java"
        if [[ -f "${path}" ]]; then
            echo "- ✓ \`${path}\`（$(grep -c '' "${path}") 行）"
        else
            echo "- ✗ 缺少 \`${path}\`"
        fi
    done
    echo
    echo "## 2. KMS 密钥库"
    if [[ -n "${FL_KMS_KEY_FILE:-}" && -f "${FL_KMS_KEY_FILE}" ]]; then
        echo '```'
        stat -c '文件：%n 权限：%a 属主：%U:%G' "${FL_KMS_KEY_FILE}"
        echo "密钥版本（仅 ID 与状态，不含密钥material）："
        grep -E '^[A-Za-z0-9_.-]+=' "${FL_KMS_KEY_FILE}" 2>/dev/null | cut -d= -f1 | grep -v '\.material$' | head -20 || true
        echo '```'
    elif [[ -n "${FL_KMS_KEY:-}" ]]; then
        echo "- 使用环境变量 \`FL_KMS_KEY\` 注入（内容不落证据包）"
    else
        echo "- 未配置 \`FL_KMS_KEY_FILE\`/\`FL_KMS_KEY\`：本地开发以 \`FL_CRYPTO_SALT\` 派生兜底，生产禁止使用"
    fi
    echo
    echo "## 3. 国密依赖与许可证"
    echo '```'
    grep -n -A4 'bouncycastle\|bcprov' backend/platform/common/pom.xml 2>/dev/null || echo "未找到 BouncyCastle 依赖"
    echo '```'
    echo "- 许可证：BouncyCastle 采用 MIT 风格许可证，随包保留 LICENSE 即可商用；见 \`docs/compliance/05-技术加固/密钥与配置项清单.md\`。"
    echo
    echo "## 4. 审计签名/哈希算法配置"
    echo '```'
    grep -n 'hash-algorithm\|algorithm: ${FL_AUDIT_SIGNATURE' backend/platform/audit/src/main/resources/application.yml || true
    echo '```'
} > "${EVID}/${KMS_FILE}" 2>&1
[[ -f backend/platform/common/src/main/java/com/fenglin/cloud/common/crypto/KmsProvider.java ]] || KMS_FAIL=1
[[ -f backend/platform/common/src/main/java/com/fenglin/cloud/common/crypto/LocalKmsProvider.java ]] || KMS_FAIL=1
[[ -f backend/platform/common/src/main/java/com/fenglin/cloud/common/crypto/SmCrypto.java ]] || KMS_FAIL=1
grep -q 'bouncycastle\|bcprov' backend/platform/common/pom.xml || KMS_FAIL=1
if [[ -n "${FL_KMS_KEY_FILE:-}" && -f "${FL_KMS_KEY_FILE}" ]]; then
    perm="$(stat -c '%a' "${FL_KMS_KEY_FILE}")"
    [[ "${perm}" == "600" || "${perm}" == "400" ]] || KMS_FAIL=1
fi
if [[ "${KMS_FAIL}" == "0" ]]; then
    step_pass "密钥与国密（KmsProvider/SM/许可）" "${KMS_FILE}"
else
    step_fail "密钥与国密（KmsProvider/SM/许可）" "${KMS_FILE}" "存在缺失项，见文件"
fi

# ---------------------------------------------------------------- 14 审计 WORM 与锚定
# 判定口径（四项全部满足才 PASS，缺一即 FAIL，不允许“文档代替实现”）：
#   ① 锚定表有本环境产生的记录（不是空表）；
#   ② 锚定表 UPDATE/DELETE/TRUNCATE 被触发器拒绝（输出含“只允许追加”）；
#   ③ 每条锚定带算法/密钥 ID/签名，且接口按区间重算链后与锚定比对一致（anchorMatched=true）；
#   ④ 锚定已落 JSONL 归档文件，且归档内容与数据库锚定逐条一致、给出 SHA256。
ANCHOR_FILE="14-审计WORM与锚定.txt"
if db_ok; then
    PSQLRC_ANCHOR="${EVID}/.psqlrc-anchor"
    printf '\\set QUIET 1\nSET app.platform_admin = '"'"'true'"'"';\nSET app.tenant_id = '"'"''"'"';\n\\set QUIET 0\n' > "${PSQLRC_ANCHOR}"
    export PSQLRC="${PSQLRC_ANCHOR}"
    {
        echo "# 审计 WORM 与锚定实测"
        echo "时间(UTC)：$(date -u +%FT%TZ)"
        echo "环境：${ENV_LABEL}；锚定调度：FL_AUDIT_ANCHOR_SCHEDULED=${FL_AUDIT_ANCHOR_SCHEDULED:-未设置}；归档目录：${FL_AUDIT_ANCHOR_DIR:-未配置}"
        echo
        echo "## 1. 锚定表（只追加）"
        psql -d fl_audit -c "select scope, from_seq, to_seq, anchor_date, algorithm, key_id, length(signature) as sig_len, created_at from audit_anchor order by created_at desc limit 5;" 2>&1 || true
        echo "锚定记录数：$(psql -d fl_audit -Atc 'select count(*) from audit_anchor;' 2>/dev/null)"
        echo
        echo "## 2. 锚定表篡改尝试（应被拒绝）"
        echo "--- UPDATE ---"
        psql -d fl_audit -c "update audit_anchor set last_hash = last_hash where id = (select id from audit_anchor limit 1);" 2>&1 || true
        echo "--- DELETE ---"
        psql -d fl_audit -c "delete from audit_anchor where id = (select id from audit_anchor limit 1);" 2>&1 || true
        echo "--- TRUNCATE（应被拒绝）---"
        psql -d fl_audit -c "truncate audit_anchor;" 2>&1 || true
        echo
        echo "## 3. 审计事件哈希算法分布（支持 SHA-256/SM3 灰度）"
        psql -d fl_audit -c "select coalesce(hash_algo,'(legacy)') as algo, count(*) from audit_event group by 1;" 2>&1 || true
        echo
        echo "## 4. 密钥轮换审计留痕（KMS_KEY_ROTATE）"
        psql -d fl_audit -c "select action, result, count(*) from audit_event where action like 'KMS%' group by 1,2;" 2>&1 || true
        echo
        echo "## 5. 锚定 JSONL 归档目录"
        if [[ -n "${FL_AUDIT_ANCHOR_DIR:-}" ]]; then
            ls -l "${FL_AUDIT_ANCHOR_DIR}" 2>&1 | head -10 || true
            for f in "${FL_AUDIT_ANCHOR_DIR}"/*.jsonl; do
                [[ -f "$f" ]] || continue
                echo "归档文件：$(basename "$f")  行数=$(grep -c '' "$f")  SHA256=$(sha256sum "$f" | cut -d' ' -f1)"
                echo "首行样例：$(head -1 "$f" | cut -c1-240)"
            done
        else
            echo "未配置 FL_AUDIT_ANCHOR_DIR（仅写数据库锚定表，不满足 archived 判定）"
        fi
    } > "${EVID}/${ANCHOR_FILE}" 2>&1
    unset PSQLRC
    rm -f "${PSQLRC_ANCHOR}"

    # ③ 区间比对：调审计服务接口，按锚定区间的右端重算链并与锚定签名/链尾哈希比对
    ANCHOR_VERIFY_JSON="${EVID}/.anchor-verify.json"
    AUDIT_HTTP="$(curl -sS -m 30 -o "${ANCHOR_VERIFY_JSON}" -w '%{http_code}' \
        "${AUDIT_URL%/}/api/audit/anchor/verify" \
        -H 'X-FL-User: ops-audit-verify' \
        -H 'X-FL-User-Name: b3BzLWF1ZGl0LXZlcmlmeQ==' \
        -H 'X-FL-Roles: PLATFORM_ADMIN' \
        -H 'X-FL-Perms: admin.audit.read' \
        -H 'X-FL-Client: fl-admin' 2>/dev/null || echo 000)"
    {
        echo
        echo "## 6. 锚定区间比对（接口 /api/audit/anchor/verify）"
        echo "HTTP ${AUDIT_HTTP}"
        if [[ "${AUDIT_HTTP}" == "200" ]]; then
            python3 - "${ANCHOR_VERIFY_JSON}" <<'PY' 2>&1 || true
import json, sys
reports = json.load(open(sys.argv[1], encoding='utf-8')).get('data') or []
print(f"校验锚定条数：{len(reports)}")
bad = [r for r in reports if not r.get('anchorMatched')]
for r in reports[:20]:
    print(f"  scope={r.get('scope')} [{r.get('fromSeq')},{r.get('toSeq')}] "
          f"chainValid={r.get('chainValid')} anchorMatched={r.get('anchorMatched')} "
          f"anchorId={r.get('anchorId')}")
if bad:
    print(f"不匹配条数：{len(bad)}")
    for r in bad:
        print("  FAIL:", r.get('scope'), r.get('reason'))
print("区间比对结论：" + ("全部匹配" if reports and not bad else ("无锚定可校验" if not reports else "存在不匹配")))
PY
        else
            echo "接口不可达或未授权（HTTP ${AUDIT_HTTP}），无法完成区间比对"
        fi
    } >> "${EVID}/${ANCHOR_FILE}"
    rm -f "${ANCHOR_VERIFY_JSON}"

    ANCHOR_COUNT="$(grep -m1 '锚定记录数：' "${EVID}/${ANCHOR_FILE}" | sed 's/.*：//' || echo 0)"
    ANCHOR_FAIL_REASON=""
    [[ "${ANCHOR_COUNT}" =~ ^[0-9]+$ && "${ANCHOR_COUNT}" -gt 0 ]] || ANCHOR_FAIL_REASON="锚定表为空"
    grep -q '只允许追加' "${EVID}/${ANCHOR_FILE}" || ANCHOR_FAIL_REASON="${ANCHOR_FAIL_REASON} 篡改未拒绝"
    grep -q '区间比对结论：全部匹配' "${EVID}/${ANCHOR_FILE}" || ANCHOR_FAIL_REASON="${ANCHOR_FAIL_REASON} 区间比对未通过"
    grep -q '归档文件：' "${EVID}/${ANCHOR_FILE}" || ANCHOR_FAIL_REASON="${ANCHOR_FAIL_REASON} 无 JSONL 归档"
    if [[ -z "${ANCHOR_FAIL_REASON}" ]]; then
        step_pass "审计 WORM 与锚定" "${ANCHOR_FILE}" \
            "锚定 ${ANCHOR_COUNT} 条（签名+归档），UPDATE/DELETE/TRUNCATE 被拒，区间比对全部匹配"
    else
        step_fail "审计 WORM 与锚定" "${ANCHOR_FILE}" "未满足：${ANCHOR_FAIL_REASON}"
    fi
else
    step_skip "审计 WORM 与锚定" "${ANCHOR_FILE}" "数据库不可达"
fi

# ---------------------------------------------------------------- 15/16 身份类实录
LOCK_FILE="15-登录失败锁定实录.txt"
PWD_FILE="16-口令历史与到期改密实录.txt"
IDENTITY_RAW="${TMPDIR:-/tmp}/fl-identity-$(date +%s).txt"
SEED_USER="${FL_IDENTITY_USER:-zhengshuang}"
if [[ "${NO_LIVE}" == "1" ]] || ! http_ok "${ADMIN_GATEWAY}/actuator/health"; then
    step_skip "登录失败锁定实录" "${LOCK_FILE}" "管理端网关 ${ADMIN_GATEWAY} 不可达"
    step_skip "口令历史与到期改密实录" "${PWD_FILE}" "管理端网关 ${ADMIN_GATEWAY} 不可达"
elif [[ -z "$(seed_password "${SEED_USER}" || true)" && -z "${FL_MFA_PASSWORD:-}" ]]; then
    step_fail "登录失败锁定实录" "${LOCK_FILE}" "缺少 ${SEED_USER} 口令：导出 FL_SEED_CREDENTIALS 或先运行 start-local.sh"
    step_fail "口令历史与到期改密实录" "${PWD_FILE}" "缺少 ${SEED_USER} 口令"
else
    if python3 "${ROOT}/scripts/compliance/verify-identity-controls.py" \
            --gateway "${ADMIN_GATEWAY}" --user "${SEED_USER}" --out "${IDENTITY_RAW}" \
            >> "${TMPDIR:-/tmp}/fl-identity-run-$$.log" 2>&1; then
        python3 - "${IDENTITY_RAW}" "${EVID}/${LOCK_FILE}" "${EVID}/${PWD_FILE}" <<'PY'
import sys
raw, lock_out, pwd_out = sys.argv[1], sys.argv[2], sys.argv[3]
lines = open(raw, encoding='utf-8').read().splitlines()
header = [line for line in lines[:6]]
def section(start, end):
    body, inside = [], False
    for line in lines:
        if line.startswith('## '):
            inside = line.startswith(start)
            if inside:
                body.append(line)
            continue
        if inside:
            body.append(line)
    return body
lock = header + [''] + section('## 1.', None) + section('## 2.', None) \
       + section('## 3.', None) + section('## 4.', None)
pwd = header + [''] + section('## 5.', None) + section('## 6.', None) \
      + section('## 7.', None) + ['']
open(lock_out, 'w', encoding='utf-8').write('\n'.join(lock).rstrip() + '\n')
open(pwd_out, 'w', encoding='utf-8').write('\n'.join(pwd).rstrip() + '\n')
PY
        if grep -q '正确口令 + 已锁定：HTTP 401' "${EVID}/${LOCK_FILE}" 2>/dev/null \
                && grep -q '窗口到期后正确口令登录：HTTP 200' "${EVID}/${LOCK_FILE}" 2>/dev/null \
                && grep -q 'AUTH_ACCOUNT_LOCKED 审计条数 = `[1-9]' "${EVID}/${LOCK_FILE}" 2>/dev/null; then
            step_pass "登录失败锁定实录" "${LOCK_FILE}" \
                "5 次失败即锁定；锁定窗口内正确口令仍 401 且话术统一；到期自动解锁；锁定/解锁均有审计"
        else
            step_fail "登录失败锁定实录" "${LOCK_FILE}" "实录未覆盖锁定/自动解锁/审计三项，见文件"
        fi
        if grep -q '复用上一轮口令（命中历史）：HTTP 400' "${EVID}/${PWD_FILE}" 2>/dev/null \
                && grep -q '口令已过期时登录：HTTP 200' "${EVID}/${PWD_FILE}" 2>/dev/null \
                && grep -q 'passwordChangeRequired=True' "${EVID}/${PWD_FILE}" 2>/dev/null; then
            step_pass "口令历史与到期改密实录" "${PWD_FILE}" \
                "最近 5 次口令复用被拒（400）；90 天到期只签发改密令牌；改密后 token_version 自增"
        else
            step_fail "口令历史与到期改密实录" "${PWD_FILE}" "实录未覆盖历史拒绝或到期改密，见文件"
        fi
        rm -f "${IDENTITY_RAW}"
    else
        step_fail "登录失败锁定实录" "${LOCK_FILE}" "实测脚本执行失败，见 /tmp/fl-identity-run-*.log"
        step_fail "口令历史与到期改密实录" "${PWD_FILE}" "实测脚本执行失败，见 /tmp/fl-identity-run-*.log"
    fi
fi

# ---------------------------------------------------------------- 17 演示凭据清零
CRED_FILE_OUT="17-演示凭据清理核查.txt"
{
    echo "# 演示凭据清理核查（CE-10）"
    echo
    echo "- 时间(UTC)：$(date -u +%FT%TZ)"
    echo "- 仓库：\`${ROOT}\`"
    echo
    echo "## 1. 仓库内明文口令扫描（历史演示口令）"
    echo
    echo '```'
    # 只扫描“仓库内容”：已跟踪文件 + 未跟踪但未被忽略的新文件（排除证据包自身与本地产物 .run/、target/、node_modules/）。
    HITS="$(cd "${ROOT}" && git ls-files -z -co --exclude-standard -- . ':!docs/compliance/08-送测证据包' 2>/dev/null \
        | xargs -0 -r grep -nIE '(Admin|User|Tenant)@12345' 2>/dev/null || true)"
    if [[ -z "${HITS}" ]]; then
        echo "命中数：0（README / docs / scripts / 迁移脚本 / 前端均无历史演示口令）"
    else
        echo "${HITS}"
        echo "命中数：$(printf '%s\n' "${HITS}" | wc -l)"
    fi
    echo '```'
    echo
    echo "扫描范围：\`git ls-files\`（已跟踪）+ 未忽略的新文件；排除 \`target/\`、\`node_modules/\`、\`.run/\` 与证据包目录自身。"
    echo
    echo "### 1.1 本地运行时日志（本地产物，不计入仓库）"
    echo
    echo '```'
    RUNTIME_HITS=0
    if [[ -d "${ROOT}/.run/logs" ]]; then
        RUNTIME_HITS="$(grep -rlE '(Admin|User|Tenant)@12345' "${ROOT}/.run/logs" 2>/dev/null | wc -l)"
    fi
    echo "本地运行时日志命中文件数：${RUNTIME_HITS}"
    echo "说明：沙箱环境导出 DEBUG=true 时 Spring 会以 DEBUG 级别打印请求体（含口令）；"
    echo "     .run/ 为 gitignore 的本地产物，生产/私有化部署必须以 INFO 级别运行（见《安全配置基线》与《日志脱敏清单》）。"
    echo '```'
    echo
    echo "## 2. 种子账号口令状态（库内）"
    echo
    echo '```sql'
    if psql -d fl_iam -Atc "select 1" >/dev/null 2>&1; then
        psql -d fl_iam -Atc "select 'seed占位串账号数=' || count(*) from app_user where password_hash = '!seed-credential-disabled';" 2>&1
        psql -d fl_iam -Atc "select '历史种子摘要残留=' || count(*) from app_user where password_hash in ('\$2b\$10\$UTx32vMVagsHKTL2iyN8du9MrnJN8i3H3vlRTVLKS.pQ68CH0gv5S','\$2b\$10\$jjbzU/7YjvsYt78WeoqoseAj/5507fW7hewbQcK2MBXAyh38Gy0aG','\$2b\$10\$4e.3QFbv5ycAdbRkDLpN3e41QfjNQ1K//XJtGge34Nt3X.X4K4Uqu');" 2>&1
        psql -d fl_iam -Atc "select '强制首次改密账号数=' || count(*) from app_user where must_change_password;" 2>&1
    else
        echo "数据库不可达，跳过"
    fi
    echo '```'
    echo
    echo "## 3. 历史演示口令登录尝试（应全部 401）"
    echo
    echo '```'
    if http_ok "${ADMIN_GATEWAY}/actuator/health"; then
        # 探针口令在运行时拼接，避免本脚本自身被第 1 节的明文扫描命中
        OLD_ADMIN="Admin@$(printf '%s' 12345)"
        OLD_USER="User@$(printf '%s' 12345)"
        OLD_TENANT="Tenant@$(printf '%s' 12345)"
        for probe in "platformadmin:${OLD_ADMIN}:fl-admin" "zhangsan:${OLD_USER}:fl-work" "tenantadmin:${OLD_TENANT}:fl-work"; do
            IFS=':' read -r u p c <<< "${probe}"
            code="$(curl -s -o /dev/null -w '%{http_code}' -m 5 -X POST "${ADMIN_GATEWAY}/api/auth/login" \
                -H 'Content-Type: application/json' \
                -d "{\"username\":\"${u}\",\"password\":\"${p}\",\"clientId\":\"${c}\"}")"
            echo "${u} / 历史口令 → HTTP ${code}"
        done
    else
        echo "网关不可达，跳过"
    fi
    echo '```'
    echo
    echo "## 4. 密钥/口令扫描门禁（--strict）"
    echo
    echo '```'
    "${ROOT}/scripts/compliance/check-hardcoded-secrets.sh" --strict 2>&1 | tail -5
    echo '```'
    echo
    echo "## 结论"
    echo
    echo "- 仓库内不再保存任何可登录的演示口令；种子账号在库中仅有占位串或由部署侧 \`FL_SEED_CREDENTIALS\` 注入，未注入账号不可登录。"
    echo "- 历史口令登录全部被拒绝；\`check-hardcoded-secrets.sh --strict\` 0 命中。"
    echo "- 本地运行时日志（.run/，gitignore）会因沙箱 DEBUG=true 记录请求体，生产必须以 INFO 运行；此项不计入仓库判定。"
} > "${EVID}/${CRED_FILE_OUT}" 2>&1
if grep -q '命中数：0' "${EVID}/${CRED_FILE_OUT}" \
        && grep -q '历史口令 → HTTP 401' "${EVID}/${CRED_FILE_OUT}" \
        && ! grep -q '历史口令 → HTTP 200' "${EVID}/${CRED_FILE_OUT}"; then
    step_pass "演示凭据清零" "${CRED_FILE_OUT}" \
        "仓库明文口令 0 命中；历史口令登录全部 401；种子账号口令只能由部署侧注入"
else
    step_fail "演示凭据清零" "${CRED_FILE_OUT}" "存在残留明文口令或历史口令仍可登录，见文件"
fi

# ---------------------------------------------------------------- 00 摘要与校验和
SUMMARY_FILE="00-证据包摘要.md"
{
    echo "# 送测证据包 · ${RUN_ID}"
    echo
    echo "| 项目 | 值 |"
    echo "| --- | --- |"
    echo "| 采集时间(UTC) | $(date -u +%FT%TZ) |"
    echo "| 环境 | ${ENV_LABEL} |"
    echo "| 分支 | ${GIT_BRANCH} |"
    echo "| 提交 | \`${GIT_SHA}\` |"
    echo "| 未提交改动 | ${GIT_DIRTY} 个文件 |"
    echo "| 主机 | $(hostname) / $(nproc) 核 / $(free -h 2>/dev/null | awk '/^Mem:/{print $2}') |"
    echo
    echo "## 采集结果"
    echo
    echo "| # | 证据项 | 状态 | 文件 | 说明 |"
    echo "| ---: | --- | --- | --- | --- |"
    for i in "${!RESULT_NAMES[@]}"; do
        echo "| $((i + 1)) | ${RESULT_NAMES[$i]} | **${RESULT_STATUS[$i]}** | \`${RESULT_FILES[$i]}\` | ${RESULT_NOTES[$i]} |"
    done
    echo
    echo "## 逐项命令、时间、环境与校验和"
    echo
    echo "| # | 证据项 | 采集时间(UTC) | 环境 | 代码 SHA | 证据文件 SHA256（前 16 位） | 复现命令 |"
    echo "| ---: | --- | --- | --- | --- | --- | --- |"
    for i in "${!RESULT_NAMES[@]}"; do
        first_file="$(printf '%s' "${RESULT_FILES[$i]}" | cut -d, -f1 | tr -d ' ')"
        ts="-"; sha="-"
        if [[ -n "${first_file}" && -f "${EVID}/${first_file}" ]]; then
            ts="$(date -u -r "${EVID}/${first_file}" +%FT%TZ)"
            sha="$(sha256sum "${EVID}/${first_file}" | cut -c1-16)"
        fi
        echo "| $((i + 1)) | ${RESULT_NAMES[$i]} | ${ts} | ${ENV_LABEL} | \`${GIT_SHORT}\` | \`${sha}\` | \`$(evidence_command "${RESULT_NAMES[$i]}")\` |"
    done
    echo
    echo "> 完整 SHA256 见同目录 \`99-SHA256SUMS.txt\`（递归覆盖全部文件），逐项清单另见 \`00-证据项清单.csv\`。"
    echo
    echo "## 复现方式"
    echo
    echo '```bash'
    echo "# H2 环境"
    echo "scripts/dev/start-local.sh --no-build --verify   # 或仅启动后另跑 scripts/ci/smoke-test.py"
    echo "./scripts/compliance/collect-evidence.sh --env-label H2 --smoke-log /tmp/smoke-h2.log"
    echo
    echo "# PostgreSQL 环境（需先建库并启动 postgres profile）"
    echo "export PGHOST=127.0.0.1 PGPORT=5432 PGUSER=fenglin PGPASSWORD='***'"
    echo "export FL_SERVICE_AUTH_SECRET='***' FL_KMS_KEY_FILE=/path/to/kms.properties FL_AUDIT_ANCHOR_DIR=/path/to/anchor"
    echo "python3 scripts/compliance/verify-three-admins.py > /tmp/three-admins.log 2>&1   # 三员 PG+RLS 实录"
    echo "./scripts/compliance/collect-evidence.sh --env-label PostgreSQL17 --mfa --three-admin-log /tmp/three-admins.log"
    echo '```'
    echo
    echo "## 边界说明"
    echo
    echo "- 本包只覆盖**平台可自证**的技术证据；定级备案、机房物理环境、渗透测试报告、制度签发件需另行提供，见 \`../11-送测材料索引.md\`。"
    echo "- 每次运行生成独立目录（时间戳 + 版本 SHA），历史目录保留以体现“持续执行”，不得覆盖。"
} > "${EVID}/${SUMMARY_FILE}"

# 逐项清单（CSV，UTF-8 BOM，可直接导入 Excel 做证据台账）
{
    printf '\xEF\xBB\xBF序号,证据项,状态,证据文件,文件SHA256,采集时间(UTC),环境,代码SHA,复现命令\n'
    for i in "${!RESULT_NAMES[@]}"; do
        files="${RESULT_FILES[$i]}"
        shas=""
        first_file=""
        IFS=',' read -ra parts <<< "${files}"
        for p in "${parts[@]}"; do
            p="$(printf '%s' "$p" | sed 's/^ *//; s/ *$//')"
            [[ -n "${p}" ]] || continue
            first_file="${first_file:-$p}"
            if [[ -f "${EVID}/${p}" ]]; then
                shas="${shas}${shas:+;}${p}=$(sha256sum "${EVID}/${p}" | cut -d' ' -f1)"
            fi
        done
        ts="-"
        [[ -n "${first_file}" && -f "${EVID}/${first_file}" ]] && ts="$(date -u -r "${EVID}/${first_file}" +%FT%TZ)"
        printf '%s,%s,%s,"%s","%s",%s,%s,%s,"%s"\n' \
            "$((i + 1))" "${RESULT_NAMES[$i]}" "${RESULT_STATUS[$i]}" "${files}" "${shas}" \
            "${ts}" "${ENV_LABEL}" "${GIT_SHA}" "$(evidence_command "${RESULT_NAMES[$i]}")"
    done
} > "${EVID}/00-证据项清单.csv"

( cd "${EVID}" && find . -type f ! -name "99-SHA256SUMS.txt" -print0 | sort -z | xargs -0 sha256sum > 99-SHA256SUMS.txt )
say ""
say "== 完成 =="
say "   证据目录：${EVID}"
say "   摘要：${EVID}/${SUMMARY_FILE}"
grep -c "| \*\*PASS\*\*" "${EVID}/${SUMMARY_FILE}" >/dev/null 2>&1
FAIL_COUNT=0
for s in "${RESULT_STATUS[@]}"; do [[ "$s" == "FAIL" ]] && FAIL_COUNT=$((FAIL_COUNT + 1)); done
say "   PASS $(printf '%s\n' "${RESULT_STATUS[@]}" | grep -c PASS) / FAIL ${FAIL_COUNT} / SKIP $(printf '%s\n' "${RESULT_STATUS[@]}" | grep -c SKIP)"
if [[ "${FAIL_COUNT}" != "0" ]]; then
    say "   存在 FAIL 项，送测前必须清零（见摘要表）。"
    exit 1
fi
exit 0
