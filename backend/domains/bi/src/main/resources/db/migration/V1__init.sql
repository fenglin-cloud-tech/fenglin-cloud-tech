-- 丰麟云数据（FL-BI-01）P1：经营分析驾驶舱、自助分析与报表、指标与数据资产。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V100__bi_rls.sql 启用并强制行级安全。
-- 分析数据（bi_dataset_row）为跨域只读快照，仅由 ETL/同步任务写入，BI 服务不向来源域回写。
-- 金额 DECIMAL(20,2)，数量/比率保留分析精度；时间统一 TIMESTAMP。

-- ---------------------------------------------------------------- 数据集与语义层

CREATE TABLE bi_dataset (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    code            VARCHAR(40)   NOT NULL,
    name            VARCHAR(160)  NOT NULL,
    source_domain   VARCHAR(32)   NOT NULL,
    description     VARCHAR(500),
    sync_mode       VARCHAR(16)   NOT NULL,
    sync_owner      VARCHAR(64),
    last_synced_at  TIMESTAMP,
    row_count       INT           NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    owner_id        VARCHAR(64),
    owner_name      VARCHAR(64),
    created_by      VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_dataset_code ON bi_dataset (tenant_id, code);
CREATE INDEX idx_bi_dataset_domain ON bi_dataset (tenant_id, source_domain);

CREATE TABLE bi_dataset_field (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    dataset_id     VARCHAR(40)   NOT NULL,
    field_code     VARCHAR(64)   NOT NULL,
    name           VARCHAR(120)  NOT NULL,
    role           VARCHAR(16)   NOT NULL,
    data_type      VARCHAR(16)   NOT NULL,
    semantic_type  VARCHAR(32),
    unit           VARCHAR(16),
    sort_order     INT           NOT NULL,
    description    VARCHAR(500),
    created_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_dataset_field ON bi_dataset_field (tenant_id, dataset_id, field_code);
CREATE INDEX idx_bi_dataset_field_role ON bi_dataset_field (tenant_id, dataset_id, role);

CREATE TABLE bi_dataset_row (
    id          VARCHAR(40)   PRIMARY KEY,
    tenant_id   VARCHAR(32)   NOT NULL,
    dataset_id  VARCHAR(40)   NOT NULL,
    row_no      INT           NOT NULL,
    row_json    VARCHAR(4000) NOT NULL,
    sync_batch  VARCHAR(40),
    synced_at   TIMESTAMP,
    created_at  TIMESTAMP     NOT NULL
);

CREATE INDEX idx_bi_dataset_row ON bi_dataset_row (tenant_id, dataset_id, row_no);

CREATE TABLE bi_semantic_model (
    id                 VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    dataset_id         VARCHAR(40)  NOT NULL,
    name               VARCHAR(160) NOT NULL,
    description        VARCHAR(500),
    status             VARCHAR(16)  NOT NULL,
    dimensions_json    VARCHAR(2000),
    measures_json      VARCHAR(2000),
    relationships_json VARCHAR(2000),
    version            INT          NOT NULL,
    updated_by         VARCHAR(64),
    created_at         TIMESTAMP    NOT NULL,
    updated_at         TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_bi_semantic_dataset ON bi_semantic_model (tenant_id, dataset_id);

-- ---------------------------------------------------------------- 自助分析与报表

CREATE TABLE bi_report (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    code               VARCHAR(40)   NOT NULL,
    name               VARCHAR(160)  NOT NULL,
    dataset_id         VARCHAR(40)   NOT NULL,
    semantic_model_id  VARCHAR(40),
    description        VARCHAR(500),
    definition_json    VARCHAR(4000) NOT NULL,
    status             VARCHAR(16)   NOT NULL,
    tags               VARCHAR(500),
    version            INT           NOT NULL,
    owner_id           VARCHAR(64),
    owner_name         VARCHAR(64),
    created_by         VARCHAR(64),
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_report_code ON bi_report (tenant_id, code);
CREATE INDEX idx_bi_report_dataset ON bi_report (tenant_id, dataset_id);
CREATE INDEX idx_bi_report_status ON bi_report (tenant_id, status);

CREATE TABLE bi_report_schedule (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    report_id       VARCHAR(40)  NOT NULL,
    name            VARCHAR(160) NOT NULL,
    frequency       VARCHAR(16)  NOT NULL,
    cron            VARCHAR(64),
    format          VARCHAR(16)  NOT NULL,
    recipients      VARCHAR(500),
    status          VARCHAR(16)  NOT NULL,
    next_run_at     TIMESTAMP,
    last_run_at     TIMESTAMP,
    last_run_status VARCHAR(16),
    created_by      VARCHAR(64),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_bi_schedule_report ON bi_report_schedule (tenant_id, report_id);
CREATE INDEX idx_bi_schedule_status ON bi_report_schedule (tenant_id, status, next_run_at);

CREATE TABLE bi_report_run (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    report_id     VARCHAR(40)   NOT NULL,
    schedule_id   VARCHAR(40),
    run_no        VARCHAR(40)   NOT NULL,
    trigger_type  VARCHAR(16)   NOT NULL,
    format        VARCHAR(16)   NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    row_count     INT           NOT NULL,
    column_count  INT           NOT NULL,
    generated_by  VARCHAR(64),
    generated_at  TIMESTAMP     NOT NULL,
    created_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_report_run_no ON bi_report_run (tenant_id, run_no);
CREATE INDEX idx_bi_report_run ON bi_report_run (tenant_id, report_id, generated_at);

-- ---------------------------------------------------------------- 经营分析驾驶舱

CREATE TABLE bi_dashboard (
    id                   VARCHAR(40)   PRIMARY KEY,
    tenant_id            VARCHAR(32)   NOT NULL,
    code                 VARCHAR(40)   NOT NULL,
    name                 VARCHAR(160)  NOT NULL,
    description          VARCHAR(500),
    status               VARCHAR(16)   NOT NULL,
    layout_json          VARCHAR(4000),
    filters_json         VARCHAR(2000),
    refresh_interval_sec INT           NOT NULL,
    version              INT           NOT NULL,
    owner_id             VARCHAR(64),
    owner_name           VARCHAR(64),
    last_refreshed_at    TIMESTAMP,
    published_at         TIMESTAMP,
    published_by         VARCHAR(64),
    created_by           VARCHAR(64),
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_dashboard_code ON bi_dashboard (tenant_id, code);
CREATE INDEX idx_bi_dashboard_status ON bi_dashboard (tenant_id, status);

CREATE TABLE bi_dashboard_widget (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    dashboard_id   VARCHAR(40)   NOT NULL,
    widget_code    VARCHAR(40)   NOT NULL,
    title          VARCHAR(160)  NOT NULL,
    widget_type    VARCHAR(16)   NOT NULL,
    dataset_id     VARCHAR(40)   NOT NULL,
    dimension_code VARCHAR(64),
    measure_code   VARCHAR(64)   NOT NULL,
    aggregation    VARCHAR(16)   NOT NULL,
    unit           VARCHAR(16),
    layout_x       INT           NOT NULL,
    layout_y       INT           NOT NULL,
    layout_w       INT           NOT NULL,
    layout_h       INT           NOT NULL,
    config_json    VARCHAR(2000),
    drill_json     VARCHAR(1000),
    sort_order     INT           NOT NULL,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_widget_code ON bi_dashboard_widget (tenant_id, dashboard_id,
    widget_code);
CREATE INDEX idx_bi_widget_dashboard ON bi_dashboard_widget (tenant_id, dashboard_id, sort_order);

CREATE TABLE bi_dashboard_version (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    dashboard_id  VARCHAR(40)   NOT NULL,
    version_no    INT           NOT NULL,
    snapshot_json VARCHAR(8000) NOT NULL,
    change_note   VARCHAR(500),
    published_by  VARCHAR(64),
    published_at  TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_dashboard_version ON bi_dashboard_version (tenant_id, dashboard_id,
    version_no);

-- ---------------------------------------------------------------- 指标与数据资产

CREATE TABLE bi_metric (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    code              VARCHAR(40)    NOT NULL,
    name              VARCHAR(160)   NOT NULL,
    domain            VARCHAR(32)    NOT NULL,
    metric_type       VARCHAR(16)    NOT NULL,
    formula           VARCHAR(1000)  NOT NULL,
    caliber           VARCHAR(1000)  NOT NULL,
    unit              VARCHAR(16),
    source_dataset_id VARCHAR(40),
    dimensions_json   VARCHAR(1000),
    status            VARCHAR(16)    NOT NULL,
    version           INT            NOT NULL,
    owner_id          VARCHAR(64),
    owner_name        VARCHAR(64),
    description       VARCHAR(500),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_bi_metric_code ON bi_metric (tenant_id, code);
CREATE INDEX idx_bi_metric_domain ON bi_metric (tenant_id, domain, status);

CREATE TABLE bi_metric_version (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    metric_id   VARCHAR(40)    NOT NULL,
    version_no  INT            NOT NULL,
    formula     VARCHAR(1000)  NOT NULL,
    caliber     VARCHAR(1000)  NOT NULL,
    change_note VARCHAR(500),
    changed_by  VARCHAR(64),
    changed_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_bi_metric_version ON bi_metric_version (tenant_id, metric_id, version_no);

CREATE TABLE bi_metric_lineage (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    metric_id     VARCHAR(40)   NOT NULL,
    upstream_type VARCHAR(16)   NOT NULL,
    upstream_id   VARCHAR(40)   NOT NULL,
    upstream_name VARCHAR(160)  NOT NULL,
    relation_type VARCHAR(16)   NOT NULL,
    created_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_metric_lineage ON bi_metric_lineage (tenant_id, metric_id,
    upstream_type, upstream_id);
CREATE INDEX idx_bi_lineage_metric ON bi_metric_lineage (tenant_id, metric_id);

CREATE TABLE bi_data_asset (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    code           VARCHAR(40)   NOT NULL,
    name           VARCHAR(160)  NOT NULL,
    asset_type     VARCHAR(16)   NOT NULL,
    domain         VARCHAR(32)   NOT NULL,
    source_system  VARCHAR(32),
    table_name     VARCHAR(120),
    field_name     VARCHAR(64),
    data_type      VARCHAR(16),
    description    VARCHAR(500),
    owner_id       VARCHAR(64),
    owner_name     VARCHAR(64),
    sensitivity    VARCHAR(16)   NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    row_count      BIGINT        NOT NULL,
    last_synced_at TIMESTAMP,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_asset_code ON bi_data_asset (tenant_id, code);
CREATE INDEX idx_bi_asset_domain ON bi_data_asset (tenant_id, domain, asset_type);

CREATE TABLE bi_quality_rule (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    asset_id        VARCHAR(40)    NOT NULL,
    dataset_id      VARCHAR(40),
    code            VARCHAR(40)    NOT NULL,
    name            VARCHAR(160)   NOT NULL,
    rule_type       VARCHAR(24)    NOT NULL,
    field_code      VARCHAR(64),
    expression      VARCHAR(1000),
    threshold       VARCHAR(64),
    severity        VARCHAR(16)    NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    last_result     VARCHAR(16),
    last_checked_at TIMESTAMP,
    fail_count      INT            NOT NULL,
    created_by      VARCHAR(64),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_bi_quality_rule_code ON bi_quality_rule (tenant_id, code);
CREATE INDEX idx_bi_quality_rule_asset ON bi_quality_rule (tenant_id, asset_id);

CREATE TABLE bi_quality_check (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    rule_id     VARCHAR(40)  NOT NULL,
    result      VARCHAR(16)  NOT NULL,
    total_rows  INT          NOT NULL,
    failed_rows INT          NOT NULL,
    message     VARCHAR(500),
    checked_at  TIMESTAMP    NOT NULL,
    created_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_bi_quality_check ON bi_quality_check (tenant_id, rule_id, checked_at);

CREATE TABLE bi_glossary_term (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    code               VARCHAR(40)   NOT NULL,
    term               VARCHAR(160)  NOT NULL,
    definition         VARCHAR(1000) NOT NULL,
    domain             VARCHAR(32),
    synonyms           VARCHAR(500),
    related_metric_code VARCHAR(40),
    owner_name         VARCHAR(64),
    status             VARCHAR(16)   NOT NULL,
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bi_glossary_code ON bi_glossary_term (tenant_id, code);

-- 指标变更事件消费投影：按 event_id 幂等，重复投递不重复写入。
CREATE TABLE bi_metric_projection (
    event_id    VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    metric_id   VARCHAR(40)  NOT NULL,
    metric_code VARCHAR(40)  NOT NULL,
    version     INT          NOT NULL,
    occurred_at TIMESTAMP    NOT NULL,
    created_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_bi_metric_projection ON bi_metric_projection (tenant_id, metric_id);
