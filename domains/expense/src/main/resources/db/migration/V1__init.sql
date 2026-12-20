CREATE TABLE expense_report (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    report_no    VARCHAR(40)    NOT NULL,
    applicant    VARCHAR(64)    NOT NULL,
    amount       DECIMAL(20, 4) NOT NULL,
    currency     VARCHAR(3)     NOT NULL,
    category     VARCHAR(32)    NOT NULL,
    status       VARCHAR(16)    NOT NULL,
    submitted_at TIMESTAMP      NOT NULL
);

CREATE INDEX idx_expense_tenant_time ON expense_report (tenant_id, submitted_at);
