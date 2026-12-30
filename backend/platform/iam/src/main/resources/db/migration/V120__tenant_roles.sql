-- IAM 租户角色三表（设计 01 §2.2、04 §4.3，backend/platform/iam V120）。
-- 不改既有全局 role_permission，避免破坏 29 个全局角色与 191 个权限点的语义；
-- 登录/切租户时把租户角色权限与全局角色权限合并。

CREATE TABLE iam_tenant_role (
    tenant_id   VARCHAR(32)  NOT NULL,
    role_code   VARCHAR(32)  NOT NULL,
    role_name   VARCHAR(128) NOT NULL,
    source      VARCHAR(16)  NOT NULL,
    suite_code  VARCHAR(32),
    status      VARCHAR(16)  NOT NULL,
    data_scope_json VARCHAR(1000),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, role_code)
);

CREATE TABLE iam_tenant_role_permission (
    tenant_id  VARCHAR(32) NOT NULL,
    role_code  VARCHAR(32) NOT NULL,
    permission VARCHAR(64) NOT NULL,
    PRIMARY KEY (tenant_id, role_code, permission)
);

CREATE TABLE iam_tenant_role_binding (
    tenant_id VARCHAR(32) NOT NULL,
    user_id   VARCHAR(32) NOT NULL,
    role_code VARCHAR(32) NOT NULL,
    PRIMARY KEY (tenant_id, user_id, role_code)
);

CREATE INDEX idx_iam_tenant_role_suite ON iam_tenant_role (tenant_id, suite_code, status);
CREATE INDEX idx_iam_tenant_role_binding_user ON iam_tenant_role_binding (tenant_id, user_id);
