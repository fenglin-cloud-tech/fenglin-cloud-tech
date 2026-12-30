-- 丰麟云枢 · 临床域（fl-biz-cln）V1：患者主索引 EMPI（CLN-V01）。
-- 患者身份属敏感个人信息：证件号/手机号只存 AES-256-GCM 密文与 HMAC-SHA256 盲索引，不落明文。

CREATE TABLE cln_patient (
    id                      VARCHAR(40)  PRIMARY KEY,
    tenant_id               VARCHAR(32)  NOT NULL,
    patient_no              VARCHAR(32)  NOT NULL,
    name                    VARCHAR(64)  NOT NULL,
    name_pinyin             VARCHAR(128),
    gender                  VARCHAR(16)  NOT NULL,
    birth_date              DATE         NOT NULL,
    id_type                 VARCHAR(24),
    id_no_encrypted         VARCHAR(512),
    id_no_hash              VARCHAR(64),
    phone_encrypted         VARCHAR(512),
    phone_hash              VARCHAR(64),
    insurance_type          VARCHAR(24)  NOT NULL,
    insurance_no_encrypted  VARCHAR(512),
    insurance_no_hash       VARCHAR(64),
    address_province        VARCHAR(32),
    address_city            VARCHAR(32),
    address_district        VARCHAR(32),
    address_detail          VARCHAR(256),
    guardian_name           VARCHAR(64),
    guardian_phone_encrypted VARCHAR(512),
    primary_campus_id       VARCHAR(40),
    status                  VARCHAR(16)  NOT NULL,
    merged_into             VARCHAR(40),
    allergy_summary         VARCHAR(500),
    privacy_consent_at      TIMESTAMP,
    photo_file_id           VARCHAR(40),
    ext                     VARCHAR(4000),
    version                 INTEGER      NOT NULL,
    created_by              VARCHAR(64),
    created_at              TIMESTAMP    NOT NULL,
    updated_at              TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_cln_patient_no ON cln_patient (tenant_id, patient_no);
CREATE INDEX idx_cln_patient_id_hash ON cln_patient (tenant_id, id_no_hash);
CREATE INDEX idx_cln_patient_phone_hash ON cln_patient (tenant_id, phone_hash);
CREATE INDEX idx_cln_patient_name ON cln_patient (tenant_id, name, birth_date);
CREATE INDEX idx_cln_patient_status ON cln_patient (tenant_id, status);
CREATE INDEX idx_cln_patient_campus ON cln_patient (tenant_id, primary_campus_id);

CREATE TABLE cln_patient_identifier (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    patient_id       VARCHAR(40)  NOT NULL,
    id_type          VARCHAR(24)  NOT NULL,
    id_no_encrypted  VARCHAR(512),
    id_no_hash       VARCHAR(64)  NOT NULL,
    issuer           VARCHAR(128),
    is_primary       BOOLEAN      NOT NULL,
    -- 主标识占位：is_primary=true 时为 'Y'，否则为 NULL，用于唯一索引忽略非主标识
    primary_token    VARCHAR(8),
    status           VARCHAR(16)  NOT NULL,
    verified_at      TIMESTAMP,
    verified_by      VARCHAR(64),
    source_system    VARCHAR(32),
    external_ref     VARCHAR(4000),
    created_at       TIMESTAMP    NOT NULL
);

-- 一证一人：同一租户同一证件类型下证件盲索引唯一。
CREATE UNIQUE INDEX uk_cln_patient_identifier_no
    ON cln_patient_identifier (tenant_id, id_type, id_no_hash);
CREATE INDEX idx_cln_patient_identifier_patient
    ON cln_patient_identifier (tenant_id, patient_id);
-- 同一患者同一证件类型只允许一个主标识（active_token 为空表示非主标识）。
CREATE UNIQUE INDEX uk_cln_patient_identifier_primary
    ON cln_patient_identifier (tenant_id, patient_id, id_type, primary_token);

CREATE TABLE cln_patient_merge_log (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    source_patient_id VARCHAR(40)  NOT NULL,
    target_patient_id VARCHAR(40)  NOT NULL,
    merge_reason      VARCHAR(200),
    field_diff        VARCHAR(4000),
    affected_counts   VARCHAR(1000),
    operated_by       VARCHAR(64),
    operated_at       TIMESTAMP    NOT NULL,
    split_at          TIMESTAMP,
    split_by          VARCHAR(64)
);

CREATE INDEX idx_cln_patient_merge_log_source
    ON cln_patient_merge_log (tenant_id, source_patient_id);

CREATE TABLE cln_patient_split_log (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    merge_log_id      VARCHAR(40)  NOT NULL,
    patient_id        VARCHAR(40)  NOT NULL,
    restored_counts   VARCHAR(1000),
    split_reason      VARCHAR(200),
    operated_by       VARCHAR(64),
    operated_at       TIMESTAMP    NOT NULL
);

CREATE INDEX idx_cln_patient_split_log_merge
    ON cln_patient_split_log (tenant_id, merge_log_id);
