-- 租户开通自动创建管理员账号：记录 IAM 内部账号与一次性激活链接（仅管理端可读）。
CREATE TABLE tenant_admin_account (
    tenant_id             VARCHAR(32) PRIMARY KEY,
    user_id               VARCHAR(40) NOT NULL,
    username              VARCHAR(64) NOT NULL,
    employee_id           VARCHAR(64) NOT NULL,
    status                VARCHAR(16) NOT NULL,
    activation_link       VARCHAR(500),
    activation_expires_at TIMESTAMP,
    provisioning_id       VARCHAR(40),
    created_at            TIMESTAMP   NOT NULL,
    updated_at            TIMESTAMP   NOT NULL
);
