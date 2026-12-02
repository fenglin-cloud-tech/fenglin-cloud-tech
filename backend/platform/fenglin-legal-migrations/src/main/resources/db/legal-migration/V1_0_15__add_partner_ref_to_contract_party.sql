-- FIN-02 P2：云法合同相对方接入统一往来单位主数据（仅加列，不改旧字段/旧数据）
-- 兼容策略：partner_id 可空；相对方 name/uscc/contact_* 文本字段全部保留；
--          未关联时 partner_verified=false 并留痕，旧接口与旧数据行为不变。
-- 幂等：ADD COLUMN IF NOT EXISTS / CREATE INDEX IF NOT EXISTS；
-- 回滚：DROP COLUMN partner_verify_note, partner_verified, partner_id。
SET search_path TO fenglin_legal, public;
SET lock_timeout = '3s';
SET statement_timeout = '60s';

ALTER TABLE legal_contract_party ADD COLUMN IF NOT EXISTS partner_id bigint;
ALTER TABLE legal_contract_party ADD COLUMN IF NOT EXISTS partner_verified boolean NOT NULL DEFAULT false;
ALTER TABLE legal_contract_party ADD COLUMN IF NOT EXISTS partner_verify_note varchar(200);

COMMENT ON COLUMN legal_contract_party.partner_id IS '统一往来单位主数据 ID，可空，不建外键';
COMMENT ON COLUMN legal_contract_party.partner_verified IS '是否已关联并校验主数据；历史数据默认 false';
COMMENT ON COLUMN legal_contract_party.partner_verify_note IS '未校验原因（如：未关联主数据）';

CREATE INDEX IF NOT EXISTS idx_contract_party_partner ON legal_contract_party (tenant_id, partner_id)
    WHERE partner_id IS NOT NULL;

SET lock_timeout TO DEFAULT;
