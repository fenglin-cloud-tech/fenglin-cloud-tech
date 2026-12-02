-- FIN-02 P2：云服工单接入统一往来单位主数据（仅加列，不改旧字段/旧数据）
-- 口径说明：现有 svc_ticket 只有 requester_id/contact_enc，没有客户字段；本迁移只新增 partner_id，
--          不新增客户名称字段、不改 requester/contact 语义，旧接口与旧数据行为不变。
-- 幂等：ADD COLUMN IF NOT EXISTS / CREATE INDEX IF NOT EXISTS；
-- 回滚：DROP COLUMN partner_verify_note, partner_verified, partner_id。
SET search_path TO fenglin_service, public;
SET lock_timeout = '3s';
SET statement_timeout = '60s';

ALTER TABLE svc_ticket ADD COLUMN IF NOT EXISTS partner_id bigint;
ALTER TABLE svc_ticket ADD COLUMN IF NOT EXISTS partner_verified boolean NOT NULL DEFAULT false;
ALTER TABLE svc_ticket ADD COLUMN IF NOT EXISTS partner_verify_note varchar(200);

COMMENT ON COLUMN svc_ticket.partner_id IS '统一往来单位主数据 ID（工单客户），可空，不建外键';
COMMENT ON COLUMN svc_ticket.partner_verified IS '是否已关联并校验主数据；历史数据默认 false';
COMMENT ON COLUMN svc_ticket.partner_verify_note IS '未校验原因（如：未关联主数据）';

CREATE INDEX IF NOT EXISTS idx_ticket_partner ON svc_ticket (tenant_id, partner_id)
    WHERE partner_id IS NOT NULL;

SET lock_timeout TO DEFAULT;
