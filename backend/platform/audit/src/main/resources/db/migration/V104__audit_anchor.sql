-- 审计日终锚定：按租户（chain_scope）把链尾哈希签名后写入只追加表。
-- 锚定记录与审计记录分离存放，攻击者即使拿到 DBA 权限改写 audit_event，
-- 也无法在锚定链上自洽（每条锚定包含 from_seq/to_seq 与上一锚定的衔接）。

CREATE TABLE audit_anchor (
    id           VARCHAR(40)  PRIMARY KEY,
    scope        VARCHAR(48)  NOT NULL,
    from_seq     BIGINT       NOT NULL,
    to_seq       BIGINT       NOT NULL,
    last_hash    VARCHAR(128) NOT NULL,
    anchor_date  DATE         NOT NULL,
    algorithm    VARCHAR(32)  NOT NULL,
    signature    VARCHAR(1024) NOT NULL,
    key_id       VARCHAR(64)  NOT NULL,
    created_at   TIMESTAMP    NOT NULL
);

CREATE INDEX idx_audit_anchor_scope ON audit_anchor (scope, to_seq);
CREATE UNIQUE INDEX uk_audit_anchor_scope_date ON audit_anchor (scope, anchor_date, to_seq);

-- 审计哈希算法随记录落库，便于 SHA-256 → SM3 平滑迁移与逐条重算校验。
ALTER TABLE audit_event ADD COLUMN hash_algo VARCHAR(16) NOT NULL DEFAULT 'SHA-256';

CREATE INDEX idx_audit_event_occurred ON audit_event (tenant_id, occurred_at);
