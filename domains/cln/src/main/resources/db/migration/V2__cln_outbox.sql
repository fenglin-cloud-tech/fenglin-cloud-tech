-- 事务性 Outbox、消费幂等与写接口幂等（与平台其他域口径一致）。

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

CREATE INDEX idx_cln_outbox_pending ON outbox_event (status, next_attempt_at);

CREATE TABLE consumed_event (
    consumer     VARCHAR(64) NOT NULL,
    event_id     VARCHAR(40) NOT NULL,
    processed_at TIMESTAMP   NOT NULL,
    PRIMARY KEY (consumer, event_id)
);

-- 业务单号序列：按租户 + 单据类型原子自增，避免并发下同一单号重复。
CREATE TABLE cln_sequence (
    tenant_id VARCHAR(32) NOT NULL,
    seq_key   VARCHAR(32) NOT NULL,
    next_val  INTEGER     NOT NULL,
    PRIMARY KEY (tenant_id, seq_key)
);

-- 写接口幂等：scope + key 唯一，保存请求摘要与首次响应快照，重复请求回放首次结果。
CREATE TABLE cln_idempotency (
    tenant_id       VARCHAR(32) NOT NULL,
    scope           VARCHAR(96) NOT NULL,
    idempotency_key VARCHAR(80) NOT NULL,
    request_hash    VARCHAR(64) NOT NULL,
    response_json   VARCHAR(8000),
    created_at      TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, scope, idempotency_key)
);
