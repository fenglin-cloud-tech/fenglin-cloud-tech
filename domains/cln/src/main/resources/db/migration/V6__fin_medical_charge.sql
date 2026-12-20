-- 医疗收费（FIN-V01a）：收费项目与价表、收费单、支付、退费、日结。
-- 金额统一 DECIMAL(20,4)，全链路 BigDecimal；收费单据不得物理删除，冲正走反向单据。

CREATE TABLE fin_med_item (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    item_code          VARCHAR(32)   NOT NULL,
    item_name          VARCHAR(128)  NOT NULL,
    category           VARCHAR(24)   NOT NULL,
    spec               VARCHAR(64),
    unit               VARCHAR(32),
    current_price      DECIMAL(20,4) NOT NULL,
    insurance_category VARCHAR(8)    NOT NULL,
    tax_rate           DECIMAL(10,6) NOT NULL,
    status             VARCHAR(16)   NOT NULL,
    ext                VARCHAR(4000),
    version            INTEGER       NOT NULL,
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_item_code ON fin_med_item (tenant_id, item_code);
CREATE INDEX idx_fin_med_item_category ON fin_med_item (tenant_id, category, status);

CREATE TABLE fin_med_item_price (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    item_id        VARCHAR(40)   NOT NULL,
    price          DECIMAL(20,4) NOT NULL,
    effective_from DATE          NOT NULL,
    effective_to   DATE,
    approved_by    VARCHAR(64),
    approved_at    TIMESTAMP,
    version        INTEGER       NOT NULL,
    created_at     TIMESTAMP     NOT NULL
);

CREATE INDEX idx_fin_med_item_price_item ON fin_med_item_price (tenant_id, item_id, effective_from);

CREATE TABLE fin_med_charge (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    charge_no         VARCHAR(40)   NOT NULL,
    visit_id          VARCHAR(40),
    registration_id   VARCHAR(40),
    patient_id        VARCHAR(40)   NOT NULL,
    campus_id         VARCHAR(40),
    source            VARCHAR(24)   NOT NULL,
    total_amount      DECIMAL(20,4) NOT NULL,
    discount_amount   DECIMAL(20,4) NOT NULL,
    insurance_amount  DECIMAL(20,4) NOT NULL,
    self_pay_amount   DECIMAL(20,4) NOT NULL,
    paid_amount       DECIMAL(20,4) NOT NULL,
    refunded_amount   DECIMAL(20,4) NOT NULL,
    status            VARCHAR(24)   NOT NULL,
    payment_method    VARCHAR(24),
    paid_at           TIMESTAMP,
    cashier_id        VARCHAR(64),
    invoice_status    VARCHAR(16)   NOT NULL,
    invoice_no        VARCHAR(64),
    day_close_id      VARCHAR(40),
    version           INTEGER       NOT NULL,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_charge_no ON fin_med_charge (tenant_id, charge_no);
CREATE INDEX idx_fin_med_charge_patient ON fin_med_charge (tenant_id, patient_id, created_at);
CREATE INDEX idx_fin_med_charge_visit ON fin_med_charge (tenant_id, visit_id, status);
CREATE INDEX idx_fin_med_charge_status ON fin_med_charge (tenant_id, status);

CREATE TABLE fin_med_charge_line (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    charge_id          VARCHAR(40)   NOT NULL,
    source_order_id    VARCHAR(40),
    item_id            VARCHAR(40),
    item_code          VARCHAR(32),
    item_name          VARCHAR(128)  NOT NULL,
    quantity           DECIMAL(20,4) NOT NULL,
    unit_price         DECIMAL(20,4) NOT NULL,
    amount             DECIMAL(20,4) NOT NULL,
    insurance_category VARCHAR(8),
    self_pay_ratio     DECIMAL(10,6) NOT NULL,
    status             VARCHAR(16)   NOT NULL,
    created_at         TIMESTAMP     NOT NULL
);

-- 一条医嘱只计费一次（手工明细则 source_order_id 为空，唯一索引忽略 NULL）。
CREATE UNIQUE INDEX uk_fin_med_charge_line_order
    ON fin_med_charge_line (tenant_id, source_order_id);
CREATE INDEX idx_fin_med_charge_line_charge ON fin_med_charge_line (tenant_id, charge_id);

CREATE TABLE fin_med_payment (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    charge_id         VARCHAR(40)   NOT NULL,
    method            VARCHAR(24)   NOT NULL,
    amount            DECIMAL(20,4) NOT NULL,
    transaction_no    VARCHAR(64),
    status            VARCHAR(16)   NOT NULL,
    paid_at           TIMESTAMP     NOT NULL,
    channel_response  VARCHAR(4000),
    created_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_payment_txn
    ON fin_med_payment (tenant_id, method, transaction_no);
CREATE INDEX idx_fin_med_payment_charge ON fin_med_payment (tenant_id, charge_id);

CREATE TABLE fin_med_refund (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    refund_no     VARCHAR(40)   NOT NULL,
    charge_id     VARCHAR(40)   NOT NULL,
    payment_id    VARCHAR(40),
    amount        DECIMAL(20,4) NOT NULL,
    reason        VARCHAR(200)  NOT NULL,
    status        VARCHAR(24)   NOT NULL,
    requested_by  VARCHAR(64),
    approved_by   VARCHAR(64),
    approved_at   TIMESTAMP,
    refunded_at   TIMESTAMP,
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_refund_no ON fin_med_refund (tenant_id, refund_no);
CREATE INDEX idx_fin_med_refund_charge ON fin_med_refund (tenant_id, charge_id);

CREATE TABLE fin_med_day_close (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    close_no          VARCHAR(40)   NOT NULL,
    campus_id         VARCHAR(40),
    cashier_id        VARCHAR(64)   NOT NULL,
    close_date        DATE          NOT NULL,
    charge_count      INTEGER       NOT NULL,
    total_amount      DECIMAL(20,4) NOT NULL,
    cash_amount       DECIMAL(20,4) NOT NULL,
    electronic_amount DECIMAL(20,4) NOT NULL,
    refund_amount     DECIMAL(20,4) NOT NULL,
    difference_amount DECIMAL(20,4) NOT NULL,
    difference_reason VARCHAR(200),
    status            VARCHAR(16)   NOT NULL,
    confirmed_by      VARCHAR(64),
    confirmed_at      TIMESTAMP,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_day_close
    ON fin_med_day_close (tenant_id, close_date, cashier_id);
