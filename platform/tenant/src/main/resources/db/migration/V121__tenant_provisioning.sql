-- 租户开通：tenant 扩展列 + provisioning 实例/步骤 + 租户互斥锁 + 幂等记录。
ALTER TABLE tenant ADD COLUMN industry_code VARCHAR(64) DEFAULT 'GENERAL' NOT NULL;
ALTER TABLE tenant ADD COLUMN parent_tenant_id VARCHAR(32);
ALTER TABLE tenant ADD COLUMN trial_expire_at TIMESTAMP;
ALTER TABLE tenant ADD COLUMN service_expire_at TIMESTAMP;
ALTER TABLE tenant ADD COLUMN subscription_id VARCHAR(40);
ALTER TABLE tenant ADD COLUMN entitlement_version INT DEFAULT 0 NOT NULL;
ALTER TABLE tenant ADD COLUMN updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL;

CREATE TABLE tenant_provisioning (
    provisioning_id VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    template_code   VARCHAR(64),
    status          VARCHAR(32)   NOT NULL,
    current_step    VARCHAR(64),
    idempotency_key VARCHAR(64),
    request_hash    VARCHAR(64),
    request_json    VARCHAR(8000),
    revision        INT           NOT NULL,
    last_error      VARCHAR(500),
    started_at      TIMESTAMP     NOT NULL,
    finished_at     TIMESTAMP
);

CREATE UNIQUE INDEX uk_provisioning_tenant ON tenant_provisioning (tenant_id);
CREATE INDEX idx_provisioning_status ON tenant_provisioning (status);

CREATE TABLE tenant_provisioning_step (
    provisioning_id VARCHAR(40)  NOT NULL,
    step_code       VARCHAR(64)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    attempts        INT          NOT NULL,
    error           VARCHAR(500),
    started_at      TIMESTAMP,
    finished_at     TIMESTAMP,
    PRIMARY KEY (provisioning_id, step_code)
);

CREATE TABLE tenant_operation_lock (
    tenant_id   VARCHAR(32) PRIMARY KEY,
    operation   VARCHAR(32) NOT NULL,
    locked_at   TIMESTAMP   NOT NULL,
    expires_at  TIMESTAMP   NOT NULL,
    owner       VARCHAR(64)
);

CREATE TABLE idempotency_record (
    scope           VARCHAR(64)  NOT NULL,
    idempotency_key VARCHAR(64)  NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    response_json   VARCHAR(8000),
    created_at      TIMESTAMP    NOT NULL,
    PRIMARY KEY (scope, idempotency_key)
);
