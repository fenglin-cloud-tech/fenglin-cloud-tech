-- 审计完整性与留存现场核查脚本（只读 + 受控篡改测试）
-- 用法：psql -U <审计库只读账号> -d fl_audit -f audit-immutability-check.sql
-- 期望：触发器存在、UPDATE/DELETE 被拒绝、RLS 已启用、留存跨度 ≥180 天。

\echo '== 1. 审计表触发器 =='
SELECT tgname AS trigger_name,
       pg_get_triggerdef(t.oid) AS definition
FROM pg_trigger t
WHERE t.tgrelid = 'audit_event'::regclass
  AND NOT t.tgisinternal
ORDER BY tgname;

\echo '== 2. RLS 状态（t=启用，f=未启用） =='
SELECT relname, relrowsecurity, relforcerowsecurity
FROM pg_class WHERE oid = 'audit_event'::regclass;

\echo '== 3. 留存跨度与容量 =='
SELECT count(*)                                      AS total_events,
       min(occurred_at)                              AS earliest,
       max(occurred_at)                              AS latest,
       date_part('day', max(occurred_at) - min(occurred_at))::int AS span_days,
       pg_size_pretty(pg_total_relation_size('audit_event'))      AS table_size
FROM audit_event;

\echo '== 4. 当前账号权限（应为非 superuser、无 BYPASSRLS） =='
SELECT current_user AS db_user,
       rolsuper,
       rolbypassrls,
       rolcreatedb,
       rolcreaterole
FROM pg_roles WHERE rolname = current_user;

\echo '== 5. 篡改测试（期望 PASS：UPDATE/DELETE 被拒绝） =='
DO $$
DECLARE
    v_id   text;
    v_cnt  bigint;
BEGIN
    SELECT count(*) INTO v_cnt FROM audit_event;
    IF v_cnt = 0 THEN
        RAISE NOTICE 'SKIP: audit_event 为空，无法执行篡改测试';
        RETURN;
    END IF;

    SELECT id INTO v_id FROM audit_event ORDER BY occurred_at LIMIT 1;

    BEGIN
        UPDATE audit_event SET detail = 'TAMPER-TEST' WHERE id = v_id;
        RAISE EXCEPTION 'FAIL: 审计记录可被 UPDATE';
    EXCEPTION WHEN insufficient_privilege THEN
        RAISE NOTICE 'PASS: UPDATE 被拒绝';
    END;

    BEGIN
        DELETE FROM audit_event WHERE id = v_id;
        RAISE EXCEPTION 'FAIL: 审计记录可被 DELETE';
    EXCEPTION WHEN insufficient_privilege THEN
        RAISE NOTICE 'PASS: DELETE 被拒绝';
    END;
END;
$$;

\echo '== 6. 建议留存策略（人工核对） =='
\echo '审计表 >= 180 天；数据库日志 >= 180 天；备份 >= 30 天；异地副本 >= 7 天。'
