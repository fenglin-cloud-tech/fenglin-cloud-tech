-- PostgreSQL 行级安全：物流运输闭环 MVP（SCM-V01a/V01b/V02/V03）全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与 V100/V101 保持一致。

ALTER TABLE scm_tms_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_order_tenant ON scm_tms_order;
CREATE POLICY p_scm_tms_order_tenant ON scm_tms_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_order_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_order_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_order_line_tenant ON scm_tms_order_line;
CREATE POLICY p_scm_tms_order_line_tenant ON scm_tms_order_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_vehicle ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_vehicle FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_vehicle_tenant ON scm_tms_vehicle;
CREATE POLICY p_scm_tms_vehicle_tenant ON scm_tms_vehicle
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_driver_shift ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_driver_shift FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_driver_shift_tenant ON scm_tms_driver_shift;
CREATE POLICY p_scm_tms_driver_shift_tenant ON scm_tms_driver_shift
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_dispatch ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_dispatch FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_dispatch_tenant ON scm_tms_dispatch;
CREATE POLICY p_scm_tms_dispatch_tenant ON scm_tms_dispatch
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_occupancy ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_occupancy FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_occupancy_tenant ON scm_tms_occupancy;
CREATE POLICY p_scm_tms_occupancy_tenant ON scm_tms_occupancy
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_dispatch_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_dispatch_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_dispatch_line_tenant ON scm_tms_dispatch_line;
CREATE POLICY p_scm_tms_dispatch_line_tenant ON scm_tms_dispatch_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_route ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_route FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_route_tenant ON scm_tms_route;
CREATE POLICY p_scm_tms_route_tenant ON scm_tms_route
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_route_stop ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_route_stop FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_route_stop_tenant ON scm_tms_route_stop;
CREATE POLICY p_scm_tms_route_stop_tenant ON scm_tms_route_stop
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_segment ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_segment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_segment_tenant ON scm_tms_segment;
CREATE POLICY p_scm_tms_segment_tenant ON scm_tms_segment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_position ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_position FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_position_tenant ON scm_tms_position;
CREATE POLICY p_scm_tms_position_tenant ON scm_tms_position
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_geofence ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_geofence FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_geofence_tenant ON scm_tms_geofence;
CREATE POLICY p_scm_tms_geofence_tenant ON scm_tms_geofence
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_alert ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_alert FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_alert_tenant ON scm_tms_alert;
CREATE POLICY p_scm_tms_alert_tenant ON scm_tms_alert
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_tms_temperature ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_tms_temperature FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_tms_temperature_tenant ON scm_tms_temperature;
CREATE POLICY p_scm_tms_temperature_tenant ON scm_tms_temperature
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_rule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_rule_tenant ON scm_freight_rule;
CREATE POLICY p_scm_freight_rule_tenant ON scm_freight_rule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_rate ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_rate FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_rate_tenant ON scm_freight_rate;
CREATE POLICY p_scm_freight_rate_tenant ON scm_freight_rate
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_surcharge ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_surcharge FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_surcharge_tenant ON scm_freight_surcharge;
CREATE POLICY p_scm_freight_surcharge_tenant ON scm_freight_surcharge
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_calc ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_calc FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_calc_tenant ON scm_freight_calc;
CREATE POLICY p_scm_freight_calc_tenant ON scm_freight_calc
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_calc_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_calc_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_calc_line_tenant ON scm_freight_calc_line;
CREATE POLICY p_scm_freight_calc_line_tenant ON scm_freight_calc_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_recon ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_recon FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_recon_tenant ON scm_freight_recon;
CREATE POLICY p_scm_freight_recon_tenant ON scm_freight_recon
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_recon_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_recon_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_recon_line_tenant ON scm_freight_recon_line;
CREATE POLICY p_scm_freight_recon_line_tenant ON scm_freight_recon_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
