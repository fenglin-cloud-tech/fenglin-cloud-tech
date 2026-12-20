-- 行业套件注册表：平台级目录，版本发布后不可变。设计 01 §2.1 / 04 §4.3。
CREATE TABLE suite_package (
    suite_code           VARCHAR(32)  PRIMARY KEY,
    suite_name           VARCHAR(128) NOT NULL,
    industry_code        VARCHAR(64)  NOT NULL,
    vendor               VARCHAR(64),
    status               VARCHAR(16)  NOT NULL,
    latest_version       VARCHAR(16),
    description          VARCHAR(500),
    min_platform_version VARCHAR(16),
    created_by           VARCHAR(64),
    created_at           TIMESTAMP    NOT NULL,
    updated_by           VARCHAR(64),
    updated_at           TIMESTAMP    NOT NULL
);

CREATE TABLE suite_package_version (
    suite_code         VARCHAR(32)  NOT NULL,
    version            VARCHAR(16)  NOT NULL,
    manifest_json      VARCHAR(8000) NOT NULL,
    checksum           VARCHAR(64)  NOT NULL,
    status             VARCHAR(16)  NOT NULL,
    compatibility_json VARCHAR(1000),
    published_at       TIMESTAMP,
    published_by       VARCHAR(64),
    PRIMARY KEY (suite_code, version)
);

CREATE TABLE suite_unit (
    suite_code      VARCHAR(32)   NOT NULL,
    version         VARCHAR(16)   NOT NULL,
    unit_code       VARCHAR(32)   NOT NULL,
    app_ids         VARCHAR(1000),
    required        BOOLEAN       NOT NULL,
    default_enabled BOOLEAN       NOT NULL,
    config_json     VARCHAR(2000),
    sort_order      INT           NOT NULL,
    PRIMARY KEY (suite_code, version, unit_code)
);

CREATE TABLE suite_menu (
    suite_code      VARCHAR(32)  NOT NULL,
    version         VARCHAR(16)  NOT NULL,
    menu_id         VARCHAR(64)  NOT NULL,
    parent_id       VARCHAR(64),
    name            VARCHAR(128) NOT NULL,
    app_id          VARCHAR(32),
    entry_path      VARCHAR(255),
    permission_code VARCHAR(64),
    feature_flag    VARCHAR(64),
    sort_order      INT          NOT NULL,
    PRIMARY KEY (suite_code, version, menu_id)
);

CREATE TABLE suite_role_template (
    suite_code       VARCHAR(32)  NOT NULL,
    version          VARCHAR(16)  NOT NULL,
    role_code        VARCHAR(64)  NOT NULL,
    role_name        VARCHAR(128),
    role_type        VARCHAR(16)  NOT NULL,
    permissions_json VARCHAR(4000),
    data_scope_json  VARCHAR(1000),
    description      VARCHAR(500),
    PRIMARY KEY (suite_code, version, role_code)
);

CREATE TABLE suite_kpi_template (
    suite_code      VARCHAR(32)   NOT NULL,
    version         VARCHAR(16)   NOT NULL,
    kpi_code        VARCHAR(64)   NOT NULL,
    name            VARCHAR(128)  NOT NULL,
    formula         VARCHAR(500),
    dataset_code    VARCHAR(64),
    dimensions_json VARCHAR(1000),
    target_json     VARCHAR(1000),
    permission_code VARCHAR(64),
    PRIMARY KEY (suite_code, version, kpi_code)
);

CREATE TABLE suite_master_data (
    suite_code  VARCHAR(32)   NOT NULL,
    version     VARCHAR(16)   NOT NULL,
    data_set    VARCHAR(64)   NOT NULL,
    natural_key VARCHAR(128)  NOT NULL,
    row_json    VARCHAR(2000) NOT NULL,
    owner_domain VARCHAR(16)  NOT NULL,
    apply_order INT           NOT NULL,
    PRIMARY KEY (suite_code, version, data_set, natural_key)
);

CREATE TABLE suite_sample_document (
    suite_code  VARCHAR(32)   NOT NULL,
    version     VARCHAR(16)   NOT NULL,
    doc_type    VARCHAR(32)   NOT NULL,
    sample_code VARCHAR(64)   NOT NULL,
    unit_code   VARCHAR(32),
    doc_json    VARCHAR(4000),
    scenario    VARCHAR(200),
    PRIMARY KEY (suite_code, version, doc_type, sample_code)
);

CREATE TABLE suite_feature_flag (
    suite_code    VARCHAR(32)   NOT NULL,
    version       VARCHAR(16)   NOT NULL,
    flag_key      VARCHAR(64)   NOT NULL,
    default_value VARCHAR(64)   NOT NULL,
    value_type    VARCHAR(16)   NOT NULL,
    unit_code     VARCHAR(32),
    description   VARCHAR(500),
    PRIMARY KEY (suite_code, version, flag_key)
);

CREATE INDEX idx_suite_unit_code ON suite_unit (unit_code, version);
CREATE INDEX idx_suite_package_industry ON suite_package (industry_code, status);
