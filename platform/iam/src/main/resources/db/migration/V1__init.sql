CREATE TABLE app_user (
    id            VARCHAR(32)  PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(64)  NOT NULL,
    status        VARCHAR(16)  NOT NULL
);

CREATE TABLE tenant_membership (
    user_id     VARCHAR(32)  NOT NULL,
    tenant_id   VARCHAR(32)  NOT NULL,
    tenant_name VARCHAR(128) NOT NULL,
    roles       VARCHAR(200) NOT NULL,
    PRIMARY KEY (user_id, tenant_id)
);

CREATE INDEX idx_membership_tenant ON tenant_membership (tenant_id);

CREATE TABLE role_permission (
    role       VARCHAR(32) NOT NULL,
    permission VARCHAR(64) NOT NULL,
    PRIMARY KEY (role, permission)
);
