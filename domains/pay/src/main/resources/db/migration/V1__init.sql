-- 丰麟云人力·薪酬与个税（FL-HCM-03）P0：薪资项目、员工薪资档案、社保公积金配置、
-- 专项附加扣除、月度算薪批次与工资表、个税明细、工资条、银行代发文件与审批留痕。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V100__pay_rls.sql 启用行级安全。

CREATE TABLE pay_salary_item (
    id                  VARCHAR(40)   PRIMARY KEY,
    tenant_id           VARCHAR(32)   NOT NULL,
    code                VARCHAR(32)   NOT NULL,
    name                VARCHAR(64)   NOT NULL,
    item_type           VARCHAR(16)   NOT NULL,
    category            VARCHAR(24)   NOT NULL,
    taxable             BOOLEAN       NOT NULL,
    affects_social_base BOOLEAN       NOT NULL,
    default_amount      DECIMAL(14, 2) NOT NULL,
    status              VARCHAR(16)   NOT NULL,
    sort_order          INT           NOT NULL,
    created_at          TIMESTAMP     NOT NULL,
    updated_at          TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_pay_salary_item_code ON pay_salary_item (tenant_id, code);

CREATE TABLE pay_salary_profile (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    employee_id       VARCHAR(32)    NOT NULL,
    employee_no       VARCHAR(32)    NOT NULL,
    employee_name     VARCHAR(64)    NOT NULL,
    department_id     VARCHAR(32),
    department_name   VARCHAR(64),
    legal_entity_id   VARCHAR(32),
    base_salary       DECIMAL(14, 2) NOT NULL,
    allowance_amount  DECIMAL(14, 2) NOT NULL,
    bonus_amount      DECIMAL(14, 2) NOT NULL,
    other_deduction   DECIMAL(14, 2) NOT NULL,
    social_city       VARCHAR(32)    NOT NULL,
    social_base       DECIMAL(14, 2),
    housing_fund_base DECIMAL(14, 2),
    bank_name         VARCHAR(64),
    bank_account_name VARCHAR(64),
    bank_account_no   VARCHAR(64),
    effective_date    DATE           NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    remark            VARCHAR(500),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pay_salary_profile_employee
    ON pay_salary_profile (tenant_id, employee_id);
CREATE INDEX idx_pay_salary_profile_department
    ON pay_salary_profile (tenant_id, department_id, status);

CREATE TABLE pay_social_config (
    id                          VARCHAR(40)    PRIMARY KEY,
    tenant_id                   VARCHAR(32)    NOT NULL,
    city                        VARCHAR(32)    NOT NULL,
    city_name                   VARCHAR(64)    NOT NULL,
    social_base_min             DECIMAL(14, 2) NOT NULL,
    social_base_max             DECIMAL(14, 2) NOT NULL,
    pension_employee_rate       DECIMAL(8, 4)  NOT NULL,
    pension_employer_rate       DECIMAL(8, 4)  NOT NULL,
    medical_employee_rate       DECIMAL(8, 4)  NOT NULL,
    medical_employer_rate       DECIMAL(8, 4)  NOT NULL,
    unemployment_employee_rate  DECIMAL(8, 4)  NOT NULL,
    unemployment_employer_rate  DECIMAL(8, 4)  NOT NULL,
    injury_employer_rate        DECIMAL(8, 4)  NOT NULL,
    maternity_employer_rate     DECIMAL(8, 4)  NOT NULL,
    housing_fund_base_min       DECIMAL(14, 2) NOT NULL,
    housing_fund_base_max       DECIMAL(14, 2) NOT NULL,
    housing_fund_employee_rate  DECIMAL(8, 4)  NOT NULL,
    housing_fund_employer_rate  DECIMAL(8, 4)  NOT NULL,
    effective_date              DATE           NOT NULL,
    status                      VARCHAR(16)    NOT NULL,
    remark                      VARCHAR(500),
    created_at                  TIMESTAMP      NOT NULL,
    updated_at                  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pay_social_config_city ON pay_social_config (tenant_id, city);

CREATE TABLE pay_special_deduction (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    employee_id    VARCHAR(32)    NOT NULL,
    employee_name  VARCHAR(64)    NOT NULL,
    deduction_type VARCHAR(32)    NOT NULL,
    monthly_amount DECIMAL(12, 2) NOT NULL,
    start_month    VARCHAR(7)     NOT NULL,
    end_month      VARCHAR(7),
    status         VARCHAR(16)    NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_pay_special_deduction_employee
    ON pay_special_deduction (tenant_id, employee_id, start_month);

CREATE TABLE pay_payroll_batch (
    id                       VARCHAR(40)    PRIMARY KEY,
    tenant_id                VARCHAR(32)    NOT NULL,
    batch_no                 VARCHAR(40)    NOT NULL,
    period_no                VARCHAR(7)     NOT NULL,
    status                   VARCHAR(24)    NOT NULL,
    employee_count           INT            NOT NULL,
    gross_total              DECIMAL(16, 2) NOT NULL,
    social_employee_total    DECIMAL(16, 2) NOT NULL,
    social_employer_total    DECIMAL(16, 2) NOT NULL,
    fund_employee_total      DECIMAL(16, 2) NOT NULL,
    fund_employer_total      DECIMAL(16, 2) NOT NULL,
    tax_total                DECIMAL(16, 2) NOT NULL,
    net_total                DECIMAL(16, 2) NOT NULL,
    attendance_closed        BOOLEAN        NOT NULL,
    calculated_at            TIMESTAMP,
    submitted_at             TIMESTAMP,
    approved_at              TIMESTAMP,
    approved_by              VARCHAR(64),
    locked_at                TIMESTAMP,
    remark                   VARCHAR(500),
    created_at               TIMESTAMP      NOT NULL,
    updated_at               TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pay_batch_period ON pay_payroll_batch (tenant_id, period_no);
CREATE UNIQUE INDEX uk_pay_batch_no ON pay_payroll_batch (tenant_id, batch_no);

CREATE TABLE pay_payroll_item (
    id                   VARCHAR(40)    PRIMARY KEY,
    tenant_id            VARCHAR(32)    NOT NULL,
    batch_id             VARCHAR(40)    NOT NULL,
    employee_id          VARCHAR(32)    NOT NULL,
    employee_no          VARCHAR(32)    NOT NULL,
    employee_name        VARCHAR(64)    NOT NULL,
    department_id        VARCHAR(32),
    department_name      VARCHAR(64),
    base_salary          DECIMAL(14, 2) NOT NULL,
    allowance_amount     DECIMAL(14, 2) NOT NULL,
    bonus_amount         DECIMAL(14, 2) NOT NULL,
    overtime_pay         DECIMAL(14, 2) NOT NULL,
    attendance_deduction DECIMAL(14, 2) NOT NULL,
    other_deduction      DECIMAL(14, 2) NOT NULL,
    gross_amount         DECIMAL(14, 2) NOT NULL,
    social_employee      DECIMAL(14, 2) NOT NULL,
    social_employer      DECIMAL(14, 2) NOT NULL,
    fund_employee        DECIMAL(14, 2) NOT NULL,
    fund_employer        DECIMAL(14, 2) NOT NULL,
    special_deduction    DECIMAL(14, 2) NOT NULL,
    taxable_income       DECIMAL(14, 2) NOT NULL,
    tax_amount           DECIMAL(14, 2) NOT NULL,
    net_amount           DECIMAL(14, 2) NOT NULL,
    absent_days          DECIMAL(6, 2)  NOT NULL,
    unpaid_leave_days    DECIMAL(6, 2)  NOT NULL,
    leave_days           DECIMAL(6, 2)  NOT NULL,
    overtime_hours       DECIMAL(8, 2)  NOT NULL,
    cumulative_income    DECIMAL(16, 2) NOT NULL,
    cumulative_tax       DECIMAL(16, 2) NOT NULL,
    remark               VARCHAR(500),
    created_at           TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pay_item_batch_employee
    ON pay_payroll_item (tenant_id, batch_id, employee_id);
CREATE INDEX idx_pay_item_batch ON pay_payroll_item (tenant_id, batch_id);

CREATE TABLE pay_tax_record (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    period_no         VARCHAR(7)     NOT NULL,
    employee_id       VARCHAR(32)    NOT NULL,
    employee_name     VARCHAR(64)    NOT NULL,
    gross_amount      DECIMAL(14, 2) NOT NULL,
    social_employee   DECIMAL(14, 2) NOT NULL,
    fund_employee     DECIMAL(14, 2) NOT NULL,
    special_deduction DECIMAL(14, 2) NOT NULL,
    basic_deduction   DECIMAL(14, 2) NOT NULL,
    taxable_income    DECIMAL(14, 2) NOT NULL,
    cumulative_income DECIMAL(16, 2) NOT NULL,
    cumulative_taxable DECIMAL(16, 2) NOT NULL,
    tax_rate          DECIMAL(6, 4)  NOT NULL,
    quick_deduction   DECIMAL(12, 2) NOT NULL,
    cumulative_tax    DECIMAL(14, 2) NOT NULL,
    period_tax        DECIMAL(14, 2) NOT NULL,
    created_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pay_tax_period_employee
    ON pay_tax_record (tenant_id, period_no, employee_id);
CREATE INDEX idx_pay_tax_employee ON pay_tax_record (tenant_id, employee_id, period_no);

CREATE TABLE pay_payslip (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    batch_id       VARCHAR(40)    NOT NULL,
    period_no      VARCHAR(7)     NOT NULL,
    employee_id    VARCHAR(32)    NOT NULL,
    employee_no    VARCHAR(32)    NOT NULL,
    employee_name  VARCHAR(64)    NOT NULL,
    department_name VARCHAR(64),
    gross_amount   DECIMAL(14, 2) NOT NULL,
    social_insurance DECIMAL(14, 2) NOT NULL,
    housing_fund   DECIMAL(14, 2) NOT NULL,
    tax_amount     DECIMAL(14, 2) NOT NULL,
    net_amount     DECIMAL(14, 2) NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    issued_at      TIMESTAMP      NOT NULL,
    issued_by      VARCHAR(64),
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pay_payslip_batch_employee
    ON pay_payslip (tenant_id, batch_id, employee_id);
CREATE INDEX idx_pay_payslip_period ON pay_payslip (tenant_id, period_no, employee_id);

CREATE TABLE pay_bank_file (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    batch_id     VARCHAR(40)    NOT NULL,
    file_no      VARCHAR(40)    NOT NULL,
    bank_code    VARCHAR(32)    NOT NULL,
    file_name    VARCHAR(128)   NOT NULL,
    total_amount DECIMAL(16, 2) NOT NULL,
    record_count INT            NOT NULL,
    status       VARCHAR(16)    NOT NULL,
    content      VARCHAR(8000)  NOT NULL,
    generated_at TIMESTAMP      NOT NULL,
    generated_by VARCHAR(64),
    created_at   TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pay_bank_file_batch ON pay_bank_file (tenant_id, batch_id);

CREATE TABLE pay_approval (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    batch_id      VARCHAR(40)  NOT NULL,
    action        VARCHAR(16)  NOT NULL,
    decision      VARCHAR(16),
    operator_id   VARCHAR(32),
    operator_name VARCHAR(64),
    comment       VARCHAR(500),
    created_at    TIMESTAMP    NOT NULL
);

CREATE INDEX idx_pay_approval_batch ON pay_approval (tenant_id, batch_id, created_at);

CREATE TABLE pay_attendance_snapshot (
    tenant_id         VARCHAR(32)   NOT NULL,
    employee_id       VARCHAR(32)   NOT NULL,
    period_no         VARCHAR(7)    NOT NULL,
    work_days         INT           NOT NULL,
    present_days      INT           NOT NULL,
    absent_days       DECIMAL(6, 2) NOT NULL,
    leave_days        DECIMAL(6, 2) NOT NULL,
    unpaid_leave_days DECIMAL(6, 2) NOT NULL,
    overtime_hours    DECIMAL(8, 2) NOT NULL,
    month_closed      BOOLEAN       NOT NULL,
    synced_at         TIMESTAMP     NOT NULL,
    synced_by         VARCHAR(64),
    PRIMARY KEY (tenant_id, employee_id, period_no)
);
