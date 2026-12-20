-- 医嘱、处方、门诊电子病历与 LIS/PACS 结果索引（CLN-V03）。
-- 红线：不建检查检验主数据与影像存储，只保留申请、结果索引与报告元数据。

CREATE TABLE cln_order (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    order_no       VARCHAR(40)   NOT NULL,
    visit_id       VARCHAR(40)   NOT NULL,
    patient_id     VARCHAR(40)   NOT NULL,
    doctor_id      VARCHAR(40)   NOT NULL,
    order_type     VARCHAR(24)   NOT NULL,
    priority       VARCHAR(16)   NOT NULL,
    charge_item_id VARCHAR(40)   NOT NULL,
    item_name      VARCHAR(128)  NOT NULL,
    spec           VARCHAR(64),
    unit           VARCHAR(32),
    quantity       DECIMAL(20,4) NOT NULL,
    dosage         DECIMAL(20,4),
    dosage_unit    VARCHAR(16),
    frequency      VARCHAR(16),
    route          VARCHAR(16),
    days           INTEGER,
    amount         DECIMAL(20,4) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    clinical_note  VARCHAR(500),
    executed_at    TIMESTAMP,
    executed_by    VARCHAR(64),
    stop_reason    VARCHAR(200),
    cancel_reason  VARCHAR(200),
    revision       INTEGER       NOT NULL,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_cln_order_no ON cln_order (tenant_id, order_no);
CREATE INDEX idx_cln_order_visit ON cln_order (tenant_id, visit_id, status);
CREATE INDEX idx_cln_order_patient ON cln_order (tenant_id, patient_id, created_at);

CREATE TABLE cln_order_execution (
    id             VARCHAR(40) PRIMARY KEY,
    tenant_id      VARCHAR(32) NOT NULL,
    order_id       VARCHAR(40) NOT NULL,
    executed_by    VARCHAR(64),
    executed_at    TIMESTAMP   NOT NULL,
    execution_note VARCHAR(500),
    result_ref     VARCHAR(128),
    result_status  VARCHAR(16) NOT NULL,
    attachment     VARCHAR(4000),
    created_at     TIMESTAMP   NOT NULL
);

CREATE INDEX idx_cln_order_execution_order ON cln_order_execution (tenant_id, order_id);

CREATE TABLE cln_emr_document (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    visit_id        VARCHAR(40)  NOT NULL,
    patient_id      VARCHAR(40)  NOT NULL,
    doctor_id       VARCHAR(40)  NOT NULL,
    template_id     VARCHAR(40),
    chief_complaint VARCHAR(500),
    present_illness VARCHAR(4000),
    past_history    VARCHAR(4000),
    physical_exam   VARCHAR(4000),
    diagnosis       VARCHAR(4000),
    treatment_plan  VARCHAR(4000),
    status          VARCHAR(16)  NOT NULL,
    signed_at       TIMESTAMP,
    signed_by       VARCHAR(64),
    signature_hash  VARCHAR(64),
    amended_from    VARCHAR(40),
    amend_reason    VARCHAR(200),
    revision        INTEGER      NOT NULL,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_cln_emr_document_visit ON cln_emr_document (tenant_id, visit_id, status);
CREATE INDEX idx_cln_emr_document_patient ON cln_emr_document (tenant_id, patient_id);

-- 病历历史版本：每次保存/修订写快照，签名后原版本不可修改。
CREATE TABLE cln_emr_document_version (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    document_id   VARCHAR(40)  NOT NULL,
    revision      INTEGER      NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    content_json  VARCHAR(8000) NOT NULL,
    change_reason VARCHAR(200),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_cln_emr_document_version
    ON cln_emr_document_version (tenant_id, document_id, revision);

CREATE TABLE cln_emr_template (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    department_id VARCHAR(40),
    name          VARCHAR(128) NOT NULL,
    doc_type      VARCHAR(32)  NOT NULL,
    schema_json   VARCHAR(8000),
    is_default    BOOLEAN      NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    version       INTEGER      NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE INDEX idx_cln_emr_template_dept ON cln_emr_template (tenant_id, department_id, status);

CREATE TABLE cln_prescription (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    rx_no         VARCHAR(40)   NOT NULL,
    visit_id      VARCHAR(40)   NOT NULL,
    patient_id    VARCHAR(40)   NOT NULL,
    doctor_id     VARCHAR(40)   NOT NULL,
    order_id      VARCHAR(40),
    status        VARCHAR(24)   NOT NULL,
    total_amount  DECIMAL(20,4) NOT NULL,
    verified_by   VARCHAR(64),
    verified_at   TIMESTAMP,
    dispensed_by  VARCHAR(64),
    dispensed_at  TIMESTAMP,
    reject_reason VARCHAR(200),
    revision      INTEGER       NOT NULL,
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_cln_prescription_no ON cln_prescription (tenant_id, rx_no);
CREATE INDEX idx_cln_prescription_visit ON cln_prescription (tenant_id, visit_id, status);

CREATE TABLE cln_prescription_item (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    prescription_id VARCHAR(40)   NOT NULL,
    order_id        VARCHAR(40)   NOT NULL,
    drug_id         VARCHAR(40),
    drug_name       VARCHAR(128)  NOT NULL,
    spec            VARCHAR(64),
    dosage          DECIMAL(20,4),
    frequency       VARCHAR(16),
    route           VARCHAR(16),
    days            INTEGER,
    quantity        DECIMAL(20,4) NOT NULL,
    unit            VARCHAR(32),
    unit_price      DECIMAL(20,4) NOT NULL,
    amount          DECIMAL(20,4) NOT NULL
);

CREATE INDEX idx_cln_prescription_item_rx ON cln_prescription_item (tenant_id, prescription_id);

-- LIS 申请与结果索引（第三方 LIS 为 SoR，本域不建检验主数据）。
CREATE TABLE cln_lis_request (
    id           VARCHAR(40) PRIMARY KEY,
    tenant_id    VARCHAR(32) NOT NULL,
    order_id     VARCHAR(40) NOT NULL,
    visit_id     VARCHAR(40) NOT NULL,
    patient_id   VARCHAR(40) NOT NULL,
    specimen_no  VARCHAR(40),
    status       VARCHAR(16) NOT NULL,
    requested_at TIMESTAMP   NOT NULL,
    updated_at   TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_cln_lis_request_order ON cln_lis_request (tenant_id, order_id);
CREATE INDEX idx_cln_lis_request_specimen ON cln_lis_request (tenant_id, specimen_no);

CREATE TABLE cln_lis_result (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    order_id      VARCHAR(40),
    visit_id      VARCHAR(40),
    patient_id    VARCHAR(40)  NOT NULL,
    specimen_no   VARCHAR(40)  NOT NULL,
    result_no     VARCHAR(40)  NOT NULL,
    reported_at   TIMESTAMP    NOT NULL,
    critical_flag BOOLEAN      NOT NULL,
    items_json    VARCHAR(8000),
    created_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_cln_lis_result
    ON cln_lis_result (tenant_id, specimen_no, result_no);
CREATE INDEX idx_cln_lis_result_order ON cln_lis_result (tenant_id, order_id);

-- PACS 检查索引与报告元数据（不存影像文件）。
CREATE TABLE cln_pacs_study (
    id                 VARCHAR(40) PRIMARY KEY,
    tenant_id          VARCHAR(32) NOT NULL,
    study_instance_uid VARCHAR(128) NOT NULL,
    visit_id           VARCHAR(40) NOT NULL,
    order_id           VARCHAR(40),
    modality           VARCHAR(16),
    study_at           TIMESTAMP,
    status             VARCHAR(16) NOT NULL,
    created_at         TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_cln_pacs_study
    ON cln_pacs_study (tenant_id, study_instance_uid);
CREATE INDEX idx_cln_pacs_study_visit ON cln_pacs_study (tenant_id, visit_id);

CREATE TABLE cln_pacs_report (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    study_id       VARCHAR(40)  NOT NULL,
    visit_id       VARCHAR(40)  NOT NULL,
    report_version INTEGER      NOT NULL,
    conclusion     VARCHAR(4000),
    report_url     VARCHAR(1000),
    released_at    TIMESTAMP,
    created_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_cln_pacs_report
    ON cln_pacs_report (tenant_id, study_id, report_version);
