-- 员工账号绑定：HCM 入职开通 IAM 账号时建立 employee_id 与 tenant_id 的绑定关系。
-- 账号本体仍在 app_user，绑定关系单独建表以保持租户隔离与可审计。

CREATE TABLE iam_employee_account (
    user_id       VARCHAR(32) NOT NULL PRIMARY KEY,
    tenant_id     VARCHAR(32) NOT NULL,
    employee_id   VARCHAR(32) NOT NULL,
    department_id VARCHAR(32),
    position_id   VARCHAR(32),
    status        VARCHAR(16) NOT NULL,
    created_at    TIMESTAMP   NOT NULL,
    updated_at    TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_iam_employee_account ON iam_employee_account (tenant_id, employee_id);
CREATE INDEX idx_iam_employee_account_user ON iam_employee_account (user_id);
