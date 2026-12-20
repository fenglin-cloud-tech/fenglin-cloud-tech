-- 套件安装实例、单元订阅事实与权益快照（租户级）。
CREATE TABLE tenant_suite_install (
    install_id      VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    suite_code      VARCHAR(32)  NOT NULL,
    suite_version   VARCHAR(16)  NOT NULL,
    status          VARCHAR(32)  NOT NULL,
    mode            VARCHAR(16)  NOT NULL,
    sample_data     BOOLEAN      NOT NULL,
    idempotency_key VARCHAR(64),
    request_hash    VARCHAR(64),
    options_json    VARCHAR(4000),
    current_step    VARCHAR(64),
    revision        INT          NOT NULL,
    last_error      VARCHAR(500),
    started_at      TIMESTAMP    NOT NULL,
    finished_at     TIMESTAMP,
    created_by      VARCHAR(64)
);

CREATE INDEX idx_suite_install_active ON tenant_suite_install (tenant_id, suite_code, status);
CREATE INDEX idx_suite_install_tenant ON tenant_suite_install (tenant_id, started_at);

CREATE TABLE tenant_suite_install_step (
    install_id  VARCHAR(40)  NOT NULL,
    step_code   VARCHAR(64)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    attempts    INT          NOT NULL,
    payload_json VARCHAR(4000),
    error       VARCHAR(500),
    started_at  TIMESTAMP,
    finished_at TIMESTAMP,
    PRIMARY KEY (install_id, step_code)
);

CREATE TABLE tenant_unit_subscription (
    tenant_id     VARCHAR(32)  NOT NULL,
    unit_code     VARCHAR(32)  NOT NULL,
    source        VARCHAR(16)  NOT NULL,
    suite_code    VARCHAR(32)  NOT NULL,
    app_ids       VARCHAR(1000),
    suite_version VARCHAR(16),
    status        VARCHAR(16)  NOT NULL,
    effective_at  TIMESTAMP    NOT NULL,
    expire_at     TIMESTAMP,
    updated_by    VARCHAR(64),
    PRIMARY KEY (tenant_id, unit_code, source, suite_code)
);

CREATE INDEX idx_unit_subscription_tenant ON tenant_unit_subscription (tenant_id, status);

CREATE TABLE tenant_entitlement (
    tenant_id       VARCHAR(32)   NOT NULL,
    entitlement_key VARCHAR(64)   NOT NULL,
    value_json      VARCHAR(2000),
    value_type      VARCHAR(16)   NOT NULL,
    source          VARCHAR(16)   NOT NULL,
    effective_at    TIMESTAMP     NOT NULL,
    expire_at       TIMESTAMP,
    version         INT           NOT NULL,
    updated_at      TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, entitlement_key)
);

CREATE INDEX idx_entitlement_tenant ON tenant_entitlement (tenant_id, version);

CREATE TABLE tenant_feature_flag (
    tenant_id  VARCHAR(32)  NOT NULL,
    flag_key   VARCHAR(64)  NOT NULL,
    enabled    BOOLEAN      NOT NULL,
    source     VARCHAR(16)  NOT NULL,
    updated_by VARCHAR(64),
    updated_at TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, flag_key)
);
