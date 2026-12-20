-- 医保结算、申报与回款对账（FIN-V01b）。金额以平台返回为准，本地保留报文摘要与流水号。

CREATE TABLE fin_med_insurance_catalog (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    region_code     VARCHAR(12)   NOT NULL,
    policy_version  VARCHAR(32)   NOT NULL,
    catalog_type    VARCHAR(16)   NOT NULL,
    insurance_code  VARCHAR(64)   NOT NULL,
    item_code       VARCHAR(32),
    reimburse_grade VARCHAR(8)    NOT NULL,
    self_pay_ratio  DECIMAL(10,6) NOT NULL,
    limit_amount    DECIMAL(20,4),
    effective_from  DATE          NOT NULL,
    effective_to    DATE,
    status          VARCHAR(16)   NOT NULL,
    created_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_insurance_catalog
    ON fin_med_insurance_catalog (tenant_id, region_code, policy_version, catalog_type, insurance_code);
CREATE INDEX idx_fin_med_insurance_catalog_item
    ON fin_med_insurance_catalog (tenant_id, item_code, region_code);

CREATE TABLE fin_med_settlement (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    settlement_no     VARCHAR(40)   NOT NULL,
    visit_id          VARCHAR(40),
    charge_id         VARCHAR(40)   NOT NULL,
    patient_id        VARCHAR(40)   NOT NULL,
    region_code       VARCHAR(12)   NOT NULL,
    policy_version    VARCHAR(32),
    insurance_type    VARCHAR(24),
    total_amount      DECIMAL(20,4) NOT NULL,
    fund_amount       DECIMAL(20,4) NOT NULL,
    account_amount    DECIMAL(20,4) NOT NULL,
    self_pay_amount   DECIMAL(20,4) NOT NULL,
    self_fund_amount  DECIMAL(20,4) NOT NULL,
    deductible_amount DECIMAL(20,4) NOT NULL,
    reimburse_ratio   DECIMAL(10,6) NOT NULL,
    platform_serial   VARCHAR(64),
    status            VARCHAR(16)   NOT NULL,
    -- 有效结算占位：非 VOIDED 为 'Y'，撤销后为 NULL（唯一索引忽略 NULL，可重结）
    active_token      VARCHAR(8),
    settled_at        TIMESTAMP,
    void_reason       VARCHAR(200),
    revision          INTEGER       NOT NULL,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_settlement_no ON fin_med_settlement (tenant_id, settlement_no);
-- 同一收费单只能有一张有效结算单（VOIDED 置空 active_token 后可重结）。
CREATE UNIQUE INDEX uk_fin_med_settlement_charge
    ON fin_med_settlement (tenant_id, charge_id, active_token);
CREATE INDEX idx_fin_med_settlement_status ON fin_med_settlement (tenant_id, status);

CREATE TABLE fin_med_settlement_line (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    settlement_id   VARCHAR(40)   NOT NULL,
    charge_line_id  VARCHAR(40),
    insurance_code  VARCHAR(64),
    grade           VARCHAR(8),
    amount          DECIMAL(20,4) NOT NULL,
    fund_amount     DECIMAL(20,4) NOT NULL,
    self_pay_amount DECIMAL(20,4) NOT NULL,
    self_fund_amount DECIMAL(20,4) NOT NULL,
    reject_reason   VARCHAR(200)
);

CREATE INDEX idx_fin_med_settlement_line_stl
    ON fin_med_settlement_line (tenant_id, settlement_id);

CREATE TABLE fin_med_claim (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    claim_no          VARCHAR(40)   NOT NULL,
    period_start      DATE          NOT NULL,
    period_end        DATE          NOT NULL,
    region_code       VARCHAR(12)   NOT NULL,
    settlement_count  INTEGER       NOT NULL,
    total_amount      DECIMAL(20,4) NOT NULL,
    fund_amount       DECIMAL(20,4) NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    platform_batch_no VARCHAR(64),
    submitted_at      TIMESTAMP,
    accepted_at       TIMESTAMP,
    reject_reason     VARCHAR(200),
    idempotency_key   VARCHAR(80),
    revision          INTEGER       NOT NULL,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_claim_no ON fin_med_claim (tenant_id, claim_no);
CREATE INDEX idx_fin_med_claim_period ON fin_med_claim (tenant_id, period_start, period_end);

CREATE TABLE fin_med_claim_line (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    claim_id      VARCHAR(40)   NOT NULL,
    settlement_id VARCHAR(40)   NOT NULL,
    amount        DECIMAL(20,4) NOT NULL,
    fund_amount   DECIMAL(20,4) NOT NULL,
    status        VARCHAR(16)   NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_claim_line
    ON fin_med_claim_line (tenant_id, claim_id, settlement_id);
CREATE INDEX idx_fin_med_claim_line_settlement
    ON fin_med_claim_line (tenant_id, settlement_id);

CREATE TABLE fin_med_receipt (
    id                  VARCHAR(40)   PRIMARY KEY,
    tenant_id           VARCHAR(32)   NOT NULL,
    receipt_no          VARCHAR(40)   NOT NULL,
    claim_id            VARCHAR(40)   NOT NULL,
    amount              DECIMAL(20,4) NOT NULL,
    received_date       DATE          NOT NULL,
    bank_reference      VARCHAR(64),
    unallocated_amount  DECIMAL(20,4) NOT NULL,
    status              VARCHAR(16)   NOT NULL,
    created_at          TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_med_receipt_no ON fin_med_receipt (tenant_id, receipt_no);

CREATE TABLE fin_med_recon_diff (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    claim_id      VARCHAR(40),
    settlement_id VARCHAR(40),
    diff_type     VARCHAR(24)   NOT NULL,
    diff_amount   DECIMAL(20,4) NOT NULL,
    reason        VARCHAR(200),
    status        VARCHAR(16)   NOT NULL,
    resolved_by   VARCHAR(64),
    resolved_at   TIMESTAMP,
    voucher_ref   VARCHAR(128),
    created_at    TIMESTAMP     NOT NULL
);

CREATE INDEX idx_fin_med_recon_diff_claim ON fin_med_recon_diff (tenant_id, claim_id, status);

CREATE TABLE fin_med_drg_group (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    region_code    VARCHAR(12)   NOT NULL,
    drg_code       VARCHAR(32)   NOT NULL,
    drg_name       VARCHAR(128)  NOT NULL,
    weight         DECIMAL(10,4) NOT NULL,
    rate           DECIMAL(20,4) NOT NULL,
    effective_from DATE          NOT NULL,
    effective_to   DATE
);
