CREATE TABLE audit_event (
    id          VARCHAR(40)   PRIMARY KEY,
    tenant_id   VARCHAR(32),
    actor_id    VARCHAR(32),
    actor_name  VARCHAR(64),
    client_id   VARCHAR(32),
    action      VARCHAR(64)   NOT NULL,
    object_type VARCHAR(64),
    object_id   VARCHAR(64),
    result      VARCHAR(16)   NOT NULL,
    detail      VARCHAR(1000),
    request_id  VARCHAR(64),
    ip          VARCHAR(64),
    occurred_at TIMESTAMP     NOT NULL
);

CREATE INDEX idx_audit_tenant_time ON audit_event (tenant_id, occurred_at);
