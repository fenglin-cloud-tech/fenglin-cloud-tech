-- 审计哈希链：每条记录保存前序哈希与自身哈希，按租户（chain_scope）串行。
-- 说明：
--   1) 本迁移同时适用于 H2（本地/测试）与 PostgreSQL（生产），只做加列与索引；
--   2) chain_scope 取 tenant_id，平台级事件（无租户）统一归入 __platform__；
--   3) 历史数据 chain_seq 为 NULL，校验时单独统计为“迁移前记录”，不参与链计算；
--   4) 链校验与篡改检测接口见 AuditController /api/audit/chain/verify。

ALTER TABLE audit_event ADD COLUMN chain_scope VARCHAR(32);
ALTER TABLE audit_event ADD COLUMN chain_seq BIGINT;
ALTER TABLE audit_event ADD COLUMN prev_hash VARCHAR(64);
ALTER TABLE audit_event ADD COLUMN record_hash VARCHAR(64);

CREATE UNIQUE INDEX uk_audit_chain_scope_seq ON audit_event (chain_scope, chain_seq);
CREATE INDEX idx_audit_action_time ON audit_event (tenant_id, action, occurred_at);
CREATE INDEX idx_audit_scope_time ON audit_event (chain_scope, occurred_at);

COMMENT ON COLUMN audit_event.chain_scope IS '哈希链作用域：tenant_id 或 __platform__';
COMMENT ON COLUMN audit_event.chain_seq IS '作用域内单调递增序号（从 1 开始）';
COMMENT ON COLUMN audit_event.prev_hash IS '前一条记录的 record_hash；首条为 64 个 0';
COMMENT ON COLUMN audit_event.record_hash IS '本条记录 SHA-256 链哈希';
