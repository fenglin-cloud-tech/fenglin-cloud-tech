-- 丰麟云客户（FL-CRM-01）P1：客户主数据与 360、线索与商机、报价与销售合同。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V100__crm_rls.sql 启用并强制行级安全。
-- 金额 DECIMAL(20,2)，数量/单价 DECIMAL(20,4)，折扣率 DECIMAL(8,4)，概率 INT（0-100）。

-- ---------------------------------------------------------------- 客户主数据

CREATE TABLE crm_account (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    code               VARCHAR(40)   NOT NULL,
    name               VARCHAR(160)  NOT NULL,
    short_name         VARCHAR(80),
    industry           VARCHAR(64),
    company_scale      VARCHAR(16),
    region             VARCHAR(64),
    level              VARCHAR(16)   NOT NULL,
    status             VARCHAR(16)   NOT NULL,
    owner_id           VARCHAR(64),
    owner_name         VARCHAR(64),
    parent_account_id  VARCHAR(40),
    parent_account_name VARCHAR(160),
    tags               VARCHAR(500),
    phone              VARCHAR(32),
    website            VARCHAR(200),
    tax_no             VARCHAR(32),
    province           VARCHAR(64),
    city               VARCHAR(64),
    address            VARCHAR(300),
    bank_name          VARCHAR(128),
    bank_account       VARCHAR(64),
    bank_branch        VARCHAR(128),
    source             VARCHAR(32),
    remark             VARCHAR(500),
    created_by         VARCHAR(64),
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_crm_account_code ON crm_account (tenant_id, code);
CREATE INDEX idx_crm_account_status ON crm_account (tenant_id, status);
CREATE INDEX idx_crm_account_owner ON crm_account (tenant_id, owner_id);

CREATE TABLE crm_contact (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    account_id   VARCHAR(40)  NOT NULL,
    name         VARCHAR(64)  NOT NULL,
    title        VARCHAR(64),
    department   VARCHAR(64),
    phone        VARCHAR(32),
    mobile       VARCHAR(32),
    email        VARCHAR(128),
    wechat       VARCHAR(64),
    primary_flag BOOLEAN      NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    remark       VARCHAR(500),
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE INDEX idx_crm_contact_account ON crm_contact (tenant_id, account_id);

CREATE TABLE crm_activity (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    account_id     VARCHAR(40)   NOT NULL,
    contact_id     VARCHAR(40),
    opportunity_id VARCHAR(40),
    type           VARCHAR(24)   NOT NULL,
    subject        VARCHAR(200)  NOT NULL,
    content        VARCHAR(1000),
    occurred_at    TIMESTAMP     NOT NULL,
    operator       VARCHAR(64),
    created_at     TIMESTAMP     NOT NULL
);

CREATE INDEX idx_crm_activity_account ON crm_activity (tenant_id, account_id, occurred_at);

-- 跨域只读快照：应收发票与订单由 FIN/SCM 同步落库，本域只读展示，不回写来源域。
CREATE TABLE crm_account_invoice_snapshot (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    account_id   VARCHAR(40)    NOT NULL,
    invoice_no   VARCHAR(40)    NOT NULL,
    invoice_date DATE,
    amount       DECIMAL(20, 2) NOT NULL,
    paid_amount  DECIMAL(20, 2) NOT NULL,
    currency     VARCHAR(8)     NOT NULL,
    status       VARCHAR(24)    NOT NULL,
    source_system VARCHAR(16)   NOT NULL,
    synced_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_invoice_snapshot ON crm_account_invoice_snapshot (tenant_id, account_id);

CREATE TABLE crm_account_order_snapshot (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    account_id   VARCHAR(40)    NOT NULL,
    order_no     VARCHAR(40)    NOT NULL,
    order_date   DATE,
    amount       DECIMAL(20, 2) NOT NULL,
    currency     VARCHAR(8)     NOT NULL,
    status       VARCHAR(24)    NOT NULL,
    source_system VARCHAR(16)   NOT NULL,
    synced_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_order_snapshot ON crm_account_order_snapshot (tenant_id, account_id);

-- ---------------------------------------------------------------- 线索与商机

CREATE TABLE crm_lead (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    lead_no          VARCHAR(40)    NOT NULL,
    name             VARCHAR(160)   NOT NULL,
    contact_name     VARCHAR(64),
    contact_phone    VARCHAR(32),
    contact_email    VARCHAR(128),
    source           VARCHAR(24)    NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    owner_id         VARCHAR(64),
    owner_name       VARCHAR(64),
    industry         VARCHAR(64),
    region           VARCHAR(64),
    company_scale    VARCHAR(16),
    estimated_amount DECIMAL(20, 2) NOT NULL,
    account_id       VARCHAR(40),
    opportunity_id   VARCHAR(40),
    converted_at     TIMESTAMP,
    converted_by     VARCHAR(64),
    invalid_reason   VARCHAR(500),
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_lead_no ON crm_lead (tenant_id, lead_no);
CREATE INDEX idx_crm_lead_status ON crm_lead (tenant_id, status);
CREATE INDEX idx_crm_lead_owner ON crm_lead (tenant_id, owner_id);

CREATE TABLE crm_opportunity (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    opportunity_no      VARCHAR(40)    NOT NULL,
    name                VARCHAR(160)   NOT NULL,
    account_id          VARCHAR(40)    NOT NULL,
    account_name        VARCHAR(160)   NOT NULL,
    lead_id             VARCHAR(40),
    stage               VARCHAR(24)    NOT NULL,
    amount              DECIMAL(20, 2) NOT NULL,
    probability         INT            NOT NULL,
    forecast_amount     DECIMAL(20, 2) NOT NULL,
    currency            VARCHAR(8)     NOT NULL,
    expected_close_date DATE,
    owner_id            VARCHAR(64),
    owner_name          VARCHAR(64),
    competitor          VARCHAR(300),
    win_reason          VARCHAR(500),
    loss_reason         VARCHAR(500),
    closed_at           TIMESTAMP,
    remark              VARCHAR(500),
    created_by          VARCHAR(64),
    created_at          TIMESTAMP      NOT NULL,
    updated_at          TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_opportunity_no ON crm_opportunity (tenant_id, opportunity_no);
CREATE INDEX idx_crm_opportunity_stage ON crm_opportunity (tenant_id, stage);
CREATE INDEX idx_crm_opportunity_account ON crm_opportunity (tenant_id, account_id);

-- ---------------------------------------------------------------- 报价与销售合同

CREATE TABLE crm_quote (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    quote_no              VARCHAR(40)    NOT NULL,
    quote_version         INT            NOT NULL,
    latest                BOOLEAN        NOT NULL,
    name                  VARCHAR(160)   NOT NULL,
    account_id            VARCHAR(40)    NOT NULL,
    account_name          VARCHAR(160)   NOT NULL,
    opportunity_id        VARCHAR(40),
    opportunity_name      VARCHAR(160),
    status                VARCHAR(16)    NOT NULL,
    currency              VARCHAR(8)     NOT NULL,
    subtotal_amount       DECIMAL(20, 2) NOT NULL,
    discount_rate         DECIMAL(8, 4)  NOT NULL,
    discount_amount       DECIMAL(20, 2) NOT NULL,
    total_amount          DECIMAL(20, 2) NOT NULL,
    valid_until           DATE,
    owner_id              VARCHAR(64),
    owner_name            VARCHAR(64),
    approval_note         VARCHAR(500),
    approved_by           VARCHAR(64),
    approved_at           TIMESTAMP,
    reject_reason         VARCHAR(500),
    converted_contract_id VARCHAR(40),
    remark                VARCHAR(500),
    created_by            VARCHAR(64),
    created_at            TIMESTAMP      NOT NULL,
    updated_at            TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_quote_version ON crm_quote (tenant_id, quote_no, quote_version);
CREATE INDEX idx_crm_quote_status ON crm_quote (tenant_id, status);
CREATE INDEX idx_crm_quote_account ON crm_quote (tenant_id, account_id);
CREATE INDEX idx_crm_quote_opportunity ON crm_quote (tenant_id, opportunity_id);

CREATE TABLE crm_quote_line (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    quote_id     VARCHAR(40)    NOT NULL,
    line_no      INT            NOT NULL,
    product_code VARCHAR(40)    NOT NULL,
    product_name VARCHAR(160)   NOT NULL,
    spec         VARCHAR(200),
    unit         VARCHAR(16)    NOT NULL,
    quantity     DECIMAL(20, 4) NOT NULL,
    list_price   DECIMAL(20, 4) NOT NULL,
    unit_price   DECIMAL(20, 4) NOT NULL,
    amount       DECIMAL(20, 2) NOT NULL,
    remark       VARCHAR(500),
    created_at   TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_quote_line ON crm_quote_line (tenant_id, quote_id);

CREATE TABLE crm_sales_contract (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    contract_no       VARCHAR(40)    NOT NULL,
    name              VARCHAR(160)   NOT NULL,
    account_id        VARCHAR(40)    NOT NULL,
    account_name      VARCHAR(160)   NOT NULL,
    opportunity_id    VARCHAR(40),
    quote_id          VARCHAR(40),
    grc_contract_id   VARCHAR(40),
    amount            DECIMAL(20, 2) NOT NULL,
    currency          VARCHAR(8)     NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    owner_id          VARCHAR(64),
    owner_name        VARCHAR(64),
    sign_date         DATE,
    start_date        DATE,
    end_date          DATE,
    signed_by         VARCHAR(64),
    signed_at         TIMESTAMP,
    terminated_reason VARCHAR(500),
    remark            VARCHAR(500),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_contract_no ON crm_sales_contract (tenant_id, contract_no);
CREATE INDEX idx_crm_contract_status ON crm_sales_contract (tenant_id, status);
CREATE INDEX idx_crm_contract_account ON crm_sales_contract (tenant_id, account_id);

CREATE TABLE crm_contract_term (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    contract_id VARCHAR(40)    NOT NULL,
    term_no     INT            NOT NULL,
    title       VARCHAR(160)   NOT NULL,
    content     VARCHAR(1000)  NOT NULL,
    created_at  TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_contract_term ON crm_contract_term (tenant_id, contract_id);

CREATE TABLE crm_contract_installment (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    contract_id VARCHAR(40)    NOT NULL,
    seq_no      INT            NOT NULL,
    name        VARCHAR(160)   NOT NULL,
    amount      DECIMAL(20, 2) NOT NULL,
    due_date    DATE,
    status      VARCHAR(16)    NOT NULL,
    paid_at     TIMESTAMP,
    remark      VARCHAR(500),
    created_at  TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_contract_installment ON crm_contract_installment (tenant_id, contract_id);
