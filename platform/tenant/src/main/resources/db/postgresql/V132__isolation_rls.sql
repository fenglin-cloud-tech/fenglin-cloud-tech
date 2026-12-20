-- 路由与迁移表 RLS（设计 04 §12 V132）：平台管理员可跨租户；租户只能读自己的路由/迁移。
-- 运行时由 TenantRoutingDataSource 在事务内注入 app.tenant_id / app.platform_admin。

ALTER TABLE tenant_db_route ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_db_route FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_tenant_db_route ON tenant_db_route;
CREATE POLICY p_tenant_db_route ON tenant_db_route
    USING (
        current_setting('app.platform_admin', true) = 'true'
        OR tenant_id = current_setting('app.tenant_id', true)
    )
    WITH CHECK (
        current_setting('app.platform_admin', true) = 'true'
        OR tenant_id = current_setting('app.tenant_id', true)
    );

ALTER TABLE tenant_isolation_migration ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_isolation_migration FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_tenant_isolation_migration ON tenant_isolation_migration;
CREATE POLICY p_tenant_isolation_migration ON tenant_isolation_migration
    USING (
        current_setting('app.platform_admin', true) = 'true'
        OR tenant_id = current_setting('app.tenant_id', true)
    )
    WITH CHECK (
        current_setting('app.platform_admin', true) = 'true'
        OR tenant_id = current_setting('app.tenant_id', true)
    );

ALTER TABLE tenant_backup ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_backup FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_tenant_backup ON tenant_backup;
CREATE POLICY p_tenant_backup ON tenant_backup
    USING (
        current_setting('app.platform_admin', true) = 'true'
        OR tenant_id = current_setting('app.tenant_id', true)
    )
    WITH CHECK (
        current_setting('app.platform_admin', true) = 'true'
        OR tenant_id = current_setting('app.tenant_id', true)
    );
