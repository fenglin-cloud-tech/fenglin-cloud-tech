-- PostgreSQL 行级安全：MRP 运行锁按租户隔离。
ALTER TABLE mom_mrp_run_lock ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_mrp_run_lock FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_mrp_run_lock_tenant ON mom_mrp_run_lock;
CREATE POLICY p_mom_mrp_run_lock_tenant ON mom_mrp_run_lock
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
