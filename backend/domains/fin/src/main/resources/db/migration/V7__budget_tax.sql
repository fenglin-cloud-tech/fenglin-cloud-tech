-- 全面预算（FL-FIN-04）与税务与发票（FL-FIN-05）P1 表结构。
-- 复用 FIN 既有科目（fin_account）、会计期间（fin_period）与凭证（fin_voucher）。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V102__rls_budget_tax.sql 启用行级安全。

-- ---------------------------------------------------------------- 全面预算

CREATE TABLE fin_budget (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    budget_no      VARCHAR(40)    NOT NULL,
    name           VARCHAR(128)   NOT NULL,
    fiscal_year    INT            NOT NULL,
    period_type    VARCHAR(16)    NOT NULL,
    period_no      VARCHAR(16)    NOT NULL,
    version_no     INT            NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    currency       VARCHAR(8)     NOT NULL,
    total_amount   DECIMAL(20, 4) NOT NULL,
    description    VARCHAR(500),
    created_by     VARCHAR(64)    NOT NULL,
    created_by_name VARCHAR(64),
    submitted_by   VARCHAR(64),
    submitted_by_name VARCHAR(64),
    submitted_at   TIMESTAMP,
    approved_by    VARCHAR(64),
    approved_by_name VARCHAR(64),
    approved_at    TIMESTAMP,
    locked_by      VARCHAR(64),
    locked_by_name VARCHAR(64),
    locked_at      TIMESTAMP,
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_budget_no ON fin_budget (tenant_id, budget_no, version_no);
CREATE INDEX idx_fin_budget_year ON fin_budget (tenant_id, fiscal_year, status);

-- 预算项：按期间金额，维度为法人/部门/成本中心/项目 + 科目。
CREATE TABLE fin_budget_item (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    budget_id     VARCHAR(40)    NOT NULL,
    line_no       INT            NOT NULL,
    account_id    VARCHAR(40)    NOT NULL,
    account_code  VARCHAR(16)    NOT NULL,
    account_name  VARCHAR(128)   NOT NULL,
    legal_entity  VARCHAR(64),
    department    VARCHAR(64),
    cost_center   VARCHAR(64),
    project       VARCHAR(64),
    period_no     VARCHAR(16)    NOT NULL,
    amount        DECIMAL(20, 4) NOT NULL,
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_budget_item_budget ON fin_budget_item (tenant_id, budget_id);
CREATE INDEX idx_fin_budget_item_lookup ON fin_budget_item (tenant_id, account_code, period_no);

-- 执行数：COMMITTED 占用、ACTUAL 实际。
CREATE TABLE fin_budget_execution (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    budget_id      VARCHAR(40)    NOT NULL,
    item_id        VARCHAR(40)    NOT NULL,
    execution_type VARCHAR(16)    NOT NULL,
    period_no      VARCHAR(16)    NOT NULL,
    amount         DECIMAL(20, 4) NOT NULL,
    business_type  VARCHAR(32),
    business_id    VARCHAR(64),
    business_no    VARCHAR(64),
    description    VARCHAR(500),
    occurred_at    TIMESTAMP      NOT NULL,
    created_by     VARCHAR(64)    NOT NULL,
    created_by_name VARCHAR(64),
    created_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_budget_exec_item ON fin_budget_execution (tenant_id, item_id);
CREATE INDEX idx_fin_budget_exec_business ON fin_budget_execution (tenant_id, business_type,
                                                                  business_id);

-- 预算预警：同一预算项同一期间同一等级只保留一条，保证事件幂等。
CREATE TABLE fin_budget_alert (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    budget_id     VARCHAR(40)    NOT NULL,
    budget_no     VARCHAR(40)    NOT NULL,
    item_id       VARCHAR(40)    NOT NULL,
    account_code  VARCHAR(16)    NOT NULL,
    period_no     VARCHAR(16)    NOT NULL,
    level         VARCHAR(16)    NOT NULL,
    budget_amount DECIMAL(20, 4) NOT NULL,
    used_amount   DECIMAL(20, 4) NOT NULL,
    usage_rate    DECIMAL(10, 6) NOT NULL,
    message       VARCHAR(500)   NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_budget_alert ON fin_budget_alert (tenant_id, budget_id, item_id,
                                                             period_no, level);
CREATE INDEX idx_fin_budget_alert_status ON fin_budget_alert (tenant_id, status, created_at);

-- ---------------------------------------------------------------- 税务与发票

CREATE TABLE fin_tax_rate (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    code           VARCHAR(32)    NOT NULL,
    name           VARCHAR(64)    NOT NULL,
    tax_type       VARCHAR(16)    NOT NULL,
    rate           DECIMAL(10, 6) NOT NULL,
    scope          VARCHAR(16)    NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    effective_from DATE,
    remark         VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_tax_rate_code ON fin_tax_rate (tenant_id, code);

CREATE TABLE fin_tax_invoice (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    direction           VARCHAR(8)     NOT NULL,
    invoice_no          VARCHAR(40)    NOT NULL,
    invoice_code        VARCHAR(20),
    invoice_type        VARCHAR(16)    NOT NULL,
    invoice_date        DATE           NOT NULL,
    period_no           VARCHAR(7)     NOT NULL,
    partner_name        VARCHAR(128)   NOT NULL,
    partner_tax_no      VARCHAR(40),
    tax_code            VARCHAR(32),
    currency            VARCHAR(8)     NOT NULL,
    amount_net          DECIMAL(20, 4) NOT NULL,
    tax_rate            DECIMAL(10, 6) NOT NULL,
    tax_amount          DECIMAL(20, 4) NOT NULL,
    total_amount        DECIMAL(20, 4) NOT NULL,
    status              VARCHAR(16)    NOT NULL,
    verification_status VARCHAR(16)    NOT NULL,
    verified_at         TIMESTAMP,
    source              VARCHAR(16)    NOT NULL,
    source_ref          VARCHAR(64),
    remark              VARCHAR(500),
    created_by          VARCHAR(64)    NOT NULL,
    created_by_name     VARCHAR(64),
    created_at          TIMESTAMP      NOT NULL,
    updated_at          TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_tax_invoice_no ON fin_tax_invoice (tenant_id, direction, invoice_no);
CREATE INDEX idx_fin_tax_invoice_period ON fin_tax_invoice (tenant_id, period_no, direction);

CREATE TABLE fin_tax_verification (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    invoice_id        VARCHAR(40)  NOT NULL,
    invoice_no        VARCHAR(40)  NOT NULL,
    result            VARCHAR(16)  NOT NULL,
    message           VARCHAR(500),
    verified_by       VARCHAR(64)  NOT NULL,
    verified_by_name  VARCHAR(64),
    verified_at       TIMESTAMP    NOT NULL,
    created_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_fin_tax_verification ON fin_tax_verification (tenant_id, invoice_id);

CREATE TABLE fin_tax_summary (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    period_no          VARCHAR(7)     NOT NULL,
    output_tax         DECIMAL(20, 4) NOT NULL,
    input_tax          DECIMAL(20, 4) NOT NULL,
    vat_payable        DECIMAL(20, 4) NOT NULL,
    credit_carry_forward DECIMAL(20, 4) NOT NULL,
    surtax_rate        DECIMAL(10, 6) NOT NULL,
    surtax_amount      DECIMAL(20, 4) NOT NULL,
    cit_rate           DECIMAL(10, 6) NOT NULL,
    cit_base           DECIMAL(20, 4) NOT NULL,
    cit_amount         DECIMAL(20, 4) NOT NULL,
    total_payable      DECIMAL(20, 4) NOT NULL,
    paid_amount        DECIMAL(20, 4) NOT NULL,
    status             VARCHAR(16)    NOT NULL,
    voucher_id         VARCHAR(40),
    voucher_no         VARCHAR(40),
    remark             VARCHAR(500),
    filed_by           VARCHAR(64),
    filed_by_name      VARCHAR(64),
    filed_at           TIMESTAMP,
    created_at         TIMESTAMP      NOT NULL,
    updated_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_tax_summary_period ON fin_tax_summary (tenant_id, period_no);

CREATE TABLE fin_tax_payment (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    payment_no        VARCHAR(40)    NOT NULL,
    summary_id        VARCHAR(40)    NOT NULL,
    period_no         VARCHAR(7)     NOT NULL,
    tax_type          VARCHAR(16)    NOT NULL,
    amount            DECIMAL(20, 4) NOT NULL,
    payment_date      DATE           NOT NULL,
    method            VARCHAR(16)    NOT NULL,
    reference_no      VARCHAR(64),
    status            VARCHAR(16)    NOT NULL,
    voucher_id        VARCHAR(40),
    voucher_no        VARCHAR(40),
    remark            VARCHAR(500),
    created_by        VARCHAR(64)    NOT NULL,
    created_by_name   VARCHAR(64),
    paid_by           VARCHAR(64),
    paid_by_name      VARCHAR(64),
    paid_at           TIMESTAMP,
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_tax_payment_no ON fin_tax_payment (tenant_id, payment_no);
CREATE INDEX idx_fin_tax_payment_summary ON fin_tax_payment (tenant_id, summary_id, status);

-- 税务台账：按税种记录计提（CREDIT）与缴纳（DEBIT）流水及余额。
CREATE TABLE fin_tax_ledger (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    period_no      VARCHAR(7)     NOT NULL,
    tax_type       VARCHAR(16)    NOT NULL,
    direction      VARCHAR(8)     NOT NULL,
    amount         DECIMAL(20, 4) NOT NULL,
    balance_amount DECIMAL(20, 4) NOT NULL,
    source_type    VARCHAR(24)    NOT NULL,
    source_ref     VARCHAR(64),
    description    VARCHAR(200),
    occurred_at    TIMESTAMP      NOT NULL,
    created_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_tax_ledger_period ON fin_tax_ledger (tenant_id, period_no, tax_type);
