-- PostgreSQL 行级安全：应收应付（往来单位、发票、收付款、核销、催收）按租户隔离。
-- 与业务层 WHERE tenant_id = ? 形成双保险；策略与 V100__rls.sql 保持一致。

ALTER TABLE fin_business_partner ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_business_partner FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_business_partner_tenant ON fin_business_partner;
CREATE POLICY p_fin_business_partner_tenant ON fin_business_partner
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_ar_invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_ar_invoice FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_ar_invoice_tenant ON fin_ar_invoice;
CREATE POLICY p_fin_ar_invoice_tenant ON fin_ar_invoice
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_ar_receipt ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_ar_receipt FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_ar_receipt_tenant ON fin_ar_receipt;
CREATE POLICY p_fin_ar_receipt_tenant ON fin_ar_receipt
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_ar_allocation ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_ar_allocation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_ar_allocation_tenant ON fin_ar_allocation;
CREATE POLICY p_fin_ar_allocation_tenant ON fin_ar_allocation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_ar_dunning ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_ar_dunning FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_ar_dunning_tenant ON fin_ar_dunning;
CREATE POLICY p_fin_ar_dunning_tenant ON fin_ar_dunning
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_ap_invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_ap_invoice FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_ap_invoice_tenant ON fin_ap_invoice;
CREATE POLICY p_fin_ap_invoice_tenant ON fin_ap_invoice
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_ap_payment ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_ap_payment FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_ap_payment_tenant ON fin_ap_payment;
CREATE POLICY p_fin_ap_payment_tenant ON fin_ap_payment
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));

ALTER TABLE fin_ap_allocation ENABLE ROW LEVEL SECURITY;
ALTER TABLE fin_ap_allocation FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_fin_ap_allocation_tenant ON fin_ap_allocation;
CREATE POLICY p_fin_ap_allocation_tenant ON fin_ap_allocation
    USING (tenant_id = current_setting('app.tenant_id', true))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
