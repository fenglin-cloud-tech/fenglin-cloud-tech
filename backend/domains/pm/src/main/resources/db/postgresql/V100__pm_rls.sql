-- PostgreSQL 行级安全：项目域全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE pm_project ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_project FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_project_tenant ON pm_project;
CREATE POLICY p_pm_project_tenant ON pm_project
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_project_charter ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_project_charter FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_project_charter_tenant ON pm_project_charter;
CREATE POLICY p_pm_project_charter_tenant ON pm_project_charter
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_wbs_node ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_wbs_node FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_wbs_node_tenant ON pm_wbs_node;
CREATE POLICY p_pm_wbs_node_tenant ON pm_wbs_node
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_task FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_task_tenant ON pm_task;
CREATE POLICY p_pm_task_tenant ON pm_task
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_milestone ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_milestone FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_milestone_tenant ON pm_milestone;
CREATE POLICY p_pm_milestone_tenant ON pm_milestone
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_dependency ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_dependency FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_dependency_tenant ON pm_dependency;
CREATE POLICY p_pm_dependency_tenant ON pm_dependency
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_baseline ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_baseline FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_baseline_tenant ON pm_baseline;
CREATE POLICY p_pm_baseline_tenant ON pm_baseline
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_baseline_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_baseline_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_baseline_item_tenant ON pm_baseline_item;
CREATE POLICY p_pm_baseline_item_tenant ON pm_baseline_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_resource_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_resource_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_resource_plan_tenant ON pm_resource_plan;
CREATE POLICY p_pm_resource_plan_tenant ON pm_resource_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_project_budget ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_project_budget FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_project_budget_tenant ON pm_project_budget;
CREATE POLICY p_pm_project_budget_tenant ON pm_project_budget
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_timesheet ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_timesheet FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_timesheet_tenant ON pm_timesheet;
CREATE POLICY p_pm_timesheet_tenant ON pm_timesheet
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_timesheet_entry ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_timesheet_entry FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_timesheet_entry_tenant ON pm_timesheet_entry;
CREATE POLICY p_pm_timesheet_entry_tenant ON pm_timesheet_entry
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_issue ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_issue FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_issue_tenant ON pm_issue;
CREATE POLICY p_pm_issue_tenant ON pm_issue
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_change_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_change_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_change_request_tenant ON pm_change_request;
CREATE POLICY p_pm_change_request_tenant ON pm_change_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_cost_entry ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_cost_entry FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_cost_entry_tenant ON pm_cost_entry;
CREATE POLICY p_pm_cost_entry_tenant ON pm_cost_entry
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_revenue ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_revenue FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_revenue_tenant ON pm_revenue;
CREATE POLICY p_pm_revenue_tenant ON pm_revenue
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_invoice_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_invoice_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_invoice_plan_tenant ON pm_invoice_plan;
CREATE POLICY p_pm_invoice_plan_tenant ON pm_invoice_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
