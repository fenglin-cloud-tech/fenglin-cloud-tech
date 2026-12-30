-- 租户级套件自定义（覆盖层）：字段/菜单/流程/报表/字典/开关六类。
-- 只增不改：发布生成新版本，回滚生成新版本（内容等于目标版本），历史表只追加。
-- 设计来源：any-01 §5.4 V127。

CREATE TABLE tenant_suite_customization (
    customization_id VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    suite_code       VARCHAR(32)    NOT NULL,
    object_type      VARCHAR(16)    NOT NULL,
    target_unit_code VARCHAR(32),
    status           VARCHAR(16)    NOT NULL,
    version          INT            NOT NULL,
    effective_at     TIMESTAMP,
    payload_json     VARCHAR(200000) NOT NULL,
    validation_json  VARCHAR(8000),
    description      VARCHAR(500),
    created_by       VARCHAR(64),
    updated_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL,
    CONSTRAINT uk_tsc_version UNIQUE (tenant_id, suite_code, object_type, version)
);

CREATE INDEX idx_tsc_tenant ON tenant_suite_customization (tenant_id, status);
CREATE INDEX idx_tsc_suite ON tenant_suite_customization (tenant_id, suite_code, object_type);

CREATE TABLE tenant_suite_customization_history (
    history_id       VARCHAR(40)    PRIMARY KEY,
    customization_id VARCHAR(40)    NOT NULL,
    tenant_id        VARCHAR(32)    NOT NULL,
    suite_code       VARCHAR(32)    NOT NULL,
    object_type      VARCHAR(16)    NOT NULL,
    version          INT            NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    payload_json     VARCHAR(200000) NOT NULL,
    validation_json  VARCHAR(8000),
    change_summary   VARCHAR(500),
    published_at     TIMESTAMP,
    published_by     VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL
);

CREATE INDEX idx_tsch_customization ON tenant_suite_customization_history (customization_id, version);
CREATE INDEX idx_tsch_tenant ON tenant_suite_customization_history (tenant_id, suite_code, object_type);
