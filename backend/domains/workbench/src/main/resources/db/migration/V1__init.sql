-- 统一工作台 P1：统一待办投影、消息中心、应用注册表、订阅开通记录与跨应用动态。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V100__rls.sql 启用行级安全。

CREATE TABLE wb_todo (
    id                   VARCHAR(64)    PRIMARY KEY,
    tenant_id            VARCHAR(32)    NOT NULL,
    type                 VARCHAR(32)    NOT NULL,
    title                VARCHAR(200)   NOT NULL,
    status               VARCHAR(16)    NOT NULL,
    priority             VARCHAR(16)    NOT NULL,
    unread               BOOLEAN        NOT NULL,
    source_app_id        VARCHAR(32)    NOT NULL,
    source_app_name      VARCHAR(128)   NOT NULL,
    applicant            VARCHAR(64)    NOT NULL,
    amount               DECIMAL(20, 4),
    currency             VARCHAR(8),
    business_id          VARCHAR(64),
    business_no          VARCHAR(64),
    category             VARCHAR(32),
    submitted_at         TIMESTAMP      NOT NULL,
    due_at               TIMESTAMP,
    summary              VARCHAR(500),
    resolved_at          TIMESTAMP,
    resolution_action    VARCHAR(16),
    resolution_operator  VARCHAR(64),
    resolution_comment   VARCHAR(500),
    created_at           TIMESTAMP      NOT NULL,
    updated_at           TIMESTAMP      NOT NULL
);

CREATE INDEX idx_wb_todo_tenant_time ON wb_todo (tenant_id, submitted_at);
CREATE UNIQUE INDEX uk_wb_todo_business ON wb_todo (tenant_id, business_id);

CREATE TABLE wb_message (
    id          VARCHAR(64)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    category    VARCHAR(16)    NOT NULL,
    title       VARCHAR(200)   NOT NULL,
    body        VARCHAR(2000)  NOT NULL,
    level       VARCHAR(16)    NOT NULL,
    is_read     BOOLEAN        NOT NULL,
    link        VARCHAR(200),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE INDEX idx_wb_message_tenant_time ON wb_message (tenant_id, created_at);

CREATE TABLE wb_app (
    tenant_id     VARCHAR(32)   NOT NULL,
    app_id        VARCHAR(32)   NOT NULL,
    name          VARCHAR(128)  NOT NULL,
    brand         VARCHAR(64)   NOT NULL,
    domain        VARCHAR(16)   NOT NULL,
    description   VARCHAR(255)  NOT NULL,
    availability  VARCHAR(16)   NOT NULL,
    entry_path    VARCHAR(128),
    sort_order    INT           NOT NULL,
    created_at    TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, app_id)
);

CREATE TABLE wb_app_subscription (
    tenant_id      VARCHAR(32)  NOT NULL,
    app_id         VARCHAR(32)  NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    mock_flag      BOOLEAN      NOT NULL,
    subscribed_at  TIMESTAMP    NOT NULL,
    last_used_at   TIMESTAMP,
    PRIMARY KEY (tenant_id, app_id)
);

CREATE TABLE wb_activity (
    id           VARCHAR(64)   PRIMARY KEY,
    tenant_id    VARCHAR(32)   NOT NULL,
    app_id       VARCHAR(32)   NOT NULL,
    app_name     VARCHAR(128)  NOT NULL,
    actor        VARCHAR(64)   NOT NULL,
    action       VARCHAR(255)  NOT NULL,
    object_id    VARCHAR(64),
    occurred_at  TIMESTAMP     NOT NULL
);

CREATE INDEX idx_wb_activity_tenant_time ON wb_activity (tenant_id, occurred_at);
