-- 丰麟云财务·财务会计（FL-FIN-03）P0：科目表、币种与汇率、会计期间、核算维度、
-- 期初余额、凭证（含分录与附件元数据）、费用类别到科目的映射。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V100__rls.sql 启用行级安全。

CREATE TABLE fin_currency (
    id             VARCHAR(40) PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    code           VARCHAR(8)   NOT NULL,
    name           VARCHAR(64)  NOT NULL,
    symbol         VARCHAR(8),
    decimal_places INT          NOT NULL,
    base_currency  BOOLEAN      NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_fin_currency_code ON fin_currency (tenant_id, code);

CREATE TABLE fin_exchange_rate (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    from_currency VARCHAR(8)     NOT NULL,
    to_currency   VARCHAR(8)     NOT NULL,
    rate_date     DATE           NOT NULL,
    rate          DECIMAL(20, 8) NOT NULL,
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_exchange_rate ON fin_exchange_rate (tenant_id, from_currency,
                                                               to_currency, rate_date);

CREATE TABLE fin_account (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    code             VARCHAR(16)  NOT NULL,
    name             VARCHAR(128) NOT NULL,
    parent_id        VARCHAR(40),
    level_no         INT          NOT NULL,
    account_type     VARCHAR(16)  NOT NULL,
    balance_direction VARCHAR(8)  NOT NULL,
    auxiliary_dims   VARCHAR(200),
    status           VARCHAR(16)  NOT NULL,
    sort_order       INT          NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_fin_account_code ON fin_account (tenant_id, code);
CREATE INDEX idx_fin_account_parent ON fin_account (tenant_id, parent_id);
CREATE INDEX idx_fin_account_type ON fin_account (tenant_id, account_type);

CREATE TABLE fin_period (
    id         VARCHAR(40) PRIMARY KEY,
    tenant_id  VARCHAR(32) NOT NULL,
    year_no    INT         NOT NULL,
    month_no   INT         NOT NULL,
    period_no  VARCHAR(7)  NOT NULL,
    start_date DATE        NOT NULL,
    end_date   DATE        NOT NULL,
    status     VARCHAR(16) NOT NULL,
    closed_at  TIMESTAMP,
    closed_by  VARCHAR(64),
    created_at TIMESTAMP   NOT NULL,
    updated_at TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_fin_period_no ON fin_period (tenant_id, period_no);
CREATE UNIQUE INDEX uk_fin_period_month ON fin_period (tenant_id, year_no, month_no);

CREATE TABLE fin_dimension (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    dim_type   VARCHAR(16)  NOT NULL,
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    status     VARCHAR(16)  NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_fin_dimension ON fin_dimension (tenant_id, dim_type, code);

CREATE TABLE fin_opening_balance (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    fiscal_year   INT            NOT NULL,
    account_id    VARCHAR(40)    NOT NULL,
    debit_amount  DECIMAL(20, 4) NOT NULL,
    credit_amount DECIMAL(20, 4) NOT NULL,
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_opening_balance ON fin_opening_balance (tenant_id, fiscal_year,
                                                                  account_id);

CREATE TABLE fin_expense_category_account (
    tenant_id          VARCHAR(32) NOT NULL,
    category           VARCHAR(32) NOT NULL,
    expense_account_id VARCHAR(40) NOT NULL,
    payable_account_id VARCHAR(40) NOT NULL,
    created_at         TIMESTAMP   NOT NULL,
    updated_at         TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, category)
);

CREATE TABLE fin_voucher (
    id                      VARCHAR(40)    PRIMARY KEY,
    tenant_id               VARCHAR(32)    NOT NULL,
    voucher_no              VARCHAR(40)    NOT NULL,
    voucher_date            DATE           NOT NULL,
    period_id               VARCHAR(40)    NOT NULL,
    period_no               VARCHAR(7)     NOT NULL,
    status                  VARCHAR(16)    NOT NULL,
    source                  VARCHAR(16)    NOT NULL,
    source_ref              VARCHAR(64)    NOT NULL,
    summary                 VARCHAR(200)   NOT NULL,
    memo                    VARCHAR(500),
    currency                VARCHAR(8)     NOT NULL,
    total_debit             DECIMAL(20, 4) NOT NULL,
    total_credit            DECIMAL(20, 4) NOT NULL,
    attachment_file_name    VARCHAR(200),
    attachment_content_type VARCHAR(100),
    attachment_size_bytes   BIGINT,
    attachment_storage_key  VARCHAR(200),
    created_by              VARCHAR(64)    NOT NULL,
    created_by_name         VARCHAR(64),
    reviewed_by             VARCHAR(64),
    reviewed_by_name        VARCHAR(64),
    reviewed_at             TIMESTAMP,
    posted_by               VARCHAR(64),
    posted_by_name          VARCHAR(64),
    posted_at               TIMESTAMP,
    reversed_by             VARCHAR(64),
    reversed_by_name        VARCHAR(64),
    reversed_at             TIMESTAMP,
    reversal_of             VARCHAR(40),
    cross_period            BOOLEAN        NOT NULL,
    created_at              TIMESTAMP      NOT NULL,
    updated_at              TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_voucher_no ON fin_voucher (tenant_id, voucher_no);
CREATE UNIQUE INDEX uk_fin_voucher_source ON fin_voucher (tenant_id, source, source_ref);
CREATE INDEX idx_fin_voucher_period ON fin_voucher (tenant_id, period_no, status);
CREATE INDEX idx_fin_voucher_date ON fin_voucher (tenant_id, voucher_date);

CREATE TABLE fin_voucher_line (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    voucher_id         VARCHAR(40)    NOT NULL,
    line_no            INT            NOT NULL,
    account_id         VARCHAR(40)    NOT NULL,
    account_code       VARCHAR(16)    NOT NULL,
    account_name       VARCHAR(128)   NOT NULL,
    summary            VARCHAR(200),
    debit_amount       DECIMAL(20, 4) NOT NULL,
    credit_amount      DECIMAL(20, 4) NOT NULL,
    aux_legal_entity   VARCHAR(64),
    aux_department     VARCHAR(64),
    aux_cost_center    VARCHAR(64),
    aux_project        VARCHAR(64),
    created_at         TIMESTAMP      NOT NULL
);

CREATE INDEX idx_fin_voucher_line_voucher ON fin_voucher_line (tenant_id, voucher_id);
CREATE INDEX idx_fin_voucher_line_account ON fin_voucher_line (tenant_id, account_id);
