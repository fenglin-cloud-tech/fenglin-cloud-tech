-- FIN-02 P2：云财应收/应付/收款/付款接入统一往来单位主数据（仅加列，不改旧字段/旧数据）
-- 兼容策略：partner_id 可空；customer_id/customer_name/supplier_id/supplier_name 全部保留；
--          未关联时 partner_verified=false 并留痕，旧接口与旧数据行为不变。
-- 幂等：ADD COLUMN IF NOT EXISTS / CREATE INDEX IF NOT EXISTS；
-- 回滚：各表 DROP COLUMN partner_verify_note, partner_verified, partner_id。
SET search_path TO fenglin_finance, public;
SET lock_timeout = '3s';
SET statement_timeout = '60s';

ALTER TABLE fin_receivable ADD COLUMN IF NOT EXISTS partner_id bigint;
ALTER TABLE fin_receivable ADD COLUMN IF NOT EXISTS partner_verified boolean NOT NULL DEFAULT false;
ALTER TABLE fin_receivable ADD COLUMN IF NOT EXISTS partner_verify_note varchar(200);

ALTER TABLE fin_payable ADD COLUMN IF NOT EXISTS partner_id bigint;
ALTER TABLE fin_payable ADD COLUMN IF NOT EXISTS partner_verified boolean NOT NULL DEFAULT false;
ALTER TABLE fin_payable ADD COLUMN IF NOT EXISTS partner_verify_note varchar(200);

ALTER TABLE fin_receipt ADD COLUMN IF NOT EXISTS partner_id bigint;
ALTER TABLE fin_receipt ADD COLUMN IF NOT EXISTS partner_verified boolean NOT NULL DEFAULT false;
ALTER TABLE fin_receipt ADD COLUMN IF NOT EXISTS partner_verify_note varchar(200);

ALTER TABLE fin_payment ADD COLUMN IF NOT EXISTS partner_id bigint;
ALTER TABLE fin_payment ADD COLUMN IF NOT EXISTS partner_verified boolean NOT NULL DEFAULT false;
ALTER TABLE fin_payment ADD COLUMN IF NOT EXISTS partner_verify_note varchar(200);

COMMENT ON COLUMN fin_receivable.partner_id IS '统一往来单位主数据 ID，可空，不建外键';
COMMENT ON COLUMN fin_payable.partner_id IS '统一往来单位主数据 ID，可空，不建外键';
COMMENT ON COLUMN fin_receipt.partner_id IS '统一往来单位主数据 ID，可空，不建外键';
COMMENT ON COLUMN fin_payment.partner_id IS '统一往来单位主数据 ID，可空，不建外键';

CREATE INDEX IF NOT EXISTS idx_ar_partner ON fin_receivable (tenant_id, partner_id)
    WHERE partner_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_ap_partner ON fin_payable (tenant_id, partner_id)
    WHERE partner_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_receipt_partner ON fin_receipt (tenant_id, partner_id)
    WHERE partner_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_payment_partner ON fin_payment (tenant_id, partner_id)
    WHERE partner_id IS NOT NULL;

SET lock_timeout TO DEFAULT;
