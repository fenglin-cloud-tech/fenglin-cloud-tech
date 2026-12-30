-- 事务性 Outbox（结构同 backend/platform/eventbus，设计 02 §8.3、迁移 I-03）。
-- 回滚：事件未外发时可直接 DROP；已外发需先确认无消费方依赖。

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
