-- 丰麟云枢 · 教育域（fl-biz-edu）V1：基础设施表（Outbox、消费幂等、单号序列、写接口幂等）。
-- 口径与平台其他域一致（docs/vertical-prd/00-common-contract.md §6、§10）。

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

CREATE INDEX idx_edu_outbox_pending ON outbox_event (status, next_attempt_at);

CREATE TABLE consumed_event (
    consumer     VARCHAR(64) NOT NULL,
    event_id     VARCHAR(40) NOT NULL,
    processed_at TIMESTAMP   NOT NULL,
    PRIMARY KEY (consumer, event_id)
);

-- 业务单号：租户 + 单据类型级原子自增，格式 {prefix}{yyyyMMdd}{6 位} 由应用层拼接。
CREATE TABLE edu_sequence (
    tenant_id VARCHAR(32) NOT NULL,
    seq_key   VARCHAR(64) NOT NULL,
    next_val  INTEGER     NOT NULL,
    PRIMARY KEY (tenant_id, seq_key)
);

-- 写接口幂等：同租户同 scope 同键回放首次响应；同键不同请求返回 FL100409。
CREATE TABLE edu_idempotency (
    tenant_id       VARCHAR(32) NOT NULL,
    scope           VARCHAR(96) NOT NULL,
    idempotency_key VARCHAR(120) NOT NULL,
    request_hash    VARCHAR(64) NOT NULL,
    response_json   VARCHAR(8000),
    created_at      TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, scope, idempotency_key)
);
