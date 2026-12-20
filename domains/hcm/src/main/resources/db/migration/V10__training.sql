-- 丰麟云人力·培训与学习（FL-HCM-06）：课程与课件元数据、内外部讲师、培训计划与预算、
-- 报名与审批、培训班次与排课、签到与学时、考试与题库、证书与到期提醒、培训档案与合规完成率。
-- 课件与课程封面仅引用协同办公（OAC）知识文章 id，不在本域维护知识正文。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V103__training_rls.sql 启用行级安全。

CREATE TABLE trn_course (
    id                 VARCHAR(32)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    course_no          VARCHAR(32)  NOT NULL,
    title              VARCHAR(128) NOT NULL,
    category           VARCHAR(16)  NOT NULL,
    delivery_mode      VARCHAR(16)  NOT NULL,
    provider           VARCHAR(16)  NOT NULL,
    credit_hours       DECIMAL(6, 2) NOT NULL,
    compliance_flag    BOOLEAN      NOT NULL,
    status             VARCHAR(16)  NOT NULL,
    description        VARCHAR(500),
    target_audience    VARCHAR(200),
    cover_article_id   VARCHAR(40),
    owner_employee_id  VARCHAR(32),
    created_by         VARCHAR(64),
    created_at         TIMESTAMP    NOT NULL,
    updated_at         TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_trn_course_no ON trn_course (tenant_id, course_no);
CREATE INDEX idx_trn_course_status ON trn_course (tenant_id, status, category);

CREATE TABLE trn_course_material (
    id               VARCHAR(32)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    course_id        VARCHAR(32)  NOT NULL,
    title            VARCHAR(200) NOT NULL,
    material_type    VARCHAR(16)  NOT NULL,
    article_id       VARCHAR(40),
    file_name        VARCHAR(200),
    content_type     VARCHAR(100),
    size_bytes       BIGINT,
    storage_key      VARCHAR(200),
    duration_minutes INT,
    sort_order       INT          NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE INDEX idx_trn_course_material_course ON trn_course_material (tenant_id, course_id);

CREATE TABLE trn_instructor (
    id              VARCHAR(32)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    instructor_no   VARCHAR(32)  NOT NULL,
    name            VARCHAR(64)  NOT NULL,
    instructor_type VARCHAR(16)  NOT NULL,
    employee_id     VARCHAR(32),
    organization    VARCHAR(128),
    title           VARCHAR(64),
    mobile          VARCHAR(32),
    email           VARCHAR(128),
    expertise       VARCHAR(200),
    status          VARCHAR(16)  NOT NULL,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_trn_instructor_no ON trn_instructor (tenant_id, instructor_no);
CREATE INDEX idx_trn_instructor_status ON trn_instructor (tenant_id, instructor_type, status);

CREATE TABLE trn_plan (
    id                VARCHAR(32)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    plan_no           VARCHAR(32)   NOT NULL,
    name              VARCHAR(128)  NOT NULL,
    plan_year         INT           NOT NULL,
    period_start      DATE          NOT NULL,
    period_end        DATE          NOT NULL,
    department_id     VARCHAR(32)   NOT NULL,
    owner_employee_id VARCHAR(32),
    budget_amount     DECIMAL(14, 2) NOT NULL,
    used_amount       DECIMAL(14, 2) NOT NULL,
    currency          VARCHAR(8)    NOT NULL,
    status            VARCHAR(16)   NOT NULL,
    approval_comment  VARCHAR(500),
    approved_by       VARCHAR(64),
    approved_at       TIMESTAMP,
    created_by        VARCHAR(64),
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_trn_plan_no ON trn_plan (tenant_id, plan_no);
CREATE INDEX idx_trn_plan_status ON trn_plan (tenant_id, plan_year, status);
CREATE INDEX idx_trn_plan_department ON trn_plan (tenant_id, department_id);

CREATE TABLE trn_session (
    id            VARCHAR(32)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    session_no    VARCHAR(32)   NOT NULL,
    plan_id       VARCHAR(32)   NOT NULL,
    course_id     VARCHAR(32)   NOT NULL,
    instructor_id VARCHAR(32),
    title         VARCHAR(128)  NOT NULL,
    start_at      TIMESTAMP     NOT NULL,
    end_at        TIMESTAMP     NOT NULL,
    location      VARCHAR(128),
    delivery_mode VARCHAR(16)   NOT NULL,
    capacity      INT           NOT NULL,
    cost_amount   DECIMAL(14, 2) NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    schedule_note VARCHAR(500),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_trn_session_no ON trn_session (tenant_id, session_no);
CREATE INDEX idx_trn_session_course ON trn_session (tenant_id, course_id, status);
CREATE INDEX idx_trn_session_plan ON trn_session (tenant_id, plan_id);
CREATE INDEX idx_trn_session_start ON trn_session (tenant_id, start_at);

CREATE TABLE trn_enrollment (
    id               VARCHAR(32)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    session_id       VARCHAR(32)  NOT NULL,
    employee_id      VARCHAR(32)  NOT NULL,
    plan_id          VARCHAR(32),
    status           VARCHAR(16)  NOT NULL,
    source           VARCHAR(16)  NOT NULL,
    approval_comment VARCHAR(500),
    approved_by      VARCHAR(64),
    approved_at      TIMESTAMP,
    enrolled_at      TIMESTAMP    NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_trn_enrollment_session_employee
    ON trn_enrollment (tenant_id, session_id, employee_id);
CREATE INDEX idx_trn_enrollment_status ON trn_enrollment (tenant_id, status);
CREATE INDEX idx_trn_enrollment_employee ON trn_enrollment (tenant_id, employee_id);

CREATE TABLE trn_attendance (
    id            VARCHAR(32)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    session_id    VARCHAR(32)   NOT NULL,
    employee_id   VARCHAR(32)   NOT NULL,
    enrollment_id VARCHAR(32),
    check_in_at   TIMESTAMP,
    check_out_at  TIMESTAMP,
    status        VARCHAR(16)   NOT NULL,
    earned_hours  DECIMAL(6, 2) NOT NULL,
    remark        VARCHAR(500),
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_trn_attendance_session_employee
    ON trn_attendance (tenant_id, session_id, employee_id);

CREATE TABLE trn_question (
    id           VARCHAR(32)   PRIMARY KEY,
    tenant_id    VARCHAR(32)   NOT NULL,
    course_id    VARCHAR(32)   NOT NULL,
    question_type VARCHAR(16)  NOT NULL,
    stem         VARCHAR(500)  NOT NULL,
    options_json VARCHAR(1000),
    answer       VARCHAR(200)  NOT NULL,
    score        INT           NOT NULL,
    difficulty   VARCHAR(8)    NOT NULL,
    status       VARCHAR(16)   NOT NULL,
    created_at   TIMESTAMP     NOT NULL,
    updated_at   TIMESTAMP     NOT NULL
);

CREATE INDEX idx_trn_question_course ON trn_question (tenant_id, course_id);

CREATE TABLE trn_exam (
    id               VARCHAR(32)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    course_id        VARCHAR(32)  NOT NULL,
    session_id       VARCHAR(32),
    title            VARCHAR(128) NOT NULL,
    exam_type        VARCHAR(16)  NOT NULL,
    pass_score       INT          NOT NULL,
    duration_minutes INT          NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    published_at     TIMESTAMP,
    created_by       VARCHAR(64),
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE INDEX idx_trn_exam_course ON trn_exam (tenant_id, course_id, status);

CREATE TABLE trn_exam_question (
    id          VARCHAR(32) PRIMARY KEY,
    tenant_id   VARCHAR(32) NOT NULL,
    exam_id     VARCHAR(32) NOT NULL,
    question_id VARCHAR(32) NOT NULL,
    question_no INT         NOT NULL,
    score       INT         NOT NULL,
    created_at  TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_trn_exam_question ON trn_exam_question (tenant_id, exam_id, question_id);

CREATE TABLE trn_exam_attempt (
    id            VARCHAR(32)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    exam_id       VARCHAR(32)   NOT NULL,
    employee_id   VARCHAR(32)   NOT NULL,
    enrollment_id VARCHAR(32),
    attempt_no    INT           NOT NULL,
    score         DECIMAL(5, 2) NOT NULL,
    passed        BOOLEAN       NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    started_at    TIMESTAMP,
    submitted_at  TIMESTAMP     NOT NULL,
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_trn_attempt_no
    ON trn_exam_attempt (tenant_id, exam_id, employee_id, attempt_no);
CREATE INDEX idx_trn_attempt_employee ON trn_exam_attempt (tenant_id, employee_id);

CREATE TABLE trn_certificate (
    id               VARCHAR(32)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    certificate_no   VARCHAR(32)  NOT NULL,
    employee_id      VARCHAR(32)  NOT NULL,
    course_id        VARCHAR(32)  NOT NULL,
    session_id       VARCHAR(32),
    attempt_id       VARCHAR(32)  NOT NULL,
    title            VARCHAR(128) NOT NULL,
    issuer           VARCHAR(128) NOT NULL,
    issued_at        TIMESTAMP    NOT NULL,
    expires_on       DATE         NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    reminder_days    INT          NOT NULL,
    last_reminded_at TIMESTAMP,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_trn_certificate_no ON trn_certificate (tenant_id, certificate_no);
CREATE UNIQUE INDEX uk_trn_certificate_attempt ON trn_certificate (tenant_id, attempt_id);
CREATE INDEX idx_trn_certificate_employee ON trn_certificate (tenant_id, employee_id, status);
CREATE INDEX idx_trn_certificate_expiry ON trn_certificate (tenant_id, expires_on);

CREATE TABLE trn_record (
    id                VARCHAR(32)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    employee_id       VARCHAR(32)   NOT NULL,
    course_id         VARCHAR(32)   NOT NULL,
    session_id        VARCHAR(32)   NOT NULL,
    plan_id           VARCHAR(32),
    completion_status VARCHAR(16)   NOT NULL,
    earned_hours      DECIMAL(6, 2) NOT NULL,
    final_score       DECIMAL(5, 2),
    passed            BOOLEAN,
    certificate_id    VARCHAR(32),
    completed_at      TIMESTAMP,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_trn_record_employee_session
    ON trn_record (tenant_id, employee_id, session_id);
CREATE INDEX idx_trn_record_employee ON trn_record (tenant_id, employee_id, completion_status);
CREATE INDEX idx_trn_record_course ON trn_record (tenant_id, course_id);

CREATE TABLE trn_compliance_requirement (
    id          VARCHAR(32)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    course_id   VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    target_type VARCHAR(16)  NOT NULL,
    target_id   VARCHAR(32),
    required_by DATE         NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_trn_compliance_course
    ON trn_compliance_requirement (tenant_id, course_id, status);
