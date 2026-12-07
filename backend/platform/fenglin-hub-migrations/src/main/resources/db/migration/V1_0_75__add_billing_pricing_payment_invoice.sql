-- B2：计费域补齐（套餐项单价、缴费流水、账单发票状态）。
-- 设计口径：
--   1) hub_package_item.unit_price 用于超额用量计价，numeric(18,4) 与账单明细单价精度一致；
--   2) hub_bill_payment 记录每次缴费，账单状态由缴费累计金额推导，不做覆盖写；
--   3) hub_bill.invoice_status 仅供展示/人工维护，取值 NOT_ISSUED / ISSUED / VOID；
--   4) 两张表沿用租户 + 平台双策略 RLS 范式，应用角色 fl_app、平台角色 fl_platform_role 均授权。
SET search_path TO fenglin_hub, public;

-- ---------------------------------------------------------------------------
-- 1. 套餐项单价
-- ---------------------------------------------------------------------------
ALTER TABLE hub_package_item
    ADD COLUMN IF NOT EXISTS unit_price numeric(18,4) NOT NULL DEFAULT 0;

COMMENT ON COLUMN hub_package_item.unit_price IS '超额用量单价（每单位），0 表示不按量计费';

-- ---------------------------------------------------------------------------
-- 2. 缴费流水
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hub_bill_payment (
    id         bigint        NOT NULL,
    tenant_id  bigint        NOT NULL,
    bill_id    bigint        NOT NULL REFERENCES hub_bill (id),
    payment_no varchar(64)   NOT NULL,
    amount     numeric(18,2) NOT NULL,
    method     varchar(32)   NOT NULL DEFAULT 'BANK_TRANSFER',
    paid_at    timestamptz   NOT NULL DEFAULT now(),
    remark     varchar(512),
    created_by bigint,
    created_at timestamptz   NOT NULL DEFAULT now(),
    updated_by bigint,
    updated_at timestamptz   NOT NULL DEFAULT now(),
    deleted    smallint      NOT NULL DEFAULT 0,
    version    integer       NOT NULL DEFAULT 0,
    CONSTRAINT pk_hub_bill_payment PRIMARY KEY (id),
    CONSTRAINT uk_hub_bill_payment_no UNIQUE (tenant_id, payment_no),
    CONSTRAINT ck_hub_bill_payment_amount CHECK (amount > 0)
);

CREATE INDEX IF NOT EXISTS idx_hub_bill_payment_bill
    ON hub_bill_payment (tenant_id, bill_id);

DROP TRIGGER IF EXISTS trg_hub_bill_payment_updated_at ON hub_bill_payment;
CREATE TRIGGER trg_hub_bill_payment_updated_at BEFORE UPDATE ON hub_bill_payment
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

ALTER TABLE hub_bill_payment ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS p_hub_bill_payment_tenant ON hub_bill_payment;
CREATE POLICY p_hub_bill_payment_tenant ON hub_bill_payment
    USING (tenant_id = current_tenant_id())
    WITH CHECK (tenant_id = current_tenant_id());
DROP POLICY IF EXISTS p_hub_bill_payment_platform ON hub_bill_payment;
CREATE POLICY p_hub_bill_payment_platform ON hub_bill_payment
    FOR ALL TO fl_platform_role USING (true) WITH CHECK (true);

GRANT SELECT, INSERT, UPDATE, DELETE ON hub_bill_payment TO fl_app, fl_platform_role;

COMMENT ON TABLE hub_bill_payment IS '账单缴费流水，累计金额决定账单 PENDING/PARTIAL/PAID 状态';

-- ---------------------------------------------------------------------------
-- 3. 账单发票状态
-- ---------------------------------------------------------------------------
ALTER TABLE hub_bill
    ADD COLUMN IF NOT EXISTS invoice_status varchar(32) NOT NULL DEFAULT 'NOT_ISSUED';

ALTER TABLE hub_bill
    DROP CONSTRAINT IF EXISTS ck_hub_bill_invoice_status;
ALTER TABLE hub_bill
    ADD CONSTRAINT ck_hub_bill_invoice_status
        CHECK (invoice_status IN ('NOT_ISSUED', 'ISSUED', 'VOID'));

COMMENT ON COLUMN hub_bill.invoice_status IS '发票状态：NOT_ISSUED 未开票 / ISSUED 已开票 / VOID 作废';
