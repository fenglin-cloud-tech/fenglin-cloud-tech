-- PostgreSQL 行级安全：客户域 P2 批次二「售后服务与工单」「渠道与经销」表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与 V100/V101 一致。

ALTER TABLE crm_service_engineer ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_service_engineer FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_service_engineer_tenant ON crm_service_engineer;
CREATE POLICY p_crm_service_engineer_tenant ON crm_service_engineer
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_service_contract ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_service_contract FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_service_contract_tenant ON crm_service_contract;
CREATE POLICY p_crm_service_contract_tenant ON crm_service_contract
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_service_maintenance_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_service_maintenance_plan FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_service_plan_tenant ON crm_service_maintenance_plan;
CREATE POLICY p_crm_service_plan_tenant ON crm_service_maintenance_plan
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_service_request ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_service_request FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_service_request_tenant ON crm_service_request;
CREATE POLICY p_crm_service_request_tenant ON crm_service_request
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_service_request_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_service_request_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_service_log_tenant ON crm_service_request_log;
CREATE POLICY p_crm_service_log_tenant ON crm_service_request_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_service_part_usage ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_service_part_usage FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_service_part_tenant ON crm_service_part_usage;
CREATE POLICY p_crm_service_part_tenant ON crm_service_part_usage
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_service_follow_up ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_service_follow_up FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_service_follow_tenant ON crm_service_follow_up;
CREATE POLICY p_crm_service_follow_tenant ON crm_service_follow_up
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_channel_dealer ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_channel_dealer FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_channel_dealer_tenant ON crm_channel_dealer;
CREATE POLICY p_crm_channel_dealer_tenant ON crm_channel_dealer
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_channel_policy ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_channel_policy FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_channel_policy_tenant ON crm_channel_policy;
CREATE POLICY p_crm_channel_policy_tenant ON crm_channel_policy
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_channel_policy_price ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_channel_policy_price FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_channel_price_tenant ON crm_channel_policy_price;
CREATE POLICY p_crm_channel_price_tenant ON crm_channel_policy_price
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_channel_rebate_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_channel_rebate_rule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_channel_rebate_rule_tenant ON crm_channel_rebate_rule;
CREATE POLICY p_crm_channel_rebate_rule_tenant ON crm_channel_rebate_rule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_channel_rebate_settlement ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_channel_rebate_settlement FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_channel_settlement_tenant ON crm_channel_rebate_settlement;
CREATE POLICY p_crm_channel_settlement_tenant ON crm_channel_rebate_settlement
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_channel_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_channel_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_channel_order_tenant ON crm_channel_order;
CREATE POLICY p_crm_channel_order_tenant ON crm_channel_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_channel_inventory_report ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_channel_inventory_report FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_channel_inventory_tenant ON crm_channel_inventory_report;
CREATE POLICY p_crm_channel_inventory_tenant ON crm_channel_inventory_report
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
