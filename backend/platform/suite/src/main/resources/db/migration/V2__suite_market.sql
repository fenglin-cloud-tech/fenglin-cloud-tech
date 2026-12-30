-- 套件市场与三阶段评审（设计 01 §6）。
-- 市场条目与 suite_code + version 一对一；价格只存引用，不在套件包内写价格。

CREATE TABLE suite_market_entry (
    entry_id        VARCHAR(40)  PRIMARY KEY,
    suite_code      VARCHAR(32)  NOT NULL,
    version         VARCHAR(32)  NOT NULL,
    title           VARCHAR(128) NOT NULL,
    industry_code   VARCHAR(64),
    pricing         VARCHAR(16)  NOT NULL,
    price_book_code VARCHAR(64),
    certified       BOOLEAN      NOT NULL,
    visibility      VARCHAR(16)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    install_count   INT          NOT NULL DEFAULT 0,
    rating          DECIMAL(3,2),
    listed_at       TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL,
    CONSTRAINT uk_sme_suite_version UNIQUE (suite_code, version)
);
CREATE INDEX idx_sme_industry ON suite_market_entry (industry_code, pricing);

CREATE TABLE suite_review (
    review_id      VARCHAR(40)  PRIMARY KEY,
    entry_id       VARCHAR(40)  NOT NULL,
    suite_code     VARCHAR(32)  NOT NULL,
    version        VARCHAR(32)  NOT NULL,
    stage          VARCHAR(24)  NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    reviewer_id    VARCHAR(64),
    reviewer_name  VARCHAR(128),
    checklist_json VARCHAR(40000),
    comment        VARCHAR(2000),
    created_at     TIMESTAMP    NOT NULL,
    decided_at     TIMESTAMP
);
CREATE INDEX idx_review_entry ON suite_review (entry_id, stage, created_at);

-- 导出任务：产物落存储，下载 URL 24 小时有效；下载行为写审计。
CREATE TABLE suite_export_task (
    export_id         VARCHAR(40)  PRIMARY KEY,
    suite_code        VARCHAR(32)  NOT NULL,
    version           VARCHAR(32)  NOT NULL,
    tenant_id         VARCHAR(32),
    mode              VARCHAR(16)  NOT NULL,
    include_master_data BOOLEAN    NOT NULL,
    include_samples   BOOLEAN      NOT NULL,
    sign              BOOLEAN      NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    artifact_path     VARCHAR(500),
    sha256            VARCHAR(64),
    expires_at        TIMESTAMP,
    created_by        VARCHAR(64),
    created_at        TIMESTAMP    NOT NULL,
    finished_at       TIMESTAMP,
    error             VARCHAR(1000)
);
