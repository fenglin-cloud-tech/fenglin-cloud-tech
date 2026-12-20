-- PostgreSQL 行级安全：MOM-02 车间执行、MOM-03 质量管理、MOM-04 设备与 TPM 新增业务表。
-- 与 V100 口径一致，对全部新表启用并强制 RLS，按 app.tenant_id 隔离。

ALTER TABLE mom_team ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_team FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_team_tenant ON mom_team;
CREATE POLICY p_mom_team_tenant ON mom_team
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_workstation ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_workstation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_workstation_tenant ON mom_workstation;
CREATE POLICY p_mom_workstation_tenant ON mom_workstation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_dispatch ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_dispatch FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_dispatch_tenant ON mom_dispatch;
CREATE POLICY p_mom_dispatch_tenant ON mom_dispatch
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_production_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_production_report FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_production_report_tenant ON mom_production_report;
CREATE POLICY p_mom_production_report_tenant ON mom_production_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_wip ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_wip FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_wip_tenant ON mom_wip;
CREATE POLICY p_mom_wip_tenant ON mom_wip
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_barcode ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_barcode FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_barcode_tenant ON mom_barcode;
CREATE POLICY p_mom_barcode_tenant ON mom_barcode
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_andon_call ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_andon_call FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_andon_call_tenant ON mom_andon_call;
CREATE POLICY p_mom_andon_call_tenant ON mom_andon_call
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_sampling_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_sampling_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_sampling_plan_tenant ON mom_sampling_plan;
CREATE POLICY p_mom_sampling_plan_tenant ON mom_sampling_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_inspection ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_inspection FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_inspection_tenant ON mom_inspection;
CREATE POLICY p_mom_inspection_tenant ON mom_inspection
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_inspection_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_inspection_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_inspection_item_tenant ON mom_inspection_item;
CREATE POLICY p_mom_inspection_item_tenant ON mom_inspection_item
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_ncr ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_ncr FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_ncr_tenant ON mom_ncr;
CREATE POLICY p_mom_ncr_tenant ON mom_ncr
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_8d_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_8d_report FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_8d_report_tenant ON mom_8d_report;
CREATE POLICY p_mom_8d_report_tenant ON mom_8d_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_traceability ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_traceability FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_traceability_tenant ON mom_traceability;
CREATE POLICY p_mom_traceability_tenant ON mom_traceability
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_spc_sample ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_spc_sample FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_spc_sample_tenant ON mom_spc_sample;
CREATE POLICY p_mom_spc_sample_tenant ON mom_spc_sample
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_equipment ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_equipment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_equipment_tenant ON mom_equipment;
CREATE POLICY p_mom_equipment_tenant ON mom_equipment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_equipment_check_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_equipment_check_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_equipment_check_plan_tenant ON mom_equipment_check_plan;
CREATE POLICY p_mom_equipment_check_plan_tenant ON mom_equipment_check_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_equipment_check_task ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_equipment_check_task FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_equipment_check_task_tenant ON mom_equipment_check_task;
CREATE POLICY p_mom_equipment_check_task_tenant ON mom_equipment_check_task
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_maintenance_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_maintenance_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_maintenance_order_tenant ON mom_maintenance_order;
CREATE POLICY p_mom_maintenance_order_tenant ON mom_maintenance_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_spare_part_issue ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_spare_part_issue FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_spare_part_issue_tenant ON mom_spare_part_issue;
CREATE POLICY p_mom_spare_part_issue_tenant ON mom_spare_part_issue
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_equipment_downtime ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_equipment_downtime FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_equipment_downtime_tenant ON mom_equipment_downtime;
CREATE POLICY p_mom_equipment_downtime_tenant ON mom_equipment_downtime
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_iot_reading ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_iot_reading FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_iot_reading_tenant ON mom_iot_reading;
CREATE POLICY p_mom_iot_reading_tenant ON mom_iot_reading
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
