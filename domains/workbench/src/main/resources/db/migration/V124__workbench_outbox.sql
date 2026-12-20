-- 工作台 Outbox 已在 V2__eventbus.sql 建立；本迁移补充投递索引与内部写幂等表。
-- 回滚说明：可逆（DROP TABLE/INDEX），生产仅前滚。

CREATE INDEX idx_outbox_event_tenant ON outbox_event (tenant_id, status, next_attempt_at);

CREATE TABLE wb_idempotency (
    tenant_id  VARCHAR(32)   NOT NULL,
    idem_key   VARCHAR(80)   NOT NULL,
    scope      VARCHAR(64)   NOT NULL,
    response   VARCHAR(4000) NOT NULL,
    created_at TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, idem_key)
);
