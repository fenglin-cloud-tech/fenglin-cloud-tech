-- PostgreSQL 行级安全：施工进度计量相关表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与项目域既有租户表保持一致。

ALTER TABLE pm_boq_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_boq_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_boq_item_tenant ON pm_boq_item;
CREATE POLICY p_pm_boq_item_tenant ON pm_boq_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_wbs_progress_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_wbs_progress_report FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_wbs_progress_tenant ON pm_wbs_progress_report;
CREATE POLICY p_pm_wbs_progress_tenant ON pm_wbs_progress_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_visual_progress ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_visual_progress FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_visual_progress_tenant ON pm_visual_progress;
CREATE POLICY p_pm_visual_progress_tenant ON pm_visual_progress
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_change_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_change_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_change_order_tenant ON pm_change_order;
CREATE POLICY p_pm_change_order_tenant ON pm_change_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_measurement_sheet ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_measurement_sheet FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_measurement_sheet_tenant ON pm_measurement_sheet;
CREATE POLICY p_pm_measurement_sheet_tenant ON pm_measurement_sheet
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_measurement_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_measurement_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_measurement_line_tenant ON pm_measurement_line;
CREATE POLICY p_pm_measurement_line_tenant ON pm_measurement_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_subcontract ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_subcontract FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_subcontract_tenant ON pm_subcontract;
CREATE POLICY p_pm_subcontract_tenant ON pm_subcontract
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_subcontract_measurement ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_subcontract_measurement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_sub_measure_tenant ON pm_subcontract_measurement;
CREATE POLICY p_pm_sub_measure_tenant ON pm_subcontract_measurement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE pm_subcontract_settlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE pm_subcontract_settlement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_pm_sub_settle_tenant ON pm_subcontract_settlement;
CREATE POLICY p_pm_sub_settle_tenant ON pm_subcontract_settlement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
