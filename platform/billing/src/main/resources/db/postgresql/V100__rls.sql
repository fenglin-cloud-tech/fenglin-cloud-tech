-- PostgreSQL 行级安全：计费库租户级表。
-- 平台级目录（product/plan/plan_version/plan_meter/plan_unit/plan_entitlement）不加 RLS，
-- 由接口权限点（admin.billing.*）约束；租户事实表按 app.tenant_id 隔离。

ALTER TABLE subscription ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_subscription_access ON subscription;
CREATE POLICY p_subscription_access ON subscription
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE subscription_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription_item FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_subscription_item_access ON subscription_item;
CREATE POLICY p_subscription_item_access ON subscription_item
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE subscription_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription_event FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_subscription_event_access ON subscription_event;
CREATE POLICY p_subscription_event_access ON subscription_event
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE subscription_change ENABLE ROW LEVEL SECURITY;
ALTER TABLE subscription_change FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_subscription_change_access ON subscription_change;
CREATE POLICY p_subscription_change_access ON subscription_change
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE billing_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE billing_account FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_billing_account_access ON billing_account;
CREATE POLICY p_billing_account_access ON billing_account
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE usage_meter ENABLE ROW LEVEL SECURITY;
ALTER TABLE usage_meter FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_usage_meter_access ON usage_meter;
CREATE POLICY p_usage_meter_access ON usage_meter
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE usage_rollup ENABLE ROW LEVEL SECURITY;
ALTER TABLE usage_rollup FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_usage_rollup_access ON usage_rollup;
CREATE POLICY p_usage_rollup_access ON usage_rollup
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE bill ENABLE ROW LEVEL SECURITY;
ALTER TABLE bill FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bill_access ON bill;
CREATE POLICY p_bill_access ON bill
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE payment_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_record FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_payment_record_access ON payment_record;
CREATE POLICY p_payment_record_access ON payment_record
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE billing_invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE billing_invoice FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_billing_invoice_access ON billing_invoice;
CREATE POLICY p_billing_invoice_access ON billing_invoice
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR (current_setting('app.tenant_id', true) = ''
               AND current_setting('app.platform_admin', true) = 'true'))
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'true');

ALTER TABLE bill_line ENABLE ROW LEVEL SECURITY;
ALTER TABLE bill_line FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_bill_line_access ON bill_line;
CREATE POLICY p_bill_line_access ON bill_line
    USING (EXISTS (SELECT 1 FROM bill b WHERE b.bill_id = bill_line.bill_id))
    WITH CHECK (EXISTS (SELECT 1 FROM bill b WHERE b.bill_id = bill_line.bill_id));
