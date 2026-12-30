-- PostgreSQL 行级安全：费用报销单。租户上下文只能读写本租户数据，
-- 与 ExpenseController 中的 WHERE tenant_id = ? 形成双保险。

ALTER TABLE expense_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE expense_report FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_expense_report_tenant ON expense_report;
CREATE POLICY p_expense_report_tenant ON expense_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

-- P5：HCM 员工投影同样按租户隔离，避免跨租户读取员工组织与审批关系。
ALTER TABLE expense_employee_projection ENABLE ROW LEVEL SECURITY;
ALTER TABLE expense_employee_projection FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS p_expense_employee_projection_tenant ON expense_employee_projection;
CREATE POLICY p_expense_employee_projection_tenant ON expense_employee_projection
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
