-- PostgreSQL 行级安全：租户级套件安装/单元订阅/权益/开关表；平台级套件定义只读。
ALTER TABLE tenant_suite_install ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_suite_install FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_install_access ON tenant_suite_install;
CREATE POLICY p_suite_install_access ON tenant_suite_install
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE tenant_suite_install_step ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_suite_install_step FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_install_step_access ON tenant_suite_install_step;
CREATE POLICY p_suite_install_step_access ON tenant_suite_install_step
    USING (EXISTS (SELECT 1 FROM tenant_suite_install i WHERE i.install_id = tenant_suite_install_step.install_id))
    WITH CHECK (EXISTS (SELECT 1 FROM tenant_suite_install i WHERE i.install_id = tenant_suite_install_step.install_id));

ALTER TABLE tenant_unit_subscription ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_unit_subscription FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_unit_subscription_access ON tenant_unit_subscription;
CREATE POLICY p_unit_subscription_access ON tenant_unit_subscription
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE tenant_entitlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_entitlement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_entitlement_access ON tenant_entitlement;
CREATE POLICY p_entitlement_access ON tenant_entitlement
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE tenant_feature_flag ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_feature_flag FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_feature_flag_access ON tenant_feature_flag;
CREATE POLICY p_feature_flag_access ON tenant_feature_flag
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE tenant_provisioning ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_provisioning FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_provisioning_access ON tenant_provisioning;
CREATE POLICY p_provisioning_access ON tenant_provisioning
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');
