-- PostgreSQL 行级安全：套件投影（平台级只读）与租户自定义/扩展字段（租户隔离）。
-- 编号按 any-01 §8 V131；上下文变量沿用平台既有 app.tenant_id / app.platform_admin。

ALTER TABLE suite_catalog_projection ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_catalog_projection FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scp_read ON suite_catalog_projection;
CREATE POLICY p_scp_read ON suite_catalog_projection
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true'
        OR current_setting('app.tenant_id', true) <> '');

ALTER TABLE tenant_suite_customization ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_suite_customization FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tsc ON tenant_suite_customization;
CREATE POLICY p_tsc ON tenant_suite_customization
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_suite_customization_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_suite_customization_history FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tsch ON tenant_suite_customization_history;
CREATE POLICY p_tsch ON tenant_suite_customization_history
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_ext_field ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_ext_field FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tef ON tenant_ext_field;
CREATE POLICY p_tef ON tenant_ext_field
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_ext_value ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_ext_value FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tev ON tenant_ext_value;
CREATE POLICY p_tev ON tenant_ext_value
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );
