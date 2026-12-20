-- 丰麟云合同·合同全生命周期（FL-GRC-01）P0：合同类型、合同模板、条款库、相对方、
-- 合同主档、审批记录、签署记录、变更/补充、续签、履约里程碑与到期/续签提醒。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V100__grc_rls.sql 启用行级安全。

CREATE TABLE grc_contract_type (
    id                  VARCHAR(40)  PRIMARY KEY,
    tenant_id           VARCHAR(32)  NOT NULL,
    code                VARCHAR(32)  NOT NULL,
    name                VARCHAR(64)  NOT NULL,
    category            VARCHAR(24)  NOT NULL,
    default_term_months INT          NOT NULL,
    description         VARCHAR(500),
    status              VARCHAR(16)  NOT NULL,
    sort_order          INT          NOT NULL,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_contract_type_code ON grc_contract_type (tenant_id, code);

CREATE TABLE grc_contract_template (
    id         VARCHAR(40)   PRIMARY KEY,
    tenant_id  VARCHAR(32)   NOT NULL,
    code       VARCHAR(32)   NOT NULL,
    name       VARCHAR(128)  NOT NULL,
    type_id    VARCHAR(40)   NOT NULL,
    type_code  VARCHAR(32)   NOT NULL,
    type_name  VARCHAR(64)   NOT NULL,
    version    VARCHAR(16)   NOT NULL,
    status     VARCHAR(16)   NOT NULL,
    content    VARCHAR(4000),
    remark     VARCHAR(500),
    created_at TIMESTAMP     NOT NULL,
    updated_at TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_grc_contract_template_code ON grc_contract_template (tenant_id, code);

CREATE TABLE grc_clause (
    id         VARCHAR(40)   PRIMARY KEY,
    tenant_id  VARCHAR(32)   NOT NULL,
    code       VARCHAR(32)   NOT NULL,
    name       VARCHAR(128)  NOT NULL,
    category   VARCHAR(24)   NOT NULL,
    risk_level VARCHAR(16)   NOT NULL,
    content    VARCHAR(2000) NOT NULL,
    status     VARCHAR(16)   NOT NULL,
    created_at TIMESTAMP     NOT NULL,
    updated_at TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_grc_clause_code ON grc_clause (tenant_id, code);

CREATE TABLE grc_template_clause (
    id          VARCHAR(40) PRIMARY KEY,
    tenant_id   VARCHAR(32) NOT NULL,
    template_id VARCHAR(40) NOT NULL,
    clause_id   VARCHAR(40) NOT NULL,
    sort_order  INT         NOT NULL,
    created_at  TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_grc_template_clause
    ON grc_template_clause (tenant_id, template_id, clause_id);
CREATE INDEX idx_grc_template_clause_template
    ON grc_template_clause (tenant_id, template_id, sort_order);

CREATE TABLE grc_counterparty (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    type        VARCHAR(16)  NOT NULL,
    credit_code VARCHAR(32),
    contact     VARCHAR(64),
    phone       VARCHAR(32),
    email       VARCHAR(128),
    address     VARCHAR(200),
    status      VARCHAR(16)  NOT NULL,
    remark      VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_counterparty_code ON grc_counterparty (tenant_id, code);
CREATE INDEX idx_grc_counterparty_type ON grc_counterparty (tenant_id, type, status);

CREATE TABLE grc_contract (
    id                   VARCHAR(40)    PRIMARY KEY,
    tenant_id            VARCHAR(32)    NOT NULL,
    contract_no          VARCHAR(40)    NOT NULL,
    name                 VARCHAR(128)   NOT NULL,
    type_id              VARCHAR(40)    NOT NULL,
    type_code            VARCHAR(32)    NOT NULL,
    type_name            VARCHAR(64)    NOT NULL,
    counterparty_id      VARCHAR(40)    NOT NULL,
    counterparty_name    VARCHAR(128)   NOT NULL,
    counterparty_type    VARCHAR(16)    NOT NULL,
    amount               DECIMAL(20, 2) NOT NULL,
    currency             VARCHAR(8)     NOT NULL,
    start_date           DATE           NOT NULL,
    end_date             DATE           NOT NULL,
    owner_id             VARCHAR(32),
    owner_name           VARCHAR(64),
    department_id        VARCHAR(32),
    department_name      VARCHAR(64),
    status               VARCHAR(24)    NOT NULL,
    previous_contract_id VARCHAR(40),
    signed_at            TIMESTAMP,
    terminated_at        TIMESTAMP,
    archived_at          TIMESTAMP,
    remark               VARCHAR(500),
    created_at           TIMESTAMP      NOT NULL,
    updated_at           TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_grc_contract_no ON grc_contract (tenant_id, contract_no);
CREATE INDEX idx_grc_contract_status ON grc_contract (tenant_id, status);
CREATE INDEX idx_grc_contract_type ON grc_contract (tenant_id, type_id);
CREATE INDEX idx_grc_contract_counterparty ON grc_contract (tenant_id, counterparty_id);
CREATE INDEX idx_grc_contract_end_date ON grc_contract (tenant_id, end_date);

CREATE TABLE grc_contract_approval (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    contract_id    VARCHAR(40)  NOT NULL,
    action         VARCHAR(16)  NOT NULL,
    decision       VARCHAR(16),
    approver_id    VARCHAR(32),
    approver_name  VARCHAR(64),
    comment        VARCHAR(500),
    created_at     TIMESTAMP    NOT NULL
);

CREATE INDEX idx_grc_approval_contract
    ON grc_contract_approval (tenant_id, contract_id, created_at);

CREATE TABLE grc_contract_signature (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    contract_id VARCHAR(40)  NOT NULL,
    sign_type   VARCHAR(16)  NOT NULL,
    signer_id   VARCHAR(32),
    signer_name VARCHAR(64),
    signed_at   TIMESTAMP    NOT NULL,
    file_name   VARCHAR(200),
    file_ref    VARCHAR(300),
    file_hash   VARCHAR(128),
    remark      VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_grc_signature_contract
    ON grc_contract_signature (tenant_id, contract_id, created_at);

CREATE TABLE grc_contract_change (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    contract_id    VARCHAR(40)    NOT NULL,
    change_no      VARCHAR(40)    NOT NULL,
    change_type    VARCHAR(16)    NOT NULL,
    title          VARCHAR(128)   NOT NULL,
    description    VARCHAR(1000),
    amount_delta   DECIMAL(20, 2) NOT NULL,
    effective_date DATE           NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    operator       VARCHAR(64),
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_grc_change_no
    ON grc_contract_change (tenant_id, contract_id, change_no);
CREATE INDEX idx_grc_change_contract
    ON grc_contract_change (tenant_id, contract_id, created_at);

CREATE TABLE grc_contract_renewal (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    contract_id    VARCHAR(40)    NOT NULL,
    new_contract_id VARCHAR(40)   NOT NULL,
    renewal_no     VARCHAR(40)    NOT NULL,
    old_end_date   DATE           NOT NULL,
    new_start_date DATE           NOT NULL,
    new_end_date   DATE           NOT NULL,
    amount         DECIMAL(20, 2) NOT NULL,
    remark         VARCHAR(500),
    operator       VARCHAR(64),
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_grc_renewal_no
    ON grc_contract_renewal (tenant_id, contract_id, renewal_no);
CREATE INDEX idx_grc_renewal_contract
    ON grc_contract_renewal (tenant_id, contract_id, created_at);

CREATE TABLE grc_contract_milestone (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    contract_id  VARCHAR(40)    NOT NULL,
    name         VARCHAR(128)   NOT NULL,
    sequence     INT            NOT NULL,
    due_date     DATE           NOT NULL,
    status       VARCHAR(16)    NOT NULL,
    owner        VARCHAR(64),
    amount       DECIMAL(20, 2) NOT NULL,
    completed_at TIMESTAMP,
    remark       VARCHAR(500),
    created_at   TIMESTAMP      NOT NULL,
    updated_at   TIMESTAMP      NOT NULL
);

CREATE INDEX idx_grc_milestone_contract
    ON grc_contract_milestone (tenant_id, contract_id, sequence);

CREATE TABLE grc_contract_reminder (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    contract_id   VARCHAR(40)  NOT NULL,
    contract_no   VARCHAR(40)  NOT NULL,
    contract_name VARCHAR(128) NOT NULL,
    reminder_type VARCHAR(16)  NOT NULL,
    due_date      DATE         NOT NULL,
    remind_at     DATE         NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    message       VARCHAR(500) NOT NULL,
    event_id      VARCHAR(40),
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_reminder_key
    ON grc_contract_reminder (tenant_id, contract_id, reminder_type, due_date);
CREATE INDEX idx_grc_reminder_status
    ON grc_contract_reminder (tenant_id, status, remind_at);
