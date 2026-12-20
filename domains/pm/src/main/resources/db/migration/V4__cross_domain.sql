-- P5 跨域闭环（PM）：
-- C6 合同生效 → 项目合同投影（合同编号、客户、合同金额、税率）；
-- C8 费用报销审批 → 项目成本（source_type=EXPENSE，按报表 ID 幂等）。

ALTER TABLE pm_project ADD COLUMN contract_id VARCHAR(40);
ALTER TABLE pm_project ADD COLUMN tax_rate DECIMAL(10, 6) NOT NULL DEFAULT 0.130000;
ALTER TABLE pm_cost_entry ADD COLUMN voucher_no VARCHAR(40);

CREATE TABLE pm_project_contract (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    project_id    VARCHAR(40),
    contract_id   VARCHAR(40)    NOT NULL,
    contract_no   VARCHAR(40),
    customer_name VARCHAR(160),
    amount        DECIMAL(20, 2) NOT NULL,
    tax_rate      DECIMAL(10, 6) NOT NULL,
    currency      VARCHAR(8)     NOT NULL,
    effective_at  DATE,
    status        VARCHAR(16)    NOT NULL,
    source_ref    VARCHAR(80)    NOT NULL,
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_contract_source ON pm_project_contract (tenant_id, contract_id);
