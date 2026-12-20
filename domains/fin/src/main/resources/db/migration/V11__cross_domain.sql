-- P5 跨域闭环（FIN）：
-- 1) 往来单位增加外部引用，支持 CRM/SCM 主数据按编码 + external_ref 对齐；
-- 2) 应收/应付发票按来源单据唯一，保证跨域重复投递不重复开票；
-- 3) 合同生效 → 应收计划；PM 成本/收入 → 项目科目映射。

ALTER TABLE fin_business_partner ADD COLUMN external_ref VARCHAR(500);

CREATE INDEX idx_fin_partner_external ON fin_business_partner (tenant_id, external_ref);

-- 同一来源单据只生成一张发票（sourceRef 为跨域幂等键；手工发票 source_ref 为空不受限）。
CREATE UNIQUE INDEX uk_fin_ar_invoice_source ON fin_ar_invoice (tenant_id, source, source_ref);
CREATE UNIQUE INDEX uk_fin_ap_invoice_source ON fin_ap_invoice (tenant_id, source, source_ref);

-- 合同生效事件生成的应收计划（C6）。
CREATE TABLE fin_ar_plan (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    contract_id       VARCHAR(40)    NOT NULL,
    contract_no       VARCHAR(40),
    customer_id       VARCHAR(40),
    customer_code     VARCHAR(32),
    customer_name     VARCHAR(128),
    amount            DECIMAL(20, 4) NOT NULL,
    currency          VARCHAR(8)     NOT NULL,
    tax_rate          DECIMAL(10, 6) NOT NULL,
    billing_cycle     VARCHAR(24)    NOT NULL,
    next_invoice_date DATE,
    status            VARCHAR(16)    NOT NULL,
    source            VARCHAR(24)    NOT NULL,
    source_ref        VARCHAR(64)    NOT NULL,
    remark            VARCHAR(500),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_fin_ar_plan_source ON fin_ar_plan (tenant_id, source, source_ref);
CREATE INDEX idx_fin_ar_plan_contract ON fin_ar_plan (tenant_id, contract_id);

-- PM 成本类型 → 总账科目映射（C7）；未配置时使用内置默认科目。
CREATE TABLE fin_project_account_mapping (
    id              VARCHAR(40) PRIMARY KEY,
    tenant_id       VARCHAR(32) NOT NULL,
    cost_type       VARCHAR(24) NOT NULL,
    gl_account_code VARCHAR(16) NOT NULL,
    created_at      TIMESTAMP   NOT NULL,
    updated_at      TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_fin_project_account ON fin_project_account_mapping (tenant_id, cost_type);
