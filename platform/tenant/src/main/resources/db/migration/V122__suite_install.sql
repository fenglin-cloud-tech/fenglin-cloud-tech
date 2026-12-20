-- 租户套件实例、单元订阅、权益快照与功能开关。
-- 设计来源：01-行业套件设计.md §2.2、04-接口与错误码.md §4.3（V122）。

CREATE TABLE tenant_suite_install (
    install_id      VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    suite_code      VARCHAR(32)  NOT NULL,
    suite_version   VARCHAR(32)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    operation       VARCHAR(16)  NOT NULL DEFAULT 'INSTALL',
    mode            VARCHAR(16)  NOT NULL,
    sample_data     BOOLEAN      NOT NULL,
    idempotency_key VARCHAR(80)  NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    options_json    VARCHAR(4000),
    current_step    VARCHAR(64),
    revision        INT          NOT NULL,
    last_error      VARCHAR(1000),
    provisioning_id VARCHAR(40),
    started_at      TIMESTAMP    NOT NULL,
    finished_at     TIMESTAMP,
    created_by      VARCHAR(64),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_tenant_suite_install_idem
    ON tenant_suite_install (tenant_id, suite_code, suite_version, idempotency_key);
CREATE INDEX idx_tenant_suite_install_status
    ON tenant_suite_install (tenant_id, status, updated_at);

CREATE TABLE tenant_suite_install_step (
    install_id   VARCHAR(40)  NOT NULL,
    step_code    VARCHAR(64)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    attempts     INT          NOT NULL,
    payload_json VARCHAR(4000),
    error        VARCHAR(1000),
    started_at   TIMESTAMP,
    finished_at  TIMESTAMP,
    PRIMARY KEY (install_id, step_code)
);

CREATE TABLE tenant_unit_subscription (
    tenant_id    VARCHAR(32) NOT NULL,
    unit_code    VARCHAR(32) NOT NULL,
    source       VARCHAR(16) NOT NULL,
    suite_code   VARCHAR(32) NOT NULL DEFAULT '',
    app_ids      VARCHAR(500),
    suite_version VARCHAR(32),
    status       VARCHAR(16) NOT NULL,
    install_id   VARCHAR(40),
    effective_at TIMESTAMP   NOT NULL,
    expire_at    TIMESTAMP,
    updated_by   VARCHAR(64),
    PRIMARY KEY (tenant_id, unit_code, source, suite_code)
);

CREATE INDEX idx_tenant_unit_subscription_status
    ON tenant_unit_subscription (tenant_id, status);

CREATE TABLE tenant_entitlement (
    tenant_id       VARCHAR(32)  NOT NULL,
    entitlement_key VARCHAR(64)  NOT NULL,
    value_json      VARCHAR(4000) NOT NULL,
    value_type      VARCHAR(16)  NOT NULL,
    source          VARCHAR(16)  NOT NULL,
    effective_at    TIMESTAMP    NOT NULL,
    expire_at       TIMESTAMP,
    version         INT          NOT NULL,
    updated_at      TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, entitlement_key)
);

CREATE TABLE tenant_feature_flag (
    tenant_id   VARCHAR(32)  NOT NULL,
    flag_key    VARCHAR(64)  NOT NULL,
    enabled     BOOLEAN      NOT NULL,
    source      VARCHAR(16)  NOT NULL,
    suite_code  VARCHAR(32),
    updated_by  VARCHAR(64),
    updated_at  TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, flag_key)
);

-- 套件预置内容落地记录：主数据 / KPI / 示例单据。
-- 目标域尚未提供 /api/internal/{domain}/suite-bootstrap（见 05 的 T4-19~T4-25），
-- 本表先按 owner_domain + natural_key 幂等登记安装产物，供域适配器或实施工具消费。
CREATE TABLE tenant_suite_bootstrap (
    tenant_id      VARCHAR(32)  NOT NULL,
    bootstrap_type VARCHAR(16)  NOT NULL,
    data_set       VARCHAR(64)  NOT NULL,
    natural_key    VARCHAR(128) NOT NULL,
    owner_domain   VARCHAR(16),
    suite_code     VARCHAR(32)  NOT NULL,
    suite_version  VARCHAR(32)  NOT NULL,
    install_id     VARCHAR(40)  NOT NULL,
    payload_json   VARCHAR(4000) NOT NULL,
    sample_flag    BOOLEAN      NOT NULL,
    applied_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, bootstrap_type, data_set, natural_key)
);
