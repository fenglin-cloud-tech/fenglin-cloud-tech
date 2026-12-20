-- 计费商用化：按量阶梯价、比例折算/调整账单、退款、在线支付、金税开票扩展、套餐配额。
-- 迁移只增不改：既有 V1–V3 的表结构保持兼容，新增列均允许空值。

-- ---------------------------------------------------------------- 按量阶梯价

ALTER TABLE plan_meter ADD COLUMN tiers_json VARCHAR(2000);

-- ---------------------------------------------------------------- 套餐配额

CREATE TABLE plan_quota (
    plan_code   VARCHAR(32) NOT NULL,
    version     INT         NOT NULL,
    quota_key   VARCHAR(32) NOT NULL,
    quota_value BIGINT      NOT NULL,
    quota_unit  VARCHAR(16) NOT NULL,
    PRIMARY KEY (plan_code, version, quota_key)
);

INSERT INTO plan_quota (plan_code, version, quota_key, quota_value, quota_unit) VALUES
 ('BASIC', 1, 'apiQps', 120, 'QPS'),
 ('BASIC', 1, 'storageGb', 100, 'GB'),
 ('BASIC', 1, 'exportRows', 50000, 'ROW'),
 ('BASIC', 1, 'eventPushes', 0, 'COUNT'),
 ('PRO', 1, 'apiQps', 500, 'QPS'),
 ('PRO', 1, 'storageGb', 500, 'GB'),
 ('PRO', 1, 'exportRows', 200000, 'ROW'),
 ('PRO', 1, 'eventPushes', 100000, 'COUNT'),
 ('ULTIMATE', 1, 'apiQps', 2000, 'QPS'),
 ('ULTIMATE', 1, 'storageGb', 2000, 'GB'),
 ('ULTIMATE', 1, 'exportRows', 1000000, 'ROW'),
 ('ULTIMATE', 1, 'eventPushes', 1000000, 'COUNT'),
 ('INTERNAL', 1, 'apiQps', 10000, 'QPS'),
 ('INTERNAL', 1, 'storageGb', 100000, 'GB'),
 ('INTERNAL', 1, 'exportRows', 10000000, 'ROW'),
 ('INTERNAL', 1, 'eventPushes', 10000000, 'COUNT');

-- ---------------------------------------------------------------- 比例折算调整账单

CREATE TABLE billing_adjustment (
    adjustment_id   VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    subscription_id VARCHAR(40)   NOT NULL,
    adjustment_no   VARCHAR(64)   NOT NULL,
    adjustment_type VARCHAR(24)   NOT NULL,
    reason          VARCHAR(500),
    currency        VARCHAR(8)    NOT NULL,
    credit_amount   DECIMAL(20,4) NOT NULL,
    charge_amount   DECIMAL(20,4) NOT NULL,
    tax_amount      DECIMAL(20,4) NOT NULL,
    net_amount      DECIMAL(20,4) NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    bill_id         VARCHAR(40),
    effective_at    TIMESTAMP     NOT NULL,
    period_start    TIMESTAMP     NOT NULL,
    period_end      TIMESTAMP     NOT NULL,
    idempotency_key VARCHAR(80),
    created_by      VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_adjustment_no ON billing_adjustment (adjustment_no);
CREATE UNIQUE INDEX uk_adjustment_idem ON billing_adjustment (subscription_id, idempotency_key);
CREATE INDEX idx_adjustment_tenant ON billing_adjustment (tenant_id, status);

CREATE TABLE billing_adjustment_line (
    line_id     VARCHAR(40)   PRIMARY KEY,
    adjustment_id VARCHAR(40) NOT NULL,
    line_type   VARCHAR(16)   NOT NULL,
    description VARCHAR(255)  NOT NULL,
    quantity    DECIMAL(20,6) NOT NULL,
    unit_price  DECIMAL(20,4) NOT NULL,
    amount      DECIMAL(20,4) NOT NULL,
    tax_rate    DECIMAL(10,6) NOT NULL,
    tax_amount  DECIMAL(20,4) NOT NULL,
    sort_order  INT           NOT NULL
);

CREATE INDEX idx_adjustment_line ON billing_adjustment_line (adjustment_id, sort_order);

-- ---------------------------------------------------------------- 退款单

CREATE TABLE billing_refund (
    refund_id       VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    subscription_id VARCHAR(40),
    adjustment_id   VARCHAR(40),
    bill_id         VARCHAR(40),
    refund_no       VARCHAR(64)   NOT NULL,
    channel         VARCHAR(16)   NOT NULL,
    amount          DECIMAL(20,4) NOT NULL,
    currency        VARCHAR(8)    NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    reason          VARCHAR(500),
    reference_no    VARCHAR(64),
    requested_by    VARCHAR(64),
    idempotency_key VARCHAR(80),
    requested_at    TIMESTAMP     NOT NULL,
    approved_at     TIMESTAMP,
    paid_at         TIMESTAMP,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_refund_no ON billing_refund (refund_no);
CREATE UNIQUE INDEX uk_refund_idem ON billing_refund (subscription_id, idempotency_key);
CREATE INDEX idx_refund_tenant ON billing_refund (tenant_id, status);

-- ---------------------------------------------------------------- 在线支付单与回调/对账

CREATE TABLE payment_order (
    order_id        VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    bill_id         VARCHAR(40)   NOT NULL,
    channel         VARCHAR(16)   NOT NULL,
    mode            VARCHAR(8)    NOT NULL,
    amount          DECIMAL(20,4) NOT NULL,
    currency        VARCHAR(8)    NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    pay_url         VARCHAR(500),
    prepay_ref      VARCHAR(128),
    instruction     VARCHAR(500),
    idempotency_key VARCHAR(80),
    expire_at       TIMESTAMP,
    created_by      VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_payment_order_idem ON payment_order (bill_id, idempotency_key);
CREATE INDEX idx_payment_order_status ON payment_order (tenant_id, status);

CREATE TABLE payment_callback_log (
    callback_id         VARCHAR(40)  PRIMARY KEY,
    channel             VARCHAR(16)  NOT NULL,
    channel_callback_id VARCHAR(64)  NOT NULL,
    order_id            VARCHAR(40),
    tenant_id           VARCHAR(32),
    verified            BOOLEAN      NOT NULL,
    processed           BOOLEAN      NOT NULL,
    amount              DECIMAL(20,4),
    transaction_id      VARCHAR(64),
    result              VARCHAR(16)  NOT NULL,
    payload             VARCHAR(4000),
    created_at          TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_callback_channel ON payment_callback_log (channel, channel_callback_id);

CREATE TABLE payment_reconciliation (
    reconciliation_id VARCHAR(40)  PRIMARY KEY,
    channel           VARCHAR(16)  NOT NULL,
    bill_date         VARCHAR(10)  NOT NULL,
    statement_count   INT          NOT NULL,
    matched_count     INT          NOT NULL,
    only_local_count  INT          NOT NULL,
    only_channel_count INT         NOT NULL,
    mismatch_count    INT          NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    detail_json       VARCHAR(4000),
    created_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_reconciliation ON payment_reconciliation (channel, bill_date);

-- ---------------------------------------------------------------- 金税开票扩展

ALTER TABLE billing_invoice ADD COLUMN invoice_code VARCHAR(64);
ALTER TABLE billing_invoice ADD COLUMN tax_control_no VARCHAR(64);
ALTER TABLE billing_invoice ADD COLUMN red_flush_of VARCHAR(40);
ALTER TABLE billing_invoice ADD COLUMN source VARCHAR(16);
ALTER TABLE billing_invoice ADD COLUMN submitted_at TIMESTAMP;
ALTER TABLE billing_invoice ADD COLUMN failure_reason VARCHAR(500);

-- ---------------------------------------------------------------- 号段

INSERT INTO billing_sequence (seq_name, seq_value) VALUES
 ('adjustment_no', 0),
 ('refund_no', 0),
 ('tax_invoice_no', 0);
