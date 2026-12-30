-- 行业套件工厂制品库（平台级，无 tenant_id）。
-- 设计来源：docs/design-any/01-行业套件工厂.md §3、§4、§8。
-- 制品在 PUBLISHED 后只读：manifest_json / checksum / signature 不允许更新，修正必须发新版本。

CREATE TABLE suite_bundle (
    suite_code     VARCHAR(32)   PRIMARY KEY,
    suite_name     VARCHAR(128)  NOT NULL,
    industry_code  VARCHAR(64)   NOT NULL,
    publisher_id   VARCHAR(40)   NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    latest_version VARCHAR(32)   NOT NULL,
    visibility     VARCHAR(16)   NOT NULL,
    description    VARCHAR(1000),
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE TABLE suite_bundle_version (
    suite_code          VARCHAR(32)    NOT NULL,
    version             VARCHAR(32)    NOT NULL,
    channel             VARCHAR(16)    NOT NULL,
    status              VARCHAR(16)    NOT NULL,
    manifest_json       VARCHAR(2000000) NOT NULL,
    config_schema_json  VARCHAR(2000000),
    checksum            VARCHAR(64)    NOT NULL,
    artifact_sha256     VARCHAR(64)    NOT NULL,
    signature_key_id    VARCHAR(64),
    signature_algorithm VARCHAR(16),
    signature_value     VARCHAR(2000),
    artifact_path       VARCHAR(500)   NOT NULL,
    artifact_size       BIGINT         NOT NULL,
    min_platform_version VARCHAR(32),
    max_platform_version VARCHAR(32),
    unit_count          INT            NOT NULL,
    menu_count          INT            NOT NULL,
    import_id           VARCHAR(40),
    published_at        TIMESTAMP,
    published_by        VARCHAR(64),
    recalled_at         TIMESTAMP,
    created_at          TIMESTAMP      NOT NULL,
    PRIMARY KEY (suite_code, version)
);
CREATE INDEX idx_sbv_status ON suite_bundle_version (status, channel);

-- 套件内容对象（菜单/角色/KPI/主数据/样例/开关/配置），按对象键去重，便于冲突检测。
CREATE TABLE suite_bundle_object (
    suite_code   VARCHAR(32)    NOT NULL,
    version      VARCHAR(32)    NOT NULL,
    object_type  VARCHAR(16)    NOT NULL,
    object_key   VARCHAR(128)   NOT NULL,
    payload_json VARCHAR(200000) NOT NULL,
    checksum     VARCHAR(64)    NOT NULL,
    PRIMARY KEY (suite_code, version, object_type, object_key)
);

-- 上传登记：本地/对象存储适配器共用的元数据，导入前复核 size 与 sha256。
CREATE TABLE suite_upload (
    upload_id  VARCHAR(40)  PRIMARY KEY,
    file_name  VARCHAR(128) NOT NULL,
    size_bytes BIGINT       NOT NULL,
    sha256     VARCHAR(64)  NOT NULL,
    stored_path VARCHAR(500),
    status     VARCHAR(16)  NOT NULL,
    created_by VARCHAR(64),
    created_at TIMESTAMP    NOT NULL,
    expires_at TIMESTAMP    NOT NULL
);

-- 导入任务：六步（FORMAT/SIGNATURE/SCHEMA/DEPENDENCY/CONFLICT/SANDBOX）逐段落 stages_json。
CREATE TABLE suite_import_task (
    import_id         VARCHAR(40)  PRIMARY KEY,
    upload_id         VARCHAR(40),
    suite_code        VARCHAR(32),
    version           VARCHAR(32),
    channel           VARCHAR(16)  NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    dry_run_tenant_id VARCHAR(32),
    submit_for_review BOOLEAN      NOT NULL,
    stages_json       VARCHAR(40000) NOT NULL,
    report_json       VARCHAR(200000),
    error_json        VARCHAR(4000),
    created_by        VARCHAR(64),
    started_at        TIMESTAMP    NOT NULL,
    finished_at       TIMESTAMP
);

-- 沙箱试装结果（不产生 tenant_suite_install 正式安装记录）。
CREATE TABLE suite_dry_run (
    dry_run_id        VARCHAR(40)  PRIMARY KEY,
    suite_code        VARCHAR(32)  NOT NULL,
    version           VARCHAR(32)  NOT NULL,
    tenant_id         VARCHAR(32)  NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    steps_json        VARCHAR(20000),
    menu_preview_json VARCHAR(200000),
    created_at        TIMESTAMP    NOT NULL,
    finished_at       TIMESTAMP
);

-- 平台信任密钥（公钥入表，私钥仍在 KMS/HSM，导出不可）。
CREATE TABLE suite_trusted_key (
    key_id       VARCHAR(64)  PRIMARY KEY,
    algorithm    VARCHAR(16)  NOT NULL,
    public_key   VARCHAR(4000) NOT NULL,
    publisher_id VARCHAR(40),
    status       VARCHAR(16)  NOT NULL,
    created_at   TIMESTAMP    NOT NULL,
    revoked_at   TIMESTAMP
);

-- 管理端写接口幂等键（契约 §2.2：同 tenant + scope + key 幂等）。
CREATE TABLE suite_idempotency_record (
    tenant_id      VARCHAR(32) NOT NULL,
    scope          VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(80) NOT NULL,
    request_hash   VARCHAR(64) NOT NULL,
    resource_id    VARCHAR(40),
    status         VARCHAR(16) NOT NULL,
    created_at     TIMESTAMP   NOT NULL,
    expires_at     TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, scope, idempotency_key)
);
