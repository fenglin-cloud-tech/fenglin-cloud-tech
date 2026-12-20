-- fl-mid-search 统一搜索库：对象注册表、索引文档、同步游标、索引任务、查询统计、死信与幂等。
-- H2 / PostgreSQL 共用结构；PostgreSQL 专属全文检索索引见 db/postgresql/V101__index_task_index.sql。
-- 回滚说明：本脚本可逆（DROP TABLE 反向执行），生产仅允许前滚。

CREATE TABLE search_index_def (
    object_type         VARCHAR(64)   PRIMARY KEY,
    index_family        VARCHAR(32)   NOT NULL,
    app_id              VARCHAR(32),
    unit_code           VARCHAR(32),
    field_template_json VARCHAR(4000) NOT NULL,
    filterable_fields   VARCHAR(1000) NOT NULL,
    card_template_json  VARCHAR(4000),
    default_sort        VARCHAR(16)   NOT NULL,
    status              VARCHAR(16)   NOT NULL,
    updated_at          TIMESTAMP     NOT NULL
);

-- 索引文档：三索引族共用的物理投影，正确性以业务库为准，可随时重建。
CREATE TABLE search_document (
    tenant_id        VARCHAR(32)    NOT NULL,
    doc_id           VARCHAR(128)   NOT NULL,
    doc_type         VARCHAR(64)    NOT NULL,
    index_family     VARCHAR(32)    NOT NULL,
    app_id           VARCHAR(32),
    app_name         VARCHAR(128),
    unit_code        VARCHAR(32),
    permission_code  VARCHAR(64),
    owner_id         VARCHAR(40),
    org_id           VARCHAR(40),
    org_path         VARCHAR(500),
    status           VARCHAR(32),
    tags             VARCHAR(500),
    title            VARCHAR(500)   NOT NULL,
    title_tokens     VARCHAR(4000),
    title_pinyin     VARCHAR(500),
    summary          VARCHAR(2000),
    body_text        VARCHAR(20000),
    keywords         VARCHAR(1000),
    url              VARCHAR(500),
    amount           DECIMAL(20, 4),
    currency         VARCHAR(8),
    version          BIGINT         NOT NULL,
    doc_updated_at   TIMESTAMP      NOT NULL,
    doc_created_at   TIMESTAMP,
    deleted          BOOLEAN        NOT NULL,
    truncated        BOOLEAN        NOT NULL,
    extra_json       VARCHAR(4000),
    indexed_at       TIMESTAMP      NOT NULL,
    PRIMARY KEY (tenant_id, doc_id)
);

CREATE INDEX idx_search_doc_type ON search_document (tenant_id, doc_type);
CREATE INDEX idx_search_doc_unit ON search_document (tenant_id, unit_code);
CREATE INDEX idx_search_doc_owner ON search_document (tenant_id, owner_id);
CREATE INDEX idx_search_doc_org ON search_document (tenant_id, org_path);
CREATE INDEX idx_search_doc_updated ON search_document (tenant_id, doc_updated_at);
CREATE INDEX idx_search_doc_ver ON search_document (tenant_id, doc_id, version);

CREATE TABLE search_sync_cursor (
    consumer     VARCHAR(64) NOT NULL,
    partition_no INT         NOT NULL,
    offset_value BIGINT      NOT NULL,
    updated_at   TIMESTAMP   NOT NULL,
    PRIMARY KEY (consumer, partition_no)
);

CREATE TABLE search_index_task (
    task_id       VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32),
    mode          VARCHAR(16)   NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    types         VARCHAR(500),
    target_alias  VARCHAR(64)   NOT NULL,
    progress_json VARCHAR(2000),
    started_at    TIMESTAMP,
    finished_at   TIMESTAMP,
    error_message VARCHAR(1000),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP     NOT NULL
);

CREATE INDEX idx_search_task_tenant ON search_index_task (tenant_id, status, created_at);
CREATE INDEX idx_search_task_status ON search_index_task (status, created_at);

CREATE TABLE search_query_stat (
    tenant_id   VARCHAR(32) NOT NULL,
    hour_bucket TIMESTAMP   NOT NULL,
    query_count BIGINT      NOT NULL,
    p95_ms      INT,
    zero_result BIGINT,
    PRIMARY KEY (tenant_id, hour_bucket)
);

-- 联想热词：只按租户聚合词频，不记录用户身份。
CREATE TABLE search_suggest_term (
    tenant_id   VARCHAR(32) NOT NULL,
    term        VARCHAR(128) NOT NULL,
    hit_count   BIGINT      NOT NULL,
    updated_at  TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, term)
);

-- 索引别名：全量重建时写新版本物理索引再原子切换别名。
CREATE TABLE search_index_alias (
    alias_name     VARCHAR(64) PRIMARY KEY,
    physical_index VARCHAR(96) NOT NULL,
    version_no     INT         NOT NULL,
    updated_at     TIMESTAMP   NOT NULL
);

CREATE INDEX idx_search_alias_physical ON search_index_alias (physical_index);

-- 内部写入幂等：同一租户同一 Idempotency-Key 重放返回首次结果。
CREATE TABLE search_idempotency (
    tenant_id   VARCHAR(32)   NOT NULL,
    idem_key    VARCHAR(80)   NOT NULL,
    scope       VARCHAR(64)   NOT NULL,
    response    VARCHAR(4000) NOT NULL,
    created_at  TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, idem_key)
);

-- 索引死信：消费失败重试 3 次后落库，保留 7 天可批量重放。
CREATE TABLE search_dlq_event (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32),
    topic        VARCHAR(128) NOT NULL,
    event_type   VARCHAR(64),
    payload      VARCHAR(8000) NOT NULL,
    error_message VARCHAR(1000),
    attempts     INT          NOT NULL,
    created_at   TIMESTAMP    NOT NULL
);

CREATE INDEX idx_search_dlq_tenant ON search_dlq_event (tenant_id, created_at);
