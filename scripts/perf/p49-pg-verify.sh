#!/usr/bin/env bash
# P49 缺陷修复 · PostgreSQL profile 全量冒烟 + 受影响场景复压（单次调用内完成）
# 执行环境每次调用都是独立进程/网络命名空间：数据库、服务、冒烟、复压必须一次跑完。
# 流程：全新 PG 集群 → 全量服务(H2 同构的 23 JVM) 冒烟 → 收掉 → 压测环境(13 JVM, 320m) 复压
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"
export JAVA_HOME=/home/trae/tools/jdk-21.0.13.1+2
export PATH="$JAVA_HOME/bin:/home/trae/tools/pgsql/bin:/tmp/pgbin:$PATH"
export PGPASSWORD="${FL_DB_PASSWORD:?请先注入 FL_DB_PASSWORD（压测库口令），禁止硬编码}"
PGDIR=/tmp/pgdata49
PGPORT=55432
export FL_DB_HOST=127.0.0.1 FL_DB_PORT=$PGPORT FL_DB_USER=fenglin FL_DB_PASSWORD="$PGPASSWORD"
# 8087/8088 在云桌面被 browser-ctrl 占用，与 P48 基线一致改用 18087/18088
export FL_HCM_PORT=18087 FL_FIN_PORT=18088
export FL_HCM_HEALTH_URL="http://127.0.0.1:$FL_HCM_PORT"
export FL_FIN_HEALTH_URL="http://127.0.0.1:$FL_FIN_PORT"
export SPRING_PROFILES_ACTIVE=postgres
export JAVA_TOOL_OPTIONS="-Xms64m -Xmx320m -XX:MaxMetaspaceSize=192m -XX:+UseG1GC -XX:MaxGCPauseMillis=200 -Dfile.encoding=UTF-8"
# 多 JVM 同机时默认 DEBUG 日志会造成 I/O 争抢（P48 基线同样把日志钉在 INFO）
export LOGGING_LEVEL_ROOT=INFO
export LOGGING_LEVEL_COM_FENGLIN=INFO
export LOGGING_LEVEL_ORG_SPRINGFRAMEWORK=INFO
mkdir -p .run/p49 docs/perf/results/p49-recheck

echo '==> 初始化全新 PostgreSQL 集群（55432）'
pkill -f 'fl-.*-0.1.0-SNAPSHOT.jar' >/dev/null 2>&1 || true
pkill -f 'postgres -D /tmp/pgdata49' >/dev/null 2>&1 || true
sleep 2
rm -rf "$PGDIR"
initdb -D "$PGDIR" -U postgres --auth=trust --encoding=UTF8 --locale=C > /tmp/p49-initdb.log 2>&1 || {
  tail -20 /tmp/p49-initdb.log; exit 1; }
pg_ctl -D "$PGDIR" -l /tmp/p49-pg.log -w -t 120 \
  -o "-p $PGPORT -k /tmp -c max_connections=600" start || {
  tail -20 /tmp/p49-pg.log; exit 1; }

psql -h 127.0.0.1 -p "$PGPORT" -U postgres -d postgres -v ON_ERROR_STOP=1 \
  -v pw="$FL_DB_PASSWORD" <<'SQL'
CREATE ROLE fenglin LOGIN SUPERUSER PASSWORD :'pw';
SQL
for db in fl_ai fl_audit fl_bi fl_crm fl_eam fl_expense fl_fin fl_grc fl_hcm fl_iam \
          fl_mom fl_oac fl_pay fl_pm fl_scm fl_tenant fl_workbench; do
  psql -h 127.0.0.1 -p "$PGPORT" -U postgres -d postgres -c "create database $db owner fenglin" >/dev/null
done
echo 'PG OK'

echo '==> 阶段一：全量服务冒烟（23 JVM，postgres profile）'
bash scripts/dev/start-local.sh --no-build > .run/p49/pg-up.log 2>&1
up_rc=$?
echo "up rc=$up_rc"
if [ "$up_rc" -ne 0 ]; then
  tail -80 .run/p49/pg-up.log
  exit "$up_rc"
fi
sleep 10
curl -s -m 20 -o /dev/null -w 'warmup gateway=%{http_code}\n' http://localhost:8080/actuator/health

python3 scripts/ci/smoke-test.py > .run/p49/pg-smoke.log 2>&1
smoke_rc=$?
tail -12 .run/p49/pg-smoke.log
echo "PG_SMOKE_RC=$smoke_rc"

echo '==> 收掉全量服务，切换压测环境（13 JVM，320m 堆，与 P48 同口径）'
bash scripts/dev/stop-local.sh > .run/p49/pg-stop.log 2>&1 || true
pkill -f 'fl-.*-0.1.0-SNAPSHOT.jar' >/dev/null 2>&1 || true
sleep 5
bash scripts/perf/up.sh > .run/p49/pg-up-perf.log 2>&1
perf_up_rc=$?
echo "perf up rc=$perf_up_rc"
if [ "$perf_up_rc" -ne 0 ]; then
  tail -60 .run/p49/pg-up-perf.log
  exit "$perf_up_rc"
fi

echo '==> 生成压测数据（scale=1，reset）'
python3 scripts/perf/seed.py --reset --scale 1 > .run/p49/pg-seed.log 2>&1
seed_rc=$?
tail -8 .run/p49/pg-seed.log
echo "PG_SEED_RC=$seed_rc"
if [ "$seed_rc" -ne 0 ]; then exit "$seed_rc"; fi

echo '==> 受影响场景复压：AI / SCM / BI / MRP'
python3 docs/perf/recheck-affected.py --scenario bi --concurrency 10 --duration 20 \
  > .run/p49/pg-recheck-bi10.log 2>&1
cat .run/p49/pg-recheck-bi10.log
python3 docs/perf/recheck-affected.py --scenario all > .run/p49/pg-recheck.log 2>&1
perf_rc=$?
cat .run/p49/pg-recheck.log
echo "PG_PERF_RC=$perf_rc"
cp -f .run/p49/pg-recheck.log docs/perf/results/p49-recheck/run.log 2>/dev/null || true

echo "SUMMARY smoke=$smoke_rc perf=$perf_rc"
if [ "$smoke_rc" -ne 0 ] || [ "$perf_rc" -ne 0 ]; then
  exit 1
fi
