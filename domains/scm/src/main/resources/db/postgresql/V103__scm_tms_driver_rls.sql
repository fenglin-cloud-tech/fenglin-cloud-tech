-- 司机主数据（V9）租户隔离：PostgreSQL 逐表启用并强制行级安全，与应用层 tenant_id 过滤双保险。
-- 与 V100/V101/V102 口径一致；新增迁移避免改写已应用的 Flyway 脚本。

ALTER TABLE scm_tms_driver ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_driver FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_driver_tenant ON scm_tms_driver;
CREATE POLICY p_scm_tms_driver_tenant ON scm_tms_driver
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
