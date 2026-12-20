-- 连接器平台（fl_mid_integration）结构初始化。
-- 设计来源：docs/design-any/02-连接器平台.md §10、§13 迁移编号 I-01。
-- 说明：JSON 字段统一存 VARCHAR 文本（H2 本地/测试与 PostgreSQL 行为一致），
--      应用层用 Jackson 序列化；PostgreSQL 可在后续迁移中改为 JSONB + GIN。
-- 回滚：整库新建，直接删除本服务库即可；不支持单表回滚。

CREATE TABLE connector_definition (
    connector_code   VARCHAR(32)     PRIMARY KEY,
    name             VARCHAR(128)    NOT NULL,
    vendor           VARCHAR(64),
    domain           VARCHAR(16)     NOT NULL,
    protocol         VARCHAR(16)     NOT NULL,
    direction        VARCHAR(16)     NOT NULL,
    auth_types       VARCHAR(200)    NOT NULL,
    version          VARCHAR(32)     NOT NULL,
    certification    VARCHAR(16)     NOT NULL,
    status           VARCHAR(16)     NOT NULL,
    description      VARCHAR(1000),
    objects_json     VARCHAR(200000) NOT NULL,
    object_count     INT             NOT NULL,
    created_at       TIMESTAMP       NOT NULL
);
CREATE INDEX idx_cd_domain ON connector_definition (domain, status);

CREATE TABLE connector_instance (
    instance_id              VARCHAR(40)  PRIMARY KEY,
    tenant_id                VARCHAR(32)  NOT NULL,
    connector_code           VARCHAR(32)  NOT NULL,
    name                     VARCHAR(128) NOT NULL,
    endpoint                 VARCHAR(500) NOT NULL,
    auth_type                VARCHAR(32)  NOT NULL,
    credential_cipher        VARCHAR(8000) NOT NULL,
    credential_fp            VARCHAR(64)  NOT NULL,
    prev_credential_cipher   VARCHAR(8000),
    prev_credential_fp       VARCHAR(64),
    prev_credential_expires_at TIMESTAMP,
    credential_rotated_at    TIMESTAMP,
    network_profile          VARCHAR(16)  NOT NULL,
    rate_limit_json          VARCHAR(2000),
    timezone                 VARCHAR(64)  NOT NULL,
    tags_json                VARCHAR(1000),
    status                   VARCHAR(16)  NOT NULL,
    health_status            VARCHAR(16)  NOT NULL,
    health_message           VARCHAR(500),
    last_check_at            TIMESTAMP,
    created_by               VARCHAR(64),
    created_at               TIMESTAMP    NOT NULL,
    updated_at               TIMESTAMP    NOT NULL,
    UNIQUE (tenant_id, name)
);
CREATE INDEX idx_ci_tenant ON connector_instance (tenant_id, status);
CREATE INDEX idx_ci_connector ON connector_instance (connector_code);

CREATE TABLE connector_mapping (
    mapping_id     VARCHAR(40)     PRIMARY KEY,
    tenant_id      VARCHAR(32)     NOT NULL,
    instance_id    VARCHAR(40)     NOT NULL,
    object_code    VARCHAR(64)     NOT NULL,
    direction      VARCHAR(16)     NOT NULL,
    version        INT             NOT NULL,
    status         VARCHAR(16)     NOT NULL,
    mapping_json   VARCHAR(200000) NOT NULL,
    checksum       VARCHAR(64)     NOT NULL,
    created_by     VARCHAR(64),
    created_at     TIMESTAMP       NOT NULL,
    activated_at   TIMESTAMP,
    UNIQUE (instance_id, object_code, direction, version)
);
CREATE INDEX idx_cm_active ON connector_mapping (tenant_id, instance_id, object_code, status);

CREATE TABLE sync_job (
    job_id             VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    instance_id        VARCHAR(40)  NOT NULL,
    object_code        VARCHAR(64)  NOT NULL,
    direction          VARCHAR(16)  NOT NULL,
    schedule_json      VARCHAR(2000) NOT NULL,
    conflict_policy    VARCHAR(16)  NOT NULL,
    delete_policy      VARCHAR(16)  NOT NULL,
    loop_prevention_json VARCHAR(1000),
    mapping_version    INT          NOT NULL,
    lookback_minutes   INT          NOT NULL,
    page_size          INT          NOT NULL,
    status             VARCHAR(16)  NOT NULL,
    last_run_at        TIMESTAMP,
    last_success_at    TIMESTAMP,
    created_at         TIMESTAMP    NOT NULL,
    updated_at         TIMESTAMP    NOT NULL,
    UNIQUE (instance_id, object_code, direction)
);
CREATE INDEX idx_sj_due ON sync_job (status, last_run_at);

CREATE TABLE sync_cursor (
    job_id           VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    watermark        VARCHAR(64),
    last_external_id VARCHAR(200),
    updated_at       TIMESTAMP    NOT NULL
);

CREATE TABLE sync_run (
    run_id        VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    job_id        VARCHAR(40)  NOT NULL,
    instance_id   VARCHAR(40)  NOT NULL,
    object_code   VARCHAR(64)  NOT NULL,
    mode          VARCHAR(16)  NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    counters_json VARCHAR(2000) NOT NULL,
    started_at    TIMESTAMP    NOT NULL,
    finished_at   TIMESTAMP,
    error_code    VARCHAR(16),
    error_message VARCHAR(1000)
);
CREATE INDEX idx_sr_job_time ON sync_run (job_id, started_at);
CREATE INDEX idx_sr_running ON sync_run (tenant_id, job_id, status);

CREATE TABLE sync_conflict (
    conflict_id  VARCHAR(40)   PRIMARY KEY,
    tenant_id    VARCHAR(32)   NOT NULL,
    job_id       VARCHAR(40)   NOT NULL,
    object_code  VARCHAR(64)   NOT NULL,
    external_id  VARCHAR(200)  NOT NULL,
    field_code   VARCHAR(64)   NOT NULL,
    local_value  VARCHAR(1000),
    remote_value VARCHAR(1000),
    status       VARCHAR(16)   NOT NULL,
    resolution   VARCHAR(16),
    resolved_by  VARCHAR(64),
    resolved_at  TIMESTAMP,
    created_at   TIMESTAMP     NOT NULL,
    UNIQUE (job_id, external_id, field_code)
);
CREATE INDEX idx_sc_open ON sync_conflict (tenant_id, status, created_at);

CREATE TABLE webhook_subscription (
    subscription_id      VARCHAR(40)   PRIMARY KEY,
    tenant_id            VARCHAR(32)   NOT NULL,
    instance_id          VARCHAR(40)   NOT NULL,
    object_code          VARCHAR(64)   NOT NULL,
    events               VARCHAR(200)  NOT NULL,
    url                  VARCHAR(500)  NOT NULL,
    secret_cipher        VARCHAR(2000) NOT NULL,
    secret_last4         VARCHAR(8)    NOT NULL,
    headers_json         VARCHAR(2000),
    ordering_mode        VARCHAR(16)   NOT NULL,
    max_attempts         INT           NOT NULL,
    timeout_ms           INT           NOT NULL,
    status               VARCHAR(16)   NOT NULL,
    consecutive_failures INT           NOT NULL,
    paused_until         TIMESTAMP,
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NOT NULL
);
CREATE INDEX idx_ws_instance ON webhook_subscription (tenant_id, instance_id, status);

CREATE TABLE webhook_delivery (
    delivery_id     VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    subscription_id VARCHAR(40)   NOT NULL,
    instance_id     VARCHAR(40)   NOT NULL,
    object_code     VARCHAR(64)   NOT NULL,
    event_id        VARCHAR(40)   NOT NULL,
    event_type      VARCHAR(32)   NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    attempts        INT           NOT NULL,
    next_attempt_at TIMESTAMP,
    last_http_status INT,
    last_error      VARCHAR(1000),
    payload_cipher  VARCHAR(200000),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL,
    UNIQUE (subscription_id, event_id)
);
CREATE INDEX idx_wd_retry ON webhook_delivery (status, next_attempt_at);
CREATE INDEX idx_wd_subscription ON webhook_delivery (tenant_id, subscription_id, created_at);

CREATE TABLE dead_letter (
    dead_letter_id  VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    instance_id     VARCHAR(40),
    source          VARCHAR(16)   NOT NULL,
    ref_id          VARCHAR(40)   NOT NULL,
    error_code      VARCHAR(16)   NOT NULL,
    error_message   VARCHAR(1000),
    payload_json    VARCHAR(200000),
    payload_hash    VARCHAR(64)   NOT NULL,
    attempts        INT           NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    expire_at       TIMESTAMP     NOT NULL,
    created_at      TIMESTAMP     NOT NULL,
    replayed_at     TIMESTAMP
);
CREATE INDEX idx_dl_open ON dead_letter (tenant_id, status, created_at);
CREATE INDEX idx_dl_hash ON dead_letter (tenant_id, payload_hash, status);

-- 本地投影：同步写入的目标记录（用于幂等、冲突比较与全量对账）。
CREATE TABLE sync_record (
    tenant_id        VARCHAR(32)   NOT NULL,
    instance_id      VARCHAR(40)   NOT NULL,
    object_code      VARCHAR(64)   NOT NULL,
    external_id      VARCHAR(200)  NOT NULL,
    version          INT           NOT NULL,
    content_hash     VARCHAR(64)   NOT NULL,
    payload_json     VARCHAR(200000) NOT NULL,
    deleted          BOOLEAN       NOT NULL,
    source_system    VARCHAR(32),
    remote_updated_at TIMESTAMP,
    last_run_id      VARCHAR(40),
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, instance_id, object_code, external_id)
);
CREATE INDEX idx_srec_object ON sync_record (tenant_id, instance_id, object_code, updated_at);

-- 出站待发送记录：业务域通过内部接口投递，同步任务负责写对端。
CREATE TABLE sync_outbound_record (
    outbound_id    VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    instance_id    VARCHAR(40)  NOT NULL,
    object_code    VARCHAR(64)  NOT NULL,
    external_id    VARCHAR(200) NOT NULL,
    version        INT          NOT NULL,
    payload_json   VARCHAR(200000) NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    last_error     VARCHAR(1000),
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);
CREATE INDEX idx_sor_pending ON sync_outbound_record (tenant_id, instance_id, object_code, status);

-- 环回抑制窗口：平台回写对端后登记 (external_id, content_hash) 与 source_event_id。
CREATE TABLE loop_suppression (
    suppression_id  VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    instance_id     VARCHAR(40)  NOT NULL,
    object_code     VARCHAR(64)  NOT NULL,
    external_id     VARCHAR(200) NOT NULL,
    content_hash    VARCHAR(64)  NOT NULL,
    source_event_id VARCHAR(64),
    created_at      TIMESTAMP    NOT NULL,
    expires_at      TIMESTAMP    NOT NULL
);
CREATE INDEX idx_loop_lookup ON loop_suppression (tenant_id, instance_id, object_code,
    external_id, expires_at);

-- 入站 nonce 去重（防重放攻击）。
CREATE TABLE ingest_nonce (
    instance_id VARCHAR(40) NOT NULL,
    nonce       VARCHAR(80) NOT NULL,
    created_at  TIMESTAMP   NOT NULL,
    expires_at  TIMESTAMP   NOT NULL,
    PRIMARY KEY (instance_id, nonce)
);
CREATE INDEX idx_nonce_expire ON ingest_nonce (expires_at);

-- 管理端写操作幂等键。
CREATE TABLE idempotency_record (
    tenant_id       VARCHAR(32)  NOT NULL,
    scope           VARCHAR(160) NOT NULL,
    idempotency_key VARCHAR(80)  NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    resource_id     VARCHAR(64),
    status          VARCHAR(16)  NOT NULL,
    created_at      TIMESTAMP    NOT NULL,
    expires_at      TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, scope, idempotency_key)
);
CREATE INDEX idx_idem_expires ON idempotency_record (expires_at);

-- 主数据查表数据集（lookup 映射函数，租户内隔离，应用层缓存 5 分钟）。
CREATE TABLE connector_lookup_dataset (
    tenant_id    VARCHAR(32)  NOT NULL,
    dataset_code VARCHAR(64)  NOT NULL,
    key_value    VARCHAR(200) NOT NULL,
    value_json   VARCHAR(4000) NOT NULL,
    updated_at   TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, dataset_code, key_value)
);
