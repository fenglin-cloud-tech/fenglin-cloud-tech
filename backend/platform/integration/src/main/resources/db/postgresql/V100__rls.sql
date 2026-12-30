-- PostgreSQL 行级安全：连接器平台全部租户级表（迁移 I-04）。
-- 口径与 backend/platform/tenant V100 一致：
--   app.tenant_id      当前租户（空串表示平台级操作）
--   app.platform_admin = 'true' 时允许跨租户（管理端/服务账号）
-- 应用层始终显式带 tenant_id 过滤，RLS 为纵深防御（AC-02-09）。
-- 回滚：DROP POLICY 后 ALTER TABLE ... DISABLE ROW LEVEL SECURITY。

DO $$
DECLARE
    t TEXT;
BEGIN
    FOREACH t IN ARRAY ARRAY[
        'connector_instance', 'connector_mapping', 'sync_job', 'sync_cursor', 'sync_run',
        'sync_conflict', 'webhook_subscription', 'webhook_delivery', 'dead_letter',
        'sync_record', 'sync_outbound_record', 'loop_suppression', 'idempotency_record',
        'connector_lookup_dataset'
    ] LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t);
        EXECUTE format('DROP POLICY IF EXISTS p_%s_tenant ON %I', t, t);
        EXECUTE format(
            'CREATE POLICY p_%s_tenant ON %I USING (
                 tenant_id = current_setting(''app.tenant_id'', true)
                 OR current_setting(''app.platform_admin'', true) = ''true''
             ) WITH CHECK (
                 tenant_id = current_setting(''app.tenant_id'', true)
                 OR current_setting(''app.platform_admin'', true) = ''true''
             )', t, t);
    END LOOP;
END
$$;

-- 目录是平台级数据：只读对所有已认证会话开放，写操作仅平台管理员。
ALTER TABLE connector_definition ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_connector_definition_read ON connector_definition;
CREATE POLICY p_connector_definition_read ON connector_definition
    FOR SELECT USING (true);
DROP POLICY IF EXISTS p_connector_definition_write ON connector_definition;
CREATE POLICY p_connector_definition_write ON connector_definition
    FOR ALL USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');
