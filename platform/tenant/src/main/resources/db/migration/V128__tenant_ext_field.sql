-- 租户扩展字段定义（零 DDL）：优先写各域既有 ext_json，未改造域使用 tenant_ext_value 兜底。
-- 设计来源：any-01 §5.3、§5.4 V128。

CREATE TABLE tenant_ext_field (
    tenant_id   VARCHAR(32)  NOT NULL,
    domain      VARCHAR(16)  NOT NULL,
    entity      VARCHAR(64)  NOT NULL,
    field_code  VARCHAR(64)  NOT NULL,
    field_type  VARCHAR(16)  NOT NULL,
    required    BOOLEAN      NOT NULL,
    enum_json   VARCHAR(8000),
    default_json VARCHAR(4000),
    status      VARCHAR(16)  NOT NULL,
    version     INT          NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, domain, entity, field_code)
);
