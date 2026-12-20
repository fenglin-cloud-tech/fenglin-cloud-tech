-- 租户扩展字段值兜底表（无 DDL）：未改造 ext_json 的业务域使用本表承载自定义值。
-- 设计来源：any-01 §5.4 V129。

CREATE TABLE tenant_ext_value (
    tenant_id   VARCHAR(32)   NOT NULL,
    domain      VARCHAR(16)   NOT NULL,
    entity      VARCHAR(64)   NOT NULL,
    entity_id   VARCHAR(40)   NOT NULL,
    field_code  VARCHAR(64)   NOT NULL,
    value_text  VARCHAR(4000),
    value_num   DECIMAL(24,6),
    value_json  VARCHAR(8000),
    version     INT           NOT NULL,
    updated_at  TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, domain, entity, entity_id, field_code)
);

CREATE INDEX idx_tev_entity ON tenant_ext_value (tenant_id, domain, entity, entity_id);
