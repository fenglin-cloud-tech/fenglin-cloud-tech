-- FIN-02 P2：云销客户接入统一往来单位主数据（仅加列，不改旧字段/旧数据）
-- 兼容策略：partner_id 可空；旧字段 name/uscc/mobile_* 全部保留；未关联时 partner_verified=false 并留痕。
-- 幂等：ADD COLUMN IF NOT EXISTS / CREATE INDEX IF NOT EXISTS；回滚：DROP COLUMN partner_verify_note, partner_verified, partner_id;
SET search_path TO fenglin_crm, public;
SET lock_timeout = '3s';
SET statement_timeout = '60s';

ALTER TABLE crm_customer ADD COLUMN IF NOT EXISTS partner_id bigint;
ALTER TABLE crm_customer ADD COLUMN IF NOT EXISTS partner_verified boolean NOT NULL DEFAULT false;
ALTER TABLE crm_customer ADD COLUMN IF NOT EXISTS partner_verify_note varchar(200);

COMMENT ON COLUMN crm_customer.partner_id IS '统一往来单位主数据 ID（fenglin_mdm.mdm_business_partner.id），可空，不建外键';
COMMENT ON COLUMN crm_customer.partner_verified IS '是否已关联并校验主数据；历史数据默认 false';
COMMENT ON COLUMN crm_customer.partner_verify_note IS '未校验原因（如：未关联主数据）';

CREATE INDEX IF NOT EXISTS idx_cust_partner ON crm_customer (tenant_id, partner_id)
    WHERE partner_id IS NOT NULL;

SET lock_timeout TO DEFAULT;
