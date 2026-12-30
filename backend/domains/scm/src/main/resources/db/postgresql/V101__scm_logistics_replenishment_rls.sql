-- PostgreSQL 行级安全：供应链 SCM-04 物流与运输、SCM-05 需求计划与补货全部业务表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与 V100__scm_rls.sql 保持一致。

ALTER TABLE scm_carrier ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_carrier FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_carrier_tenant ON scm_carrier;
CREATE POLICY p_scm_carrier_tenant ON scm_carrier
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_carrier_lane ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_carrier_lane FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_carrier_lane_tenant ON scm_carrier_lane;
CREATE POLICY p_scm_carrier_lane_tenant ON scm_carrier_lane
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_transport_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_transport_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_transport_plan_tenant ON scm_transport_plan;
CREATE POLICY p_scm_transport_plan_tenant ON scm_transport_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_transport_plan_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_transport_plan_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_transport_plan_line_tenant ON scm_transport_plan_line;
CREATE POLICY p_scm_transport_plan_line_tenant ON scm_transport_plan_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_shipment ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_shipment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_shipment_tenant ON scm_shipment;
CREATE POLICY p_scm_shipment_tenant ON scm_shipment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_shipment_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_shipment_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_shipment_line_tenant ON scm_shipment_line;
CREATE POLICY p_scm_shipment_line_tenant ON scm_shipment_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_shipment_track ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_shipment_track FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_shipment_track_tenant ON scm_shipment_track;
CREATE POLICY p_scm_shipment_track_tenant ON scm_shipment_track
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_settlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_settlement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_settlement_tenant ON scm_freight_settlement;
CREATE POLICY p_scm_freight_settlement_tenant ON scm_freight_settlement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_freight_settlement_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_freight_settlement_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_freight_settlement_line_tenant ON scm_freight_settlement_line;
CREATE POLICY p_scm_freight_settlement_line_tenant ON scm_freight_settlement_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_transport_exception ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_transport_exception FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_transport_exception_tenant ON scm_transport_exception;
CREATE POLICY p_scm_transport_exception_tenant ON scm_transport_exception
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_demand_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_demand_history FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_demand_history_tenant ON scm_demand_history;
CREATE POLICY p_scm_demand_history_tenant ON scm_demand_history
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_demand_forecast ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_demand_forecast FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_demand_forecast_tenant ON scm_demand_forecast;
CREATE POLICY p_scm_demand_forecast_tenant ON scm_demand_forecast
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_demand_forecast_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_demand_forecast_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_demand_forecast_line_tenant ON scm_demand_forecast_line;
CREATE POLICY p_scm_demand_forecast_line_tenant ON scm_demand_forecast_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_safety_stock_policy ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_safety_stock_policy FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_safety_stock_policy_tenant ON scm_safety_stock_policy;
CREATE POLICY p_scm_safety_stock_policy_tenant ON scm_safety_stock_policy
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_replenishment_policy ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_replenishment_policy FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_replenishment_policy_tenant ON scm_replenishment_policy;
CREATE POLICY p_scm_replenishment_policy_tenant ON scm_replenishment_policy
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_replenishment_suggestion ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_replenishment_suggestion FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_replenishment_suggestion_tenant ON scm_replenishment_suggestion;
CREATE POLICY p_scm_replenishment_suggestion_tenant ON scm_replenishment_suggestion
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE scm_shortage_alert ENABLE ROW LEVEL SECURITY;
ALTER TABLE scm_shortage_alert FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_scm_shortage_alert_tenant ON scm_shortage_alert;
CREATE POLICY p_scm_shortage_alert_tenant ON scm_shortage_alert
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
