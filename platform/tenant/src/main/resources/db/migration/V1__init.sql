CREATE TABLE tenant (
    tenant_id       VARCHAR(32)  PRIMARY KEY,
    tenant_code     VARCHAR(32)  NOT NULL UNIQUE,
    tenant_name     VARCHAR(128) NOT NULL,
    isolation_level INT          NOT NULL,
    plan_code       VARCHAR(32)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    seat_quota      INT          NOT NULL,
    created_at      TIMESTAMP    NOT NULL
);
