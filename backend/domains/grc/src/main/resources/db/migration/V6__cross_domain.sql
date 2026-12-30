-- P5 跨域闭环（GRC）：
-- C5 CRM 合同模式：GRC 为合同 SoR，记录 CRM 合同 ID 做幂等与回写；
-- C6 合同生效事件载荷补全项目、税率、付款条件与修订号。

ALTER TABLE grc_contract ADD COLUMN crm_contract_id VARCHAR(40);
ALTER TABLE grc_contract ADD COLUMN project_id VARCHAR(40);
ALTER TABLE grc_contract ADD COLUMN tax_rate DECIMAL(10, 6) NOT NULL DEFAULT 0.130000;
ALTER TABLE grc_contract ADD COLUMN payment_terms VARCHAR(32);

CREATE UNIQUE INDEX uk_grc_contract_crm ON grc_contract (tenant_id, crm_contract_id);
CREATE INDEX idx_grc_contract_project ON grc_contract (tenant_id, project_id);
