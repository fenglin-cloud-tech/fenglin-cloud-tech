-- 协同办公（FL-OAC-01）P1 收尾单元「档案与知识」：
-- 档案管理（分类、案卷/文件元数据、保管期限、版本、借阅审批、访问日志）
-- 与知识库（空间、分类、文章与版本、评论、审核发布、可见性）。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V101__oac_archive_knowledge_rls.sql 启用行级安全。

CREATE TABLE oac_archive_category (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    code            VARCHAR(32)  NOT NULL,
    name            VARCHAR(64)  NOT NULL,
    retention_years INT          NOT NULL,
    sort_order      INT          NOT NULL,
    created_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_archive_category_code
    ON oac_archive_category (tenant_id, code);

CREATE TABLE oac_archive_record (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    category_id      VARCHAR(40)   NOT NULL,
    parent_id        VARCHAR(40),
    archive_no       VARCHAR(64)   NOT NULL,
    title            VARCHAR(200)  NOT NULL,
    description      VARCHAR(4000),
    archive_level    VARCHAR(16)   NOT NULL,
    security_level   VARCHAR(16)   NOT NULL,
    department_id    VARCHAR(32),
    custodian_id     VARCHAR(32)   NOT NULL,
    custodian_name   VARCHAR(64),
    storage_location VARCHAR(200),
    retention_years  INT           NOT NULL,
    retention_until  DATE,
    status           VARCHAR(16)   NOT NULL,
    current_version  INT           NOT NULL,
    archived_at      TIMESTAMP,
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_archive_record_no
    ON oac_archive_record (tenant_id, archive_no);
CREATE INDEX idx_oac_archive_record_category
    ON oac_archive_record (tenant_id, category_id, status);
CREATE INDEX idx_oac_archive_record_retention
    ON oac_archive_record (tenant_id, status, retention_until);
CREATE INDEX idx_oac_archive_record_parent
    ON oac_archive_record (tenant_id, parent_id);

CREATE TABLE oac_archive_version (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    record_id       VARCHAR(40)   NOT NULL,
    version_no      INT           NOT NULL,
    title           VARCHAR(200)  NOT NULL,
    description     VARCHAR(4000),
    change_note     VARCHAR(500),
    created_by      VARCHAR(32),
    created_by_name VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_archive_version
    ON oac_archive_version (tenant_id, record_id, version_no);

CREATE TABLE oac_archive_borrow (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    record_id     VARCHAR(40)  NOT NULL,
    borrower_id   VARCHAR(32)  NOT NULL,
    borrower_name VARCHAR(64),
    department_id VARCHAR(32),
    reason        VARCHAR(500) NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    requested_at  TIMESTAMP    NOT NULL,
    approver_id   VARCHAR(32),
    approver_name VARCHAR(64),
    approved_at   TIMESTAMP,
    due_date      DATE,
    returned_at   TIMESTAMP,
    reject_reason VARCHAR(500)
);

CREATE INDEX idx_oac_archive_borrow_record
    ON oac_archive_borrow (tenant_id, record_id, status);
CREATE INDEX idx_oac_archive_borrow_borrower
    ON oac_archive_borrow (tenant_id, borrower_id, status);

CREATE TABLE oac_archive_access_log (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    record_id   VARCHAR(40)  NOT NULL,
    user_id     VARCHAR(32)  NOT NULL,
    user_name   VARCHAR(64),
    action      VARCHAR(24)  NOT NULL,
    detail      VARCHAR(500),
    occurred_at TIMESTAMP    NOT NULL
);

CREATE INDEX idx_oac_archive_access_record
    ON oac_archive_access_log (tenant_id, record_id, occurred_at);

CREATE TABLE oac_knowledge_space (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    code          VARCHAR(32)  NOT NULL,
    name          VARCHAR(128) NOT NULL,
    description   VARCHAR(500),
    visibility    VARCHAR(16)  NOT NULL,
    department_id VARCHAR(32),
    owner_id      VARCHAR(32)  NOT NULL,
    owner_name    VARCHAR(64),
    status        VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_knowledge_space_code
    ON oac_knowledge_space (tenant_id, code);

CREATE TABLE oac_knowledge_category (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    space_id   VARCHAR(40)  NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    sort_order INT          NOT NULL,
    created_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_knowledge_category_name
    ON oac_knowledge_category (tenant_id, space_id, name);

CREATE TABLE oac_knowledge_article (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    space_id        VARCHAR(40)   NOT NULL,
    category_id     VARCHAR(40),
    title           VARCHAR(200)  NOT NULL,
    summary         VARCHAR(500),
    content         VARCHAR(8000) NOT NULL,
    keywords        VARCHAR(200),
    visibility      VARCHAR(16)   NOT NULL,
    department_id   VARCHAR(32),
    author_id       VARCHAR(32)   NOT NULL,
    author_name     VARCHAR(64),
    current_version INT           NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    published_at    TIMESTAMP,
    reviewer_id     VARCHAR(32),
    reviewer_name   VARCHAR(64),
    reviewed_at     TIMESTAMP,
    reject_reason   VARCHAR(500),
    view_count      INT           NOT NULL,
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE INDEX idx_oac_knowledge_article_space
    ON oac_knowledge_article (tenant_id, space_id, status);
CREATE INDEX idx_oac_knowledge_article_visibility
    ON oac_knowledge_article (tenant_id, visibility, author_id);
CREATE INDEX idx_oac_knowledge_article_category
    ON oac_knowledge_article (tenant_id, category_id);

CREATE TABLE oac_knowledge_article_version (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    article_id      VARCHAR(40)   NOT NULL,
    version_no      INT           NOT NULL,
    title           VARCHAR(200)  NOT NULL,
    content         VARCHAR(8000) NOT NULL,
    change_note     VARCHAR(500),
    created_by      VARCHAR(32),
    created_by_name VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_knowledge_article_version
    ON oac_knowledge_article_version (tenant_id, article_id, version_no);

CREATE TABLE oac_knowledge_comment (
    id          VARCHAR(40)   PRIMARY KEY,
    tenant_id   VARCHAR(32)   NOT NULL,
    article_id  VARCHAR(40)   NOT NULL,
    author_id   VARCHAR(32)   NOT NULL,
    author_name VARCHAR(64),
    content     VARCHAR(1000) NOT NULL,
    created_at  TIMESTAMP     NOT NULL
);

CREATE INDEX idx_oac_knowledge_comment_article
    ON oac_knowledge_comment (tenant_id, article_id, created_at);
