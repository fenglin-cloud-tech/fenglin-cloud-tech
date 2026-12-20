-- PostgreSQL 行级安全：制造域全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与平台其他租户表保持一致。

ALTER TABLE mom_plant ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_plant FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_plant_tenant ON mom_plant;
CREATE POLICY p_mom_plant_tenant ON mom_plant
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_workshop ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_workshop FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_workshop_tenant ON mom_workshop;
CREATE POLICY p_mom_workshop_tenant ON mom_workshop
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_work_center ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_work_center FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_work_center_tenant ON mom_work_center;
CREATE POLICY p_mom_work_center_tenant ON mom_work_center
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_work_center_calendar ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_work_center_calendar FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_work_center_calendar_tenant ON mom_work_center_calendar;
CREATE POLICY p_mom_work_center_calendar_tenant ON mom_work_center_calendar
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_material ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_material FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_material_tenant ON mom_material;
CREATE POLICY p_mom_material_tenant ON mom_material
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_inventory ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_inventory FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_inventory_tenant ON mom_inventory;
CREATE POLICY p_mom_inventory_tenant ON mom_inventory
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_code_sequence ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_code_sequence FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_code_sequence_tenant ON mom_code_sequence;
CREATE POLICY p_mom_code_sequence_tenant ON mom_code_sequence
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_bom ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_bom FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_bom_tenant ON mom_bom;
CREATE POLICY p_mom_bom_tenant ON mom_bom
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_bom_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_bom_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_bom_line_tenant ON mom_bom_line;
CREATE POLICY p_mom_bom_line_tenant ON mom_bom_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_routing ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_routing FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_routing_tenant ON mom_routing;
CREATE POLICY p_mom_routing_tenant ON mom_routing
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_routing_operation ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_routing_operation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_routing_operation_tenant ON mom_routing_operation;
CREATE POLICY p_mom_routing_operation_tenant ON mom_routing_operation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_operation_parameter ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_operation_parameter FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_operation_parameter_tenant ON mom_operation_parameter;
CREATE POLICY p_mom_operation_parameter_tenant ON mom_operation_parameter
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_ecn ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_ecn FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_ecn_tenant ON mom_ecn;
CREATE POLICY p_mom_ecn_tenant ON mom_ecn
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_ecn_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_ecn_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_ecn_line_tenant ON mom_ecn_line;
CREATE POLICY p_mom_ecn_line_tenant ON mom_ecn_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_mps ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_mps FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_mps_tenant ON mom_mps;
CREATE POLICY p_mom_mps_tenant ON mom_mps
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_mps_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_mps_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_mps_line_tenant ON mom_mps_line;
CREATE POLICY p_mom_mps_line_tenant ON mom_mps_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_mrp_run ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_mrp_run FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_mrp_run_tenant ON mom_mrp_run;
CREATE POLICY p_mom_mrp_run_tenant ON mom_mrp_run
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_mrp_demand ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_mrp_demand FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_mrp_demand_tenant ON mom_mrp_demand;
CREATE POLICY p_mom_mrp_demand_tenant ON mom_mrp_demand
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_planned_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_planned_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_planned_order_tenant ON mom_planned_order;
CREATE POLICY p_mom_planned_order_tenant ON mom_planned_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_capacity_load ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_capacity_load FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_capacity_load_tenant ON mom_capacity_load;
CREATE POLICY p_mom_capacity_load_tenant ON mom_capacity_load
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_schedule ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_schedule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_schedule_tenant ON mom_schedule;
CREATE POLICY p_mom_schedule_tenant ON mom_schedule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_production_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_production_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_production_order_tenant ON mom_production_order;
CREATE POLICY p_mom_production_order_tenant ON mom_production_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE mom_production_order_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE mom_production_order_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_mom_production_order_line_tenant ON mom_production_order_line;
CREATE POLICY p_mom_production_order_line_tenant ON mom_production_order_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
