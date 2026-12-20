-- 学籍与异动（EDU-V02）：学生档案、学期学籍快照、异动单、毕业审核。
-- 敏感字段只存密文与盲索引；status / registration_status / fee_status 三个字段语义独立，不得混用。

CREATE TABLE edu_student (
    id                       VARCHAR(40)  PRIMARY KEY,
    tenant_id                VARCHAR(32)  NOT NULL,
    student_no               VARCHAR(32)  NOT NULL,
    name                     VARCHAR(64)  NOT NULL,
    gender                   VARCHAR(8)   NOT NULL,
    birth_date               DATE         NOT NULL,
    id_card_encrypted        VARCHAR(512) NOT NULL,
    id_card_hash             VARCHAR(64)  NOT NULL,
    phone_encrypted          VARCHAR(512) NOT NULL,
    phone_hash               VARCHAR(64)  NOT NULL,
    guardian_name_encrypted  VARCHAR(512),
    guardian_phone_encrypted VARCHAR(512),
    campus_id                VARCHAR(40)  NOT NULL,
    department_id            VARCHAR(40)  NOT NULL,
    major_code               VARCHAR(32)  NOT NULL,
    major_name               VARCHAR(128),
    class_id                 VARCHAR(40),
    grade                    VARCHAR(8)   NOT NULL,
    level                    VARCHAR(24)  NOT NULL,
    study_form               VARCHAR(16)  NOT NULL,
    enrollment_date          DATE         NOT NULL,
    expected_graduation_date DATE         NOT NULL,
    actual_graduation_date   DATE,
    status                   VARCHAR(16)  NOT NULL,
    fee_status               VARCHAR(16)  NOT NULL,
    application_id           VARCHAR(40),
    offer_id                 VARCHAR(40),
    enrollment_id            VARCHAR(40),
    external_ref             VARCHAR(4000),
    remark                   VARCHAR(500),
    -- 在籍占位：status <> 'WITHDRAWN' 为 'Y'，退学后释放（唯一索引忽略 NULL）
    active_token             VARCHAR(8),
    version                  INTEGER      NOT NULL,
    created_by               VARCHAR(64),
    created_at               TIMESTAMP    NOT NULL,
    updated_at               TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_student_no ON edu_student (tenant_id, student_no);
CREATE UNIQUE INDEX uk_edu_student_active
    ON edu_student (tenant_id, id_card_hash, level, active_token);
CREATE INDEX idx_edu_student_roster
    ON edu_student (tenant_id, campus_id, department_id, status);
CREATE INDEX idx_edu_student_class ON edu_student (tenant_id, class_id, status);
CREATE INDEX idx_edu_student_grade ON edu_student (tenant_id, grade, major_code);

CREATE TABLE edu_student_status (
    id                  VARCHAR(40)  PRIMARY KEY,
    tenant_id           VARCHAR(32)  NOT NULL,
    student_id          VARCHAR(40)  NOT NULL,
    term                VARCHAR(16)  NOT NULL,
    school_year         VARCHAR(9)   NOT NULL,
    campus_id           VARCHAR(40)  NOT NULL,
    grade               VARCHAR(8)   NOT NULL,
    major_code          VARCHAR(32)  NOT NULL,
    class_id            VARCHAR(40),
    status              VARCHAR(16)  NOT NULL,
    registration_status VARCHAR(16)  NOT NULL,
    registered_at       TIMESTAMP,
    registered_by       VARCHAR(64),
    fee_status          VARCHAR(16)  NOT NULL,
    source              VARCHAR(16)  NOT NULL,
    version             INTEGER      NOT NULL,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_student_status_term
    ON edu_student_status (tenant_id, student_id, term);
CREATE INDEX idx_edu_student_status_query
    ON edu_student_status (tenant_id, term, campus_id, registration_status);

CREATE TABLE edu_status_change (
    id                    VARCHAR(40)  PRIMARY KEY,
    tenant_id             VARCHAR(32)  NOT NULL,
    change_no             VARCHAR(40)  NOT NULL,
    student_id            VARCHAR(40)  NOT NULL,
    change_type           VARCHAR(24)  NOT NULL,
    apply_date            DATE         NOT NULL,
    effective_date        DATE         NOT NULL,
    term                  VARCHAR(16)  NOT NULL,
    from_status           VARCHAR(16),
    to_status             VARCHAR(16)  NOT NULL,
    from_major            VARCHAR(32),
    to_major              VARCHAR(32),
    from_class_id         VARCHAR(40),
    to_class_id           VARCHAR(40),
    from_department_id    VARCHAR(40),
    to_department_id      VARCHAR(40),
    suspend_reason        VARCHAR(64),
    expected_resume_date  DATE,
    withdraw_reason       VARCHAR(24),
    extend_to_term        VARCHAR(16),
    reason                VARCHAR(500) NOT NULL,
    attachments           VARCHAR(4000),
    approval_status       VARCHAR(16)  NOT NULL,
    approver_id           VARCHAR(64),
    approver_name         VARCHAR(64),
    approved_at           TIMESTAMP,
    approval_chain        VARCHAR(4000),
    effective_at          TIMESTAMP,
    diff_json             VARCHAR(4000),
    -- 在办占位：PENDING/APPROVED/EFFECTIVE 为 'Y'，用于同生效日互斥唯一索引
    active_token          VARCHAR(8),
    version               INTEGER      NOT NULL,
    created_by            VARCHAR(64),
    created_at            TIMESTAMP    NOT NULL,
    updated_at            TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_status_change_no ON edu_status_change (tenant_id, change_no);
CREATE UNIQUE INDEX uk_edu_status_change_effective
    ON edu_status_change (tenant_id, student_id, effective_date, active_token);
CREATE INDEX idx_edu_status_change_due
    ON edu_status_change (tenant_id, approval_status, effective_date);

CREATE TABLE edu_graduation (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    student_id       VARCHAR(40)  NOT NULL,
    term             VARCHAR(16)  NOT NULL,
    graduation_type  VARCHAR(16)  NOT NULL,
    audit_status     VARCHAR(16)  NOT NULL,
    credits_ok       BOOLEAN      NOT NULL,
    fee_ok           BOOLEAN      NOT NULL,
    discipline_ok    BOOLEAN      NOT NULL,
    materials_ok     BOOLEAN      NOT NULL,
    audit_detail     VARCHAR(4000),
    certificate_no   VARCHAR(40),
    issued_at        TIMESTAMP,
    issued_by        VARCHAR(64),
    remark           VARCHAR(500),
    -- 有效毕业单占位：非 REJECTED 为 'Y'
    active_token     VARCHAR(8),
    version          INTEGER      NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_graduation_cert ON edu_graduation (tenant_id, certificate_no);
CREATE UNIQUE INDEX uk_edu_graduation_student
    ON edu_graduation (tenant_id, student_id, active_token);
CREATE INDEX idx_edu_graduation_query ON edu_graduation (tenant_id, term, audit_status);
