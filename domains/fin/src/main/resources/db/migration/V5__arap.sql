-- 应收与收入（FL-FIN-01）、应付与结算（FL-FIN-02）：往来单位主数据、销售/采购发票、
-- 收款/付款单、核销明细与催收记录。所有业务表均带 tenant_id，PostgreSQL 环境由
-- V101__rls_arap.sql 启用行级安全。
--
-- 往来单位（客户/供应商）当前由财务侧维护，作为 P1 财务往来主数据；后续 CRM/SCM
-- 主数据上线后按 source_system 标记接管，本表可按 code 平滑迁移。

CREATE TABLE fin_business_partner (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    partner_type  VARCHAR(16)   NOT NULL,
    code          VARCHAR(32)   NOT NULL,
    name          VARCHAR(128)  NOT NULL,
    tax_no        VARCHAR(40),
    credit_limit  DECIMAL(20,4),
    credit_days   INT           NOT NULL,
    contact_name  VARCHAR(64),
    contact_phone VARCHAR(32),
    contact_email VARCHAR(128),
    status        VARCHAR(16)   NOT NULL,
    source_system VARCHAR(16)   NOT NULL,
    remark        VARCHAR(500),
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_partner_code ON fin_business_partner (tenant_id, code);
CREATE INDEX idx_fin_partner_type ON fin_business_partner (tenant_id, partner_type, status);

-- ---------------------------------------------------------------- 应收

CREATE TABLE fin_ar_invoice (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    invoice_no            VARCHAR(40)    NOT NULL,
    invoice_date          DATE           NOT NULL,
    due_date              DATE           NOT NULL,
    customer_id           VARCHAR(40)    NOT NULL,
    customer_code         VARCHAR(32)    NOT NULL,
    customer_name         VARCHAR(128)   NOT NULL,
    source                VARCHAR(16)    NOT NULL,
    source_ref            VARCHAR(64),
    contract_no           VARCHAR(64),
    currency              VARCHAR(8)     NOT NULL,
    amount_net            DECIMAL(20,4)  NOT NULL,
    tax_rate              DECIMAL(10,6)  NOT NULL,
    tax_amount            DECIMAL(20,4)  NOT NULL,
    total_amount          DECIMAL(20,4)  NOT NULL,
    received_amount       DECIMAL(20,4)  NOT NULL,
    outstanding_amount    DECIMAL(20,4)  NOT NULL,
    status                VARCHAR(24)    NOT NULL,
    revenue_status        VARCHAR(16)    NOT NULL,
    revenue_recognized_at TIMESTAMP,
    revenue_voucher_id    VARCHAR(40),
    revenue_voucher_no    VARCHAR(40),
    credit_overridden     BOOLEAN        NOT NULL,
    description           VARCHAR(500),
    created_by            VARCHAR(64)    NOT NULL,
    created_by_name       VARCHAR(64),
    issued_by             VARCHAR(64),
    issued_by_name        VARCHAR(64),
    issued_at             TIMESTAMP,
    created_at            TIMESTAMP      NOT NULL,
    updated_at            TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_ar_invoice_no ON fin_ar_invoice (tenant_id, invoice_no);
CREATE INDEX idx_fin_ar_invoice_customer ON fin_ar_invoice (tenant_id, customer_id, status);
CREATE INDEX idx_fin_ar_invoice_due ON fin_ar_invoice (tenant_id, due_date);

CREATE TABLE fin_ar_receipt (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    receipt_no         VARCHAR(40)    NOT NULL,
    receipt_date       DATE           NOT NULL,
    customer_id        VARCHAR(40)    NOT NULL,
    customer_code      VARCHAR(32)    NOT NULL,
    customer_name      VARCHAR(128)   NOT NULL,
    currency           VARCHAR(8)     NOT NULL,
    amount             DECIMAL(20,4)  NOT NULL,
    allocated_amount   DECIMAL(20,4)  NOT NULL,
    unallocated_amount DECIMAL(20,4)  NOT NULL,
    method             VARCHAR(16)    NOT NULL,
    reference_no       VARCHAR(64),
    status             VARCHAR(24)    NOT NULL,
    voucher_id         VARCHAR(40),
    voucher_no         VARCHAR(40),
    remark             VARCHAR(500),
    created_by         VARCHAR(64)    NOT NULL,
    created_by_name    VARCHAR(64),
    registered_by      VARCHAR(64),
    registered_by_name VARCHAR(64),
    registered_at      TIMESTAMP,
    created_at         TIMESTAMP      NOT NULL,
    updated_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_ar_receipt_no ON fin_ar_receipt (tenant_id, receipt_no);
CREATE INDEX idx_fin_ar_receipt_customer ON fin_ar_receipt (tenant_id, customer_id, status);

CREATE TABLE fin_ar_allocation (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    receipt_id        VARCHAR(40)   NOT NULL,
    invoice_id        VARCHAR(40)   NOT NULL,
    amount            DECIMAL(20,4) NOT NULL,
    allocated_by      VARCHAR(64)   NOT NULL,
    allocated_by_name VARCHAR(64),
    allocated_at      TIMESTAMP     NOT NULL,
    created_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_ar_allocation ON fin_ar_allocation (tenant_id, receipt_id, invoice_id);
CREATE INDEX idx_fin_ar_allocation_invoice ON fin_ar_allocation (tenant_id, invoice_id);

CREATE TABLE fin_ar_dunning (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    invoice_id        VARCHAR(40)  NOT NULL,
    level             VARCHAR(16)  NOT NULL,
    channel           VARCHAR(16)  NOT NULL,
    note              VARCHAR(500),
    reminded_by       VARCHAR(64)  NOT NULL,
    reminded_by_name  VARCHAR(64),
    reminded_at       TIMESTAMP    NOT NULL,
    created_at        TIMESTAMP    NOT NULL
);

CREATE INDEX idx_fin_ar_dunning_invoice ON fin_ar_dunning (tenant_id, invoice_id, reminded_at);

-- ---------------------------------------------------------------- 应付

CREATE TABLE fin_ap_invoice (
    id                   VARCHAR(40)   PRIMARY KEY,
    tenant_id            VARCHAR(32)   NOT NULL,
    invoice_no           VARCHAR(40)   NOT NULL,
    invoice_date         DATE          NOT NULL,
    due_date             DATE          NOT NULL,
    supplier_id          VARCHAR(40)   NOT NULL,
    supplier_code        VARCHAR(32)   NOT NULL,
    supplier_name        VARCHAR(128)  NOT NULL,
    source               VARCHAR(16)   NOT NULL,
    source_ref           VARCHAR(64),
    currency             VARCHAR(8)    NOT NULL,
    amount_net           DECIMAL(20,4) NOT NULL,
    tax_rate             DECIMAL(10,6) NOT NULL,
    tax_amount           DECIMAL(20,4) NOT NULL,
    total_amount         DECIMAL(20,4) NOT NULL,
    paid_amount          DECIMAL(20,4) NOT NULL,
    outstanding_amount   DECIMAL(20,4) NOT NULL,
    expense_account_code VARCHAR(16)   NOT NULL,
    status               VARCHAR(24)   NOT NULL,
    voucher_id           VARCHAR(40),
    voucher_no           VARCHAR(40),
    description          VARCHAR(500),
    created_by           VARCHAR(64)   NOT NULL,
    created_by_name      VARCHAR(64),
    registered_by        VARCHAR(64),
    registered_by_name   VARCHAR(64),
    registered_at        TIMESTAMP,
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_ap_invoice_no ON fin_ap_invoice (tenant_id, invoice_no);
CREATE INDEX idx_fin_ap_invoice_supplier ON fin_ap_invoice (tenant_id, supplier_id, status);
CREATE INDEX idx_fin_ap_invoice_due ON fin_ap_invoice (tenant_id, due_date);

CREATE TABLE fin_ap_payment (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    payment_no         VARCHAR(40)   NOT NULL,
    payment_date       DATE          NOT NULL,
    supplier_id        VARCHAR(40)   NOT NULL,
    supplier_code      VARCHAR(32)   NOT NULL,
    supplier_name      VARCHAR(128)  NOT NULL,
    currency           VARCHAR(8)    NOT NULL,
    amount             DECIMAL(20,4) NOT NULL,
    allocated_amount   DECIMAL(20,4) NOT NULL,
    unallocated_amount DECIMAL(20,4) NOT NULL,
    payment_type       VARCHAR(16)   NOT NULL,
    method             VARCHAR(16)   NOT NULL,
    reference_no       VARCHAR(64),
    status             VARCHAR(24)   NOT NULL,
    voucher_id         VARCHAR(40),
    voucher_no         VARCHAR(40),
    remark             VARCHAR(500),
    created_by         VARCHAR(64)   NOT NULL,
    created_by_name    VARCHAR(64),
    paid_by            VARCHAR(64),
    paid_by_name       VARCHAR(64),
    paid_at            TIMESTAMP,
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_ap_payment_no ON fin_ap_payment (tenant_id, payment_no);
CREATE INDEX idx_fin_ap_payment_supplier ON fin_ap_payment (tenant_id, supplier_id, status);

CREATE TABLE fin_ap_allocation (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    payment_id        VARCHAR(40)   NOT NULL,
    invoice_id        VARCHAR(40)   NOT NULL,
    amount            DECIMAL(20,4) NOT NULL,
    offset_voucher_id VARCHAR(40),
    offset_voucher_no VARCHAR(40),
    allocated_by      VARCHAR(64)   NOT NULL,
    allocated_by_name VARCHAR(64),
    allocated_at      TIMESTAMP     NOT NULL,
    created_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_ap_allocation ON fin_ap_allocation (tenant_id, payment_id, invoice_id);
CREATE INDEX idx_fin_ap_allocation_invoice ON fin_ap_allocation (tenant_id, invoice_id);
