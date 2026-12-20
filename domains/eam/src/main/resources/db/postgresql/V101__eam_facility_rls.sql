-- PostgreSQL 行级安全：固定资产 P2 批次三「设施与空间」全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与 V100 一致。

ALTER TABLE eam_building ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_building FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_building_tenant ON eam_building;
CREATE POLICY p_eam_building_tenant ON eam_building
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_floor ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_floor FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_floor_tenant ON eam_floor;
CREATE POLICY p_eam_floor_tenant ON eam_floor
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_room ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_room FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_room_tenant ON eam_room;
CREATE POLICY p_eam_room_tenant ON eam_room
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_workstation ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_workstation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_workstation_tenant ON eam_workstation;
CREATE POLICY p_eam_workstation_tenant ON eam_workstation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_meeting_room ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_meeting_room FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_meeting_room_tenant ON eam_meeting_room;
CREATE POLICY p_eam_meeting_room_tenant ON eam_meeting_room
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_room_booking ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_room_booking FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_room_booking_tenant ON eam_room_booking;
CREATE POLICY p_eam_room_booking_tenant ON eam_room_booking
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_access_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_access_rule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_access_rule_tenant ON eam_access_rule;
CREATE POLICY p_eam_access_rule_tenant ON eam_access_rule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_access_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_access_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_access_record_tenant ON eam_access_record;
CREATE POLICY p_eam_access_record_tenant ON eam_access_record
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_visitor ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_visitor FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_visitor_tenant ON eam_visitor;
CREATE POLICY p_eam_visitor_tenant ON eam_visitor
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_energy_meter ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_energy_meter FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_energy_meter_tenant ON eam_energy_meter;
CREATE POLICY p_eam_energy_meter_tenant ON eam_energy_meter
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_energy_reading ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_energy_reading FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_energy_reading_tenant ON eam_energy_reading;
CREATE POLICY p_eam_energy_reading_tenant ON eam_energy_reading
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_energy_allocation ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_energy_allocation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_energy_allocation_tenant ON eam_energy_allocation;
CREATE POLICY p_eam_energy_allocation_tenant ON eam_energy_allocation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE eam_facility_work_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE eam_facility_work_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_eam_facility_work_order_tenant ON eam_facility_work_order;
CREATE POLICY p_eam_facility_work_order_tenant ON eam_facility_work_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
