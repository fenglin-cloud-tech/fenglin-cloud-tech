-- L1/L2 隔离迁移编排（设计 04 §5.4）与备份登记（设计 04 §6）。
-- 状态机：PENDING → PRECHECK → CLONING → SYNCING → VERIFYING → READY → CUTOVER
--         → OBSERVING → SUCCEEDED / FAILED / ROLLED_BACK。

CREATE TABLE tenant_isolation_migration (
    migration_id      VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    from_level        SMALLINT     NOT NULL,
    target_level      SMALLINT     NOT NULL,
    strategy          VARCHAR(16)  NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    current_step      VARCHAR(64),
    progress_percent  DOUBLE PRECISION NOT NULL,
    progress_json     VARCHAR(4000),
    source_route_id   VARCHAR(40),
    source_cluster_code VARCHAR(32),
    source_database_name VARCHAR(64),
    source_dsn_secret_ref VARCHAR(200),
    source_max_pool_size INT,
    target_route_id   VARCHAR(40),
    source_schema     VARCHAR(64),
    target_schema     VARCHAR(64),
    target_cluster_code VARCHAR(32),
    target_database_name VARCHAR(64),
    target_dsn_secret_ref VARCHAR(200),
    target_max_pool_size INT,
    target_region     VARCHAR(16),
    snapshot_at       TIMESTAMP,
    verify_mode       VARCHAR(20)  NOT NULL,
    verification_json VARCHAR(2000),
    backup_id         VARCHAR(40),
    switch_window_json VARCHAR(1000),
    confirm_token     VARCHAR(64),
    token_expires_at  TIMESTAMP,
    rollback_from     VARCHAR(16),
    rollback_deadline TIMESTAMP,
    last_error        VARCHAR(1000),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP    NOT NULL,
    finished_at       TIMESTAMP
);

CREATE INDEX idx_tim_status ON tenant_isolation_migration (status, created_at);
CREATE INDEX idx_tim_tenant ON tenant_isolation_migration (tenant_id, created_at);

CREATE TABLE tenant_isolation_migration_step (
    migration_id VARCHAR(40) NOT NULL,
    step_code    VARCHAR(64) NOT NULL,
    status       VARCHAR(16) NOT NULL,
    started_at   TIMESTAMP,
    finished_at  TIMESTAMP,
    message      VARCHAR(1000),
    PRIMARY KEY (migration_id, step_code)
);

CREATE TABLE tenant_backup (
    backup_id       VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    level           SMALLINT     NOT NULL,
    kind            VARCHAR(20)  NOT NULL,
    source_schema   VARCHAR(64)  NOT NULL,
    backup_schema   VARCHAR(64)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    manifest_json   VARCHAR(4000),
    table_count     INT          NOT NULL,
    row_count       BIGINT       NOT NULL,
    checksum        VARCHAR(64),
    size_bytes      BIGINT,
    verified_at     TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    finished_at     TIMESTAMP,
    last_error      VARCHAR(1000)
);

CREATE INDEX idx_tenant_backup_tenant ON tenant_backup (tenant_id, created_at);
