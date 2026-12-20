-- 统一搜索服务自己的事务性 Outbox 与消费幂等表（与平台各服务保持同一结构）。
-- 回滚说明：可逆（DROP TABLE），生产仅前滚。

CREATE TABLE outbox_event (
    id              VARCHAR(40)  PRIMARY KEY,
    topic           VARCHAR(128) NOT NULL,
    event_type      VARCHAR(64)  NOT NULL,
    tenant_id       VARCHAR(32),
    payload         VARCHAR(8000) NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    attempts        INT          NOT NULL,
    next_attempt_at TIMESTAMP    NOT NULL,
    last_error      VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_outbox_pending ON outbox_event (status, next_attempt_at);

CREATE TABLE consumed_event (
    consumer     VARCHAR(64) NOT NULL,
    event_id     VARCHAR(40) NOT NULL,
    processed_at TIMESTAMP   NOT NULL,
    PRIMARY KEY (consumer, event_id)
);
