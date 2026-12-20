-- 丰麟云人力·组织人事（FL-HCM-01）P0：法人、部门、岗位、编制、员工花名册、
-- 入转调离异动时间线、劳动合同（先存附件元数据）。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V100__rls.sql 启用行级安全。

CREATE TABLE hcm_legal_entity (
    id          VARCHAR(32)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    short_name  VARCHAR(64),
    credit_code VARCHAR(32),
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_hcm_legal_entity_name ON hcm_legal_entity (tenant_id, name);

CREATE TABLE hcm_department (
    id                  VARCHAR(32)  PRIMARY KEY,
    tenant_id           VARCHAR(32)  NOT NULL,
    legal_entity_id     VARCHAR(32)  NOT NULL,
    parent_id           VARCHAR(32),
    name                VARCHAR(128) NOT NULL,
    code                VARCHAR(32)  NOT NULL,
    path                VARCHAR(512) NOT NULL,
    level_no            INT          NOT NULL,
    manager_employee_id VARCHAR(32),
    status              VARCHAR(16)  NOT NULL,
    sort_order          INT          NOT NULL,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_hcm_department_code ON hcm_department (tenant_id, code);
CREATE INDEX idx_hcm_department_parent ON hcm_department (tenant_id, parent_id);
CREATE INDEX idx_hcm_department_path ON hcm_department (tenant_id, path);

CREATE TABLE hcm_position (
    id         VARCHAR(32)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    job_family VARCHAR(32),
    job_level  VARCHAR(16),
    status     VARCHAR(16)  NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_hcm_position_code ON hcm_position (tenant_id, code);

CREATE TABLE hcm_employee (
    id                   VARCHAR(32)  PRIMARY KEY,
    tenant_id            VARCHAR(32)  NOT NULL,
    employee_no          VARCHAR(32)  NOT NULL,
    name                 VARCHAR(64)  NOT NULL,
    gender               VARCHAR(16),
    mobile               VARCHAR(32),
    email                VARCHAR(128),
    id_card_masked       VARCHAR(32),
    birth_date           DATE,
    legal_entity_id      VARCHAR(32),
    department_id        VARCHAR(32),
    position_id          VARCHAR(32),
    manager_id           VARCHAR(32),
    employment_type      VARCHAR(16)  NOT NULL,
    status               VARCHAR(16)  NOT NULL,
    hire_date            DATE         NOT NULL,
    probation_months     INT          NOT NULL,
    probation_end_date   DATE,
    regularization_date  DATE,
    leave_date           DATE,
    leave_reason         VARCHAR(500),
    iam_user_id          VARCHAR(32),
    iam_username         VARCHAR(64),
    iam_status           VARCHAR(16),
    created_at           TIMESTAMP    NOT NULL,
    updated_at           TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_hcm_employee_no ON hcm_employee (tenant_id, employee_no);
CREATE INDEX idx_hcm_employee_department ON hcm_employee (tenant_id, department_id);
CREATE INDEX idx_hcm_employee_manager ON hcm_employee (tenant_id, manager_id);
CREATE INDEX idx_hcm_employee_iam ON hcm_employee (tenant_id, iam_user_id);

CREATE TABLE hcm_employment_event (
    id                 VARCHAR(32)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    employee_id        VARCHAR(32)  NOT NULL,
    event_type         VARCHAR(32)  NOT NULL,
    effective_date     DATE         NOT NULL,
    from_department_id VARCHAR(32),
    to_department_id   VARCHAR(32),
    from_position_id   VARCHAR(32),
    to_position_id     VARCHAR(32),
    from_manager_id    VARCHAR(32),
    to_manager_id      VARCHAR(32),
    remark             VARCHAR(500),
    operator           VARCHAR(64),
    created_at         TIMESTAMP    NOT NULL
);

CREATE INDEX idx_hcm_event_employee ON hcm_employment_event (tenant_id, employee_id, created_at);

CREATE TABLE hcm_contract (
    id                       VARCHAR(32)  PRIMARY KEY,
    tenant_id                VARCHAR(32)  NOT NULL,
    employee_id              VARCHAR(32)  NOT NULL,
    contract_no              VARCHAR(64)  NOT NULL,
    contract_type            VARCHAR(32)  NOT NULL,
    start_date               DATE         NOT NULL,
    end_date                 DATE,
    status                   VARCHAR(16)  NOT NULL,
    attachment_file_name     VARCHAR(200),
    attachment_content_type  VARCHAR(100),
    attachment_size_bytes    BIGINT,
    attachment_storage_key   VARCHAR(200),
    created_at               TIMESTAMP    NOT NULL,
    updated_at               TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_hcm_contract_no ON hcm_contract (tenant_id, contract_no);
CREATE INDEX idx_hcm_contract_employee ON hcm_contract (tenant_id, employee_id);

CREATE TABLE hcm_headcount (
    tenant_id     VARCHAR(32) NOT NULL,
    department_id VARCHAR(32) NOT NULL,
    position_id   VARCHAR(32) NOT NULL,
    planned_count INT         NOT NULL,
    created_at    TIMESTAMP   NOT NULL,
    updated_at    TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, department_id, position_id)
);
