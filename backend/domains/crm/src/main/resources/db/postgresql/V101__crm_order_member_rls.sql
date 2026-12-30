-- PostgreSQL 行级安全：客户域订单与履约、会员与营销表按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与 V100__crm_rls.sql 一致。

ALTER TABLE crm_sales_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_sales_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_sales_order_tenant ON crm_sales_order;
CREATE POLICY p_crm_sales_order_tenant ON crm_sales_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_sales_order_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_sales_order_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_sales_order_line_tenant ON crm_sales_order_line;
CREATE POLICY p_crm_sales_order_line_tenant ON crm_sales_order_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_order_shipment ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_order_shipment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_order_shipment_tenant ON crm_order_shipment;
CREATE POLICY p_crm_order_shipment_tenant ON crm_order_shipment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_order_shipment_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_order_shipment_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_order_shipment_line_tenant ON crm_order_shipment_line;
CREATE POLICY p_crm_order_shipment_line_tenant ON crm_order_shipment_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_order_return ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_order_return FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_order_return_tenant ON crm_order_return;
CREATE POLICY p_crm_order_return_tenant ON crm_order_return
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_order_return_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_order_return_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_order_return_line_tenant ON crm_order_return_line;
CREATE POLICY p_crm_order_return_line_tenant ON crm_order_return_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_order_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_order_payment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_order_payment_tenant ON crm_order_payment;
CREATE POLICY p_crm_order_payment_tenant ON crm_order_payment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_order_invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_order_invoice FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_order_invoice_tenant ON crm_order_invoice;
CREATE POLICY p_crm_order_invoice_tenant ON crm_order_invoice
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_member_level ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_member_level FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_member_level_tenant ON crm_member_level;
CREATE POLICY p_crm_member_level_tenant ON crm_member_level
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_member ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_member FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_member_tenant ON crm_member;
CREATE POLICY p_crm_member_tenant ON crm_member
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_member_points_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_member_points_ledger FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_member_points_ledger_tenant ON crm_member_points_ledger;
CREATE POLICY p_crm_member_points_ledger_tenant ON crm_member_points_ledger
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_coupon ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_coupon FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_coupon_tenant ON crm_coupon;
CREATE POLICY p_crm_coupon_tenant ON crm_coupon
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_member_segment ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_member_segment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_member_segment_tenant ON crm_member_segment;
CREATE POLICY p_crm_member_segment_tenant ON crm_member_segment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_campaign ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_campaign FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_campaign_tenant ON crm_campaign;
CREATE POLICY p_crm_campaign_tenant ON crm_campaign
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_campaign_member ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_campaign_member FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_campaign_member_tenant ON crm_campaign_member;
CREATE POLICY p_crm_campaign_member_tenant ON crm_campaign_member
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_campaign_metric ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_campaign_metric FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_campaign_metric_tenant ON crm_campaign_metric;
CREATE POLICY p_crm_campaign_metric_tenant ON crm_campaign_metric
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_marketing_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_marketing_event FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_marketing_event_tenant ON crm_marketing_event;
CREATE POLICY p_crm_marketing_event_tenant ON crm_marketing_event
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
