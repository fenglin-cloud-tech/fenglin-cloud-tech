-- PostgreSQL 行级安全：套件工厂为平台级控制面（无 tenant_id）。
-- 仅平台管理员上下文（app.platform_admin=true）可读写；服务账号以数据库角色白名单另行授权，
-- 与设计 01 §8「平台级表不启用 RLS 但启用平台管理员 + 服务账号白名单策略」一致。

ALTER TABLE suite_bundle ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_bundle FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_bundle ON suite_bundle;
CREATE POLICY p_suite_bundle ON suite_bundle
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_bundle_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_bundle_version FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_bundle_version ON suite_bundle_version;
CREATE POLICY p_suite_bundle_version ON suite_bundle_version
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_bundle_object ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_bundle_object FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_bundle_object ON suite_bundle_object;
CREATE POLICY p_suite_bundle_object ON suite_bundle_object
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_import_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_import_task FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_import_task ON suite_import_task;
CREATE POLICY p_suite_import_task ON suite_import_task
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_upload ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_upload FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_upload ON suite_upload;
CREATE POLICY p_suite_upload ON suite_upload
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_dry_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_dry_run FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_dry_run ON suite_dry_run;
CREATE POLICY p_suite_dry_run ON suite_dry_run
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_trusted_key ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_trusted_key FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_trusted_key ON suite_trusted_key;
CREATE POLICY p_suite_trusted_key ON suite_trusted_key
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_market_entry ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_market_entry FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_market_entry ON suite_market_entry;
CREATE POLICY p_suite_market_entry ON suite_market_entry
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_review ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_review FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_review ON suite_review;
CREATE POLICY p_suite_review ON suite_review
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');

ALTER TABLE suite_export_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE suite_export_task FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_suite_export_task ON suite_export_task;
CREATE POLICY p_suite_export_task ON suite_export_task
    USING (current_setting('app.platform_admin', true) = 'true')
    WITH CHECK (current_setting('app.platform_admin', true) = 'true');
