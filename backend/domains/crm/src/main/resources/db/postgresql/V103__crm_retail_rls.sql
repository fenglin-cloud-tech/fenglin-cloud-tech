-- PostgreSQL 行级安全：零售 P0 扩展（门店与收银台、班次、POS 收银、促销、全渠道、库存对账）。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略口径与 V100/V101/V102 一致。

ALTER TABLE crm_retail_store ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_retail_store FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_retail_store_tenant ON crm_retail_store;
CREATE POLICY p_crm_retail_store_tenant ON crm_retail_store
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_retail_register ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_retail_register FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_retail_register_tenant ON crm_retail_register;
CREATE POLICY p_crm_retail_register_tenant ON crm_retail_register
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_pos_shift ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_pos_shift FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_pos_shift_tenant ON crm_pos_shift;
CREATE POLICY p_crm_pos_shift_tenant ON crm_pos_shift
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_pos_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_pos_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_pos_order_tenant ON crm_pos_order;
CREATE POLICY p_crm_pos_order_tenant ON crm_pos_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_pos_order_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_pos_order_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_pos_order_line_tenant ON crm_pos_order_line;
CREATE POLICY p_crm_pos_order_line_tenant ON crm_pos_order_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_pos_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_pos_payment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_pos_payment_tenant ON crm_pos_payment;
CREATE POLICY p_crm_pos_payment_tenant ON crm_pos_payment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_pos_refund ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_pos_refund FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_pos_refund_tenant ON crm_pos_refund;
CREATE POLICY p_crm_pos_refund_tenant ON crm_pos_refund
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_pos_refund_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_pos_refund_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_pos_refund_line_tenant ON crm_pos_refund_line;
CREATE POLICY p_crm_pos_refund_line_tenant ON crm_pos_refund_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_pos_dayclose ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_pos_dayclose FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_pos_dayclose_tenant ON crm_pos_dayclose;
CREATE POLICY p_crm_pos_dayclose_tenant ON crm_pos_dayclose
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_promo_campaign ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_promo_campaign FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_promo_campaign_tenant ON crm_promo_campaign;
CREATE POLICY p_crm_promo_campaign_tenant ON crm_promo_campaign
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_promo_rule ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_promo_rule FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_promo_rule_tenant ON crm_promo_rule;
CREATE POLICY p_crm_promo_rule_tenant ON crm_promo_rule
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_promo_allocation ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_promo_allocation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_promo_allocation_tenant ON crm_promo_allocation;
CREATE POLICY p_crm_promo_allocation_tenant ON crm_promo_allocation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_price_calc_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_price_calc_log FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_price_calc_log_tenant ON crm_price_calc_log;
CREATE POLICY p_crm_price_calc_log_tenant ON crm_price_calc_log
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_omni_channel ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_omni_channel FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_omni_channel_tenant ON crm_omni_channel;
CREATE POLICY p_crm_omni_channel_tenant ON crm_omni_channel
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_omni_order ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_omni_order FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_omni_order_tenant ON crm_omni_order;
CREATE POLICY p_crm_omni_order_tenant ON crm_omni_order
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_omni_order_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_omni_order_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_omni_order_line_tenant ON crm_omni_order_line;
CREATE POLICY p_crm_omni_order_line_tenant ON crm_omni_order_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_omni_split ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_omni_split FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_omni_split_tenant ON crm_omni_split;
CREATE POLICY p_crm_omni_split_tenant ON crm_omni_split
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_omni_fulfillment ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_omni_fulfillment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_omni_fulfillment_tenant ON crm_omni_fulfillment;
CREATE POLICY p_crm_omni_fulfillment_tenant ON crm_omni_fulfillment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_omni_fulfillment_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_omni_fulfillment_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_omni_fulfillment_line_tenant ON crm_omni_fulfillment_line;
CREATE POLICY p_crm_omni_fulfillment_line_tenant ON crm_omni_fulfillment_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_omni_pickup ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_omni_pickup FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_omni_pickup_tenant ON crm_omni_pickup;
CREATE POLICY p_crm_omni_pickup_tenant ON crm_omni_pickup
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_retail_inventory ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_retail_inventory FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_retail_inventory_tenant ON crm_retail_inventory;
CREATE POLICY p_crm_retail_inventory_tenant ON crm_retail_inventory
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_retail_inventory_recon ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_retail_inventory_recon FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_retail_recon_tenant ON crm_retail_inventory_recon;
CREATE POLICY p_crm_retail_recon_tenant ON crm_retail_inventory_recon
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE crm_retail_inventory_recon_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE crm_retail_inventory_recon_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_crm_retail_recon_line_tenant ON crm_retail_inventory_recon_line;
CREATE POLICY p_crm_retail_recon_line_tenant ON crm_retail_inventory_recon_line
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
