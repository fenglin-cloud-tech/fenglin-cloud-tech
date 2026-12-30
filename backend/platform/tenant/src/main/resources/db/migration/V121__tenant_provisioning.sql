-- 租户开通与并发控制。
-- 设计来源：01-行业套件设计.md §7、04-接口与错误码.md §4.3（V121）。

ALTER TABLE tenant ADD COLUMN industry_code VARCHAR(64) DEFAULT 'GENERAL';
ALTER TABLE tenant ADD COLUMN parent_tenant_id VARCHAR(32);
ALTER TABLE tenant ADD COLUMN trial_expire_at TIMESTAMP;
ALTER TABLE tenant ADD COLUMN service_expire_at TIMESTAMP;
ALTER TABLE tenant ADD COLUMN subscription_id VARCHAR(64);
ALTER TABLE tenant ADD COLUMN entitlement_version INT DEFAULT 0;
ALTER TABLE tenant ADD COLUMN updated_at TIMESTAMP;

UPDATE tenant SET industry_code = 'GENERAL' WHERE industry_code IS NULL;
UPDATE tenant SET entitlement_version = 0 WHERE entitlement_version IS NULL;

CREATE TABLE tenant_provisioning (
    provisioning_id VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    tenant_code     VARCHAR(32)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    current_step    VARCHAR(64),
    idempotency_key VARCHAR(80)  NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    request_json    VARCHAR(8000),
    suite_codes     VARCHAR(500),
    revision        INT          NOT NULL,
    last_error      VARCHAR(1000),
    started_at      TIMESTAMP    NOT NULL,
    finished_at     TIMESTAMP,
    created_by      VARCHAR(64)
);

CREATE UNIQUE INDEX uk_tenant_provisioning_idem
    ON tenant_provisioning (tenant_id, idempotency_key);
CREATE INDEX idx_tenant_provisioning_status ON tenant_provisioning (status, started_at);

CREATE TABLE tenant_provisioning_step (
    provisioning_id VARCHAR(40)  NOT NULL,
    step_code       VARCHAR(64)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    attempts        INT          NOT NULL,
    payload_json    VARCHAR(4000),
    error           VARCHAR(1000),
    started_at      TIMESTAMP,
    finished_at     TIMESTAMP,
    PRIMARY KEY (provisioning_id, step_code)
);

CREATE TABLE tenant_operation_lock (
    tenant_id   VARCHAR(32) PRIMARY KEY,
    operation   VARCHAR(16) NOT NULL,
    owner       VARCHAR(64) NOT NULL,
    locked_at   TIMESTAMP   NOT NULL,
    expires_at  TIMESTAMP   NOT NULL
);

CREATE TABLE idempotency_record (
    tenant_id       VARCHAR(32)  NOT NULL,
    scope           VARCHAR(64)  NOT NULL,
    idempotency_key VARCHAR(80)  NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    resource_id     VARCHAR(64),
    status          VARCHAR(16)  NOT NULL,
    created_at      TIMESTAMP    NOT NULL,
    expires_at      TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, scope, idempotency_key)
);

CREATE INDEX idx_idempotency_expires ON idempotency_record (expires_at);
