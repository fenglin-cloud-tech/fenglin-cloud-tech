-- PostgreSQL 行级安全：套件定义（平台级只读）与租户套件实例（租户隔离）。
-- 必须晚于 V122 建表，设计来源 04 §4.3。

-- 平台级套件定义：仅平台管理员可读，写入由启动加载器在平台上下文中完成。
ALTER TABLE suite_package ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_package FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_package_read ON suite_package;
CREATE POLICY p_suite_package_read ON suite_package
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_package_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_package_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_package_version_read ON suite_package_version;
CREATE POLICY p_suite_package_version_read ON suite_package_version
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_unit ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_unit FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_unit_read ON suite_unit;
CREATE POLICY p_suite_unit_read ON suite_unit
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_menu ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_menu FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_menu_read ON suite_menu;
CREATE POLICY p_suite_menu_read ON suite_menu
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_role_template ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_role_template FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_role_template_read ON suite_role_template;
CREATE POLICY p_suite_role_template_read ON suite_role_template
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_kpi_template ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_kpi_template FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_kpi_template_read ON suite_kpi_template;
CREATE POLICY p_suite_kpi_template_read ON suite_kpi_template
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_master_data ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_master_data FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_master_data_read ON suite_master_data;
CREATE POLICY p_suite_master_data_read ON suite_master_data
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_sample_document ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_sample_document FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_sample_document_read ON suite_sample_document;
CREATE POLICY p_suite_sample_document_read ON suite_sample_document
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_feature_flag ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_feature_flag FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_feature_flag_read ON suite_feature_flag;
CREATE POLICY p_suite_feature_flag_read ON suite_feature_flag
    FOR SELECT
    USING (current_setting('app.platform_admin', true) = 'true');

-- 租户级实例表：只允许本租户读写，平台管理员未选租户时可全量读取。
ALTER TABLE tenant_suite_install ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_suite_install FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_suite_install ON tenant_suite_install;
CREATE POLICY p_tenant_suite_install ON tenant_suite_install
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_suite_install_step ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_suite_install_step FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_suite_install_step ON tenant_suite_install_step;
CREATE POLICY p_tenant_suite_install_step ON tenant_suite_install_step
    USING (EXISTS (
        SELECT 1 FROM tenant_suite_install i
        WHERE i.install_id = tenant_suite_install_step.install_id
    ))
    WITH CHECK (EXISTS (
        SELECT 1 FROM tenant_suite_install i
        WHERE i.install_id = tenant_suite_install_step.install_id
    ));

ALTER TABLE tenant_unit_subscription ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_unit_subscription FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_unit_subscription ON tenant_unit_subscription;
CREATE POLICY p_tenant_unit_subscription ON tenant_unit_subscription
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_entitlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_entitlement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_entitlement ON tenant_entitlement;
CREATE POLICY p_tenant_entitlement ON tenant_entitlement
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_feature_flag ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_feature_flag FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_feature_flag ON tenant_feature_flag;
CREATE POLICY p_tenant_feature_flag ON tenant_feature_flag
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_provisioning ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_provisioning FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_provisioning ON tenant_provisioning;
CREATE POLICY p_tenant_provisioning ON tenant_provisioning
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_provisioning_step ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_provisioning_step FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_provisioning_step ON tenant_provisioning_step;
CREATE POLICY p_tenant_provisioning_step ON tenant_provisioning_step
    USING (EXISTS (
        SELECT 1 FROM tenant_provisioning p
        WHERE p.provisioning_id = tenant_provisioning_step.provisioning_id
    ))
    WITH CHECK (EXISTS (
        SELECT 1 FROM tenant_provisioning p
        WHERE p.provisioning_id = tenant_provisioning_step.provisioning_id
    ));

ALTER TABLE tenant_operation_lock ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_operation_lock FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_operation_lock ON tenant_operation_lock;
CREATE POLICY p_tenant_operation_lock ON tenant_operation_lock
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE idempotency_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE idempotency_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_idempotency_record ON idempotency_record;
CREATE POLICY p_idempotency_record ON idempotency_record
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );

ALTER TABLE tenant_suite_bootstrap ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_suite_bootstrap FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_tenant_suite_bootstrap ON tenant_suite_bootstrap;
CREATE POLICY p_tenant_suite_bootstrap ON tenant_suite_bootstrap
    USING (
        tenant_id = current_setting('app.tenant_id', true)
        OR (current_setting('app.tenant_id', true) = ''
            AND current_setting('app.platform_admin', true) = 'true')
    )
    WITH CHECK (
        tenant_id = current_setting('app.tenant_id', true)
        OR current_setting('app.platform_admin', true) = 'true'
    );
