-- 招生与录取（EDU-V03）：招生计划、报名、审核留痕、入学考试/面试、录取通知、报到单。
-- 名额口径：remaining = plan_count - issued_count - accepted_count；扣减走带条件原子 UPDATE 防超录。

CREATE TABLE edu_admission_plan (
    id                    VARCHAR(40)   PRIMARY KEY,
    tenant_id             VARCHAR(32)   NOT NULL,
    plan_no               VARCHAR(32)   NOT NULL,
    school_year           VARCHAR(9)    NOT NULL,
    batch_code            VARCHAR(16)   NOT NULL,
    campus_id             VARCHAR(40)   NOT NULL,
    department_id         VARCHAR(40)   NOT NULL,
    major_code            VARCHAR(32)   NOT NULL,
    major_name            VARCHAR(128)  NOT NULL,
    level                 VARCHAR(24)   NOT NULL,
    plan_count            INTEGER       NOT NULL,
    issued_count          INTEGER       NOT NULL,
    accepted_count        INTEGER       NOT NULL,
    enroll_count          INTEGER       NOT NULL,
    deferred_count        INTEGER       NOT NULL,
    fee_standard_item_id  VARCHAR(40)   NOT NULL,
    deposit_amount        DECIMAL(20,4) NOT NULL,
    application_start_at  TIMESTAMP     NOT NULL,
    application_end_at    TIMESTAMP     NOT NULL,
    exam_required         BOOLEAN       NOT NULL,
    min_score             DECIMAL(6,2),
    status                VARCHAR(16)   NOT NULL,
    remark                VARCHAR(500),
    version               INTEGER       NOT NULL,
    created_by            VARCHAR(64),
    created_at            TIMESTAMP     NOT NULL,
    updated_at            TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_edu_admission_plan_no ON edu_admission_plan (tenant_id, plan_no);
CREATE UNIQUE INDEX uk_edu_admission_plan_unique
    ON edu_admission_plan (tenant_id, campus_id, school_year, batch_code, major_code, level);
CREATE INDEX idx_edu_admission_plan_query
    ON edu_admission_plan (tenant_id, campus_id, status, application_end_at);

CREATE TABLE edu_application (
    id                     VARCHAR(40)   PRIMARY KEY,
    tenant_id              VARCHAR(32)   NOT NULL,
    application_no         VARCHAR(40)   NOT NULL,
    plan_id                VARCHAR(40)   NOT NULL,
    campus_id              VARCHAR(40)   NOT NULL,
    department_id          VARCHAR(40)   NOT NULL,
    applicant_name         VARCHAR(64)   NOT NULL,
    id_card_encrypted      VARCHAR(512)  NOT NULL,
    id_card_hash           VARCHAR(64)   NOT NULL,
    gender                 VARCHAR(8)    NOT NULL,
    birth_date             DATE          NOT NULL,
    phone_encrypted        VARCHAR(512)  NOT NULL,
    phone_hash             VARCHAR(64)   NOT NULL,
    guardian_name_encrypted  VARCHAR(512),
    guardian_phone_encrypted VARCHAR(512),
    channel                VARCHAR(16)   NOT NULL,
    crm_lead_id            VARCHAR(40),
    first_choice_major     VARCHAR(32)   NOT NULL,
    second_choice_major    VARCHAR(32),
    exam_id                VARCHAR(40),
    exam_score             DECIMAL(6,2),
    interview_score        DECIMAL(6,2),
    total_score            DECIMAL(6,2),
    qualified              BOOLEAN,
    attachments            VARCHAR(4000),
    status                 VARCHAR(24)   NOT NULL,
    payment_status         VARCHAR(24)   NOT NULL,
    offer_id               VARCHAR(40),
    student_id             VARCHAR(40),
    bill_id                VARCHAR(40),
    submitted_at           TIMESTAMP     NOT NULL,
    confirmed_at           TIMESTAMP,
    checked_in_at          TIMESTAMP,
    review_deadline        TIMESTAMP,
    -- 有效报名占位：非 CANCELLED/REVIEW_REJECTED 为 'Y'，释放后为 NULL（唯一索引忽略 NULL）
    active_token           VARCHAR(8),
    remark                 VARCHAR(500),
    version                INTEGER       NOT NULL,
    created_by             VARCHAR(64),
    created_at             TIMESTAMP     NOT NULL,
    updated_at             TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_edu_application_no ON edu_application (tenant_id, application_no);
-- 防重复报名：同计划同证件盲索引只允许一条有效报名。
CREATE UNIQUE INDEX uk_edu_application_active
    ON edu_application (tenant_id, plan_id, id_card_hash, active_token);
CREATE INDEX idx_edu_application_query
    ON edu_application (tenant_id, campus_id, status, submitted_at);
CREATE INDEX idx_edu_application_plan ON edu_application (tenant_id, plan_id, status);

CREATE TABLE edu_application_log (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    application_id VARCHAR(40)  NOT NULL,
    action         VARCHAR(24)  NOT NULL,
    from_status    VARCHAR(24),
    to_status      VARCHAR(24),
    operator_id    VARCHAR(64),
    operator_name  VARCHAR(64),
    reason         VARCHAR(500),
    diff_json      VARCHAR(4000),
    created_at     TIMESTAMP    NOT NULL
);

CREATE INDEX idx_edu_application_log_app
    ON edu_application_log (tenant_id, application_id, created_at);

CREATE TABLE edu_admission_exam (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    exam_no          VARCHAR(40)  NOT NULL,
    plan_id          VARCHAR(40)  NOT NULL,
    campus_id        VARCHAR(40)  NOT NULL,
    exam_type        VARCHAR(16)  NOT NULL,
    exam_date        DATE         NOT NULL,
    start_time       VARCHAR(8)   NOT NULL,
    end_time         VARCHAR(8)   NOT NULL,
    venue_room_id    VARCHAR(40),
    venue_text       VARCHAR(128) NOT NULL,
    capacity         INTEGER      NOT NULL,
    applicant_count  INTEGER      NOT NULL,
    invigilator_ids  VARCHAR(1000),
    status           VARCHAR(16)  NOT NULL,
    version          INTEGER      NOT NULL,
    created_by       VARCHAR(64),
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_admission_exam_no ON edu_admission_exam (tenant_id, exam_no);
CREATE UNIQUE INDEX uk_edu_admission_exam_slot
    ON edu_admission_exam (tenant_id, plan_id, exam_date, start_time, venue_text);
CREATE INDEX idx_edu_admission_exam_date ON edu_admission_exam (tenant_id, exam_date, status);

CREATE TABLE edu_offer (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    offer_no        VARCHAR(40)   NOT NULL,
    application_id  VARCHAR(40)   NOT NULL,
    plan_id         VARCHAR(40)   NOT NULL,
    campus_id       VARCHAR(40)   NOT NULL,
    department_id   VARCHAR(40)   NOT NULL,
    major_code      VARCHAR(32)   NOT NULL,
    level           VARCHAR(24)   NOT NULL,
    accept_deadline TIMESTAMP     NOT NULL,
    deposit_amount  DECIMAL(20,4) NOT NULL,
    bill_id         VARCHAR(40),
    payment_id      VARCHAR(40),
    paid_amount     DECIMAL(20,4) NOT NULL,
    manual_payment_no VARCHAR(64),
    status          VARCHAR(16)   NOT NULL,
    issued_at       TIMESTAMP     NOT NULL,
    accepted_at     TIMESTAMP,
    revoked_at      TIMESTAMP,
    remark          VARCHAR(500),
    -- 有效录取占位：ISSUED/ACCEPTED 为 'Y'；DECLINED/EXPIRED/REVOKED 释放以便重发新录取
    active_token    VARCHAR(8),
    version         INTEGER       NOT NULL,
    created_by      VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_edu_offer_no ON edu_offer (tenant_id, offer_no);
CREATE UNIQUE INDEX uk_edu_offer_application
    ON edu_offer (tenant_id, application_id, active_token);
CREATE INDEX idx_edu_offer_plan ON edu_offer (tenant_id, plan_id, status, accept_deadline);

CREATE TABLE edu_enrollment (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    enrollment_no   VARCHAR(40)  NOT NULL,
    offer_id        VARCHAR(40)  NOT NULL,
    application_id  VARCHAR(40)  NOT NULL,
    student_id      VARCHAR(40),
    campus_id       VARCHAR(40)  NOT NULL,
    department_id   VARCHAR(40)  NOT NULL,
    major_code      VARCHAR(32)  NOT NULL,
    class_id        VARCHAR(40),
    checkin_at      TIMESTAMP,
    status          VARCHAR(16)  NOT NULL,
    defer_to_year   VARCHAR(9),
    term            VARCHAR(16),
    bill_id         VARCHAR(40),
    operator_id     VARCHAR(64),
    operator_name   VARCHAR(64),
    version         INTEGER      NOT NULL,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_edu_enrollment_no ON edu_enrollment (tenant_id, enrollment_no);
CREATE UNIQUE INDEX uk_edu_enrollment_offer ON edu_enrollment (tenant_id, offer_id);
CREATE INDEX idx_edu_enrollment_query ON edu_enrollment (tenant_id, campus_id, status, checkin_at);
