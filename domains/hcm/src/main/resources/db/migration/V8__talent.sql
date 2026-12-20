-- 丰麟云人力·招聘与人才（FL-HCM-03）P1：招聘需求、候选人、面试、Offer 与候选人转员工。
-- 丰麟云人力·绩效与目标（FL-HCM-04）P1：绩效周期、目标与关键结果、多源评价、校准与结果。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V102__talent_rls.sql 启用行级安全。

CREATE TABLE rec_requisition (
    id                VARCHAR(32)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    requisition_no    VARCHAR(32)  NOT NULL,
    title             VARCHAR(128) NOT NULL,
    department_id     VARCHAR(32)  NOT NULL,
    position_id       VARCHAR(32)  NOT NULL,
    headcount         INT          NOT NULL,
    filled_count      INT          NOT NULL,
    employment_type   VARCHAR(16)  NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    owner_employee_id VARCHAR(32),
    description       VARCHAR(500),
    opened_at         TIMESTAMP,
    closed_at         TIMESTAMP,
    created_by        VARCHAR(64),
    created_at        TIMESTAMP    NOT NULL,
    updated_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_rec_requisition_no ON rec_requisition (tenant_id, requisition_no);
CREATE INDEX idx_rec_requisition_status ON rec_requisition (tenant_id, status);
CREATE INDEX idx_rec_requisition_department ON rec_requisition (tenant_id, department_id);

CREATE TABLE rec_candidate (
    id                       VARCHAR(32)   PRIMARY KEY,
    tenant_id                VARCHAR(32)   NOT NULL,
    requisition_id           VARCHAR(32)   NOT NULL,
    name                     VARCHAR(64)   NOT NULL,
    mobile                   VARCHAR(32),
    email                    VARCHAR(128),
    source                   VARCHAR(16)   NOT NULL,
    stage                    VARCHAR(16)   NOT NULL,
    current_company          VARCHAR(128),
    expected_salary          DECIMAL(14, 2),
    resume_file_name         VARCHAR(200),
    resume_content_type      VARCHAR(100),
    resume_size_bytes        BIGINT,
    resume_storage_key       VARCHAR(200),
    owner_employee_id        VARCHAR(32),
    employee_id              VARCHAR(32),
    reject_reason            VARCHAR(500),
    created_at               TIMESTAMP     NOT NULL,
    updated_at               TIMESTAMP     NOT NULL
);

CREATE INDEX idx_rec_candidate_requisition ON rec_candidate (tenant_id, requisition_id, stage);
CREATE INDEX idx_rec_candidate_stage ON rec_candidate (tenant_id, stage);

CREATE TABLE rec_interview (
    id                      VARCHAR(32)  PRIMARY KEY,
    tenant_id               VARCHAR(32)  NOT NULL,
    candidate_id            VARCHAR(32)  NOT NULL,
    round_no                INT          NOT NULL,
    round_name              VARCHAR(64)  NOT NULL,
    interviewer_employee_id VARCHAR(32),
    scheduled_at            TIMESTAMP    NOT NULL,
    duration_minutes        INT          NOT NULL,
    mode                    VARCHAR(16)  NOT NULL,
    status                  VARCHAR(16)  NOT NULL,
    feedback                VARCHAR(1000),
    score                   INT,
    created_at              TIMESTAMP    NOT NULL,
    updated_at              TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_rec_interview_round
    ON rec_interview (tenant_id, candidate_id, round_no);
CREATE INDEX idx_rec_interview_schedule ON rec_interview (tenant_id, scheduled_at);

CREATE TABLE rec_offer (
    id                   VARCHAR(32)   PRIMARY KEY,
    tenant_id            VARCHAR(32)   NOT NULL,
    candidate_id         VARCHAR(32)   NOT NULL,
    requisition_id       VARCHAR(32)   NOT NULL,
    base_salary          DECIMAL(14, 2) NOT NULL,
    bonus                DECIMAL(14, 2),
    currency             VARCHAR(8)    NOT NULL,
    status               VARCHAR(16)   NOT NULL,
    approver_employee_id VARCHAR(32),
    approved_at          TIMESTAMP,
    approval_comment     VARCHAR(500),
    accepted_at          TIMESTAMP,
    declined_at          TIMESTAMP,
    decline_reason       VARCHAR(500),
    expires_on           DATE,
    created_by           VARCHAR(64),
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NOT NULL
);

CREATE INDEX idx_rec_offer_candidate ON rec_offer (tenant_id, candidate_id, status);
CREATE INDEX idx_rec_offer_status ON rec_offer (tenant_id, status);

CREATE TABLE perf_cycle (
    id                  VARCHAR(32)  PRIMARY KEY,
    tenant_id           VARCHAR(32)  NOT NULL,
    code                VARCHAR(32)  NOT NULL,
    name                VARCHAR(128) NOT NULL,
    period_type         VARCHAR(16)  NOT NULL,
    period_start        DATE         NOT NULL,
    period_end          DATE         NOT NULL,
    scope_type          VARCHAR(16)  NOT NULL,
    scope_department_id VARCHAR(32),
    status              VARCHAR(16)  NOT NULL,
    self_review_due     DATE,
    manager_review_due  DATE,
    closed_at           TIMESTAMP,
    closed_by           VARCHAR(64),
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_perf_cycle_code ON perf_cycle (tenant_id, code);
CREATE INDEX idx_perf_cycle_status ON perf_cycle (tenant_id, status);

CREATE TABLE perf_goal (
    id          VARCHAR(32)   PRIMARY KEY,
    tenant_id   VARCHAR(32)   NOT NULL,
    cycle_id    VARCHAR(32)   NOT NULL,
    employee_id VARCHAR(32)   NOT NULL,
    objective   VARCHAR(200)  NOT NULL,
    category    VARCHAR(32),
    weight      DECIMAL(5, 2) NOT NULL,
    progress    DECIMAL(5, 2) NOT NULL,
    status      VARCHAR(16)   NOT NULL,
    created_at  TIMESTAMP     NOT NULL,
    updated_at  TIMESTAMP     NOT NULL
);

CREATE INDEX idx_perf_goal_employee ON perf_goal (tenant_id, cycle_id, employee_id);

CREATE TABLE perf_key_result (
    id            VARCHAR(32)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    goal_id       VARCHAR(32)    NOT NULL,
    title         VARCHAR(200)   NOT NULL,
    target_value  DECIMAL(14, 2),
    current_value DECIMAL(14, 2),
    unit          VARCHAR(16),
    weight        DECIMAL(5, 2)  NOT NULL,
    progress      DECIMAL(5, 2)  NOT NULL,
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_perf_key_result_goal ON perf_key_result (tenant_id, goal_id);

CREATE TABLE perf_review (
    id                     VARCHAR(32)   PRIMARY KEY,
    tenant_id              VARCHAR(32)   NOT NULL,
    cycle_id               VARCHAR(32)   NOT NULL,
    employee_id            VARCHAR(32)   NOT NULL,
    reviewer_employee_id   VARCHAR(32),
    review_type            VARCHAR(16)   NOT NULL,
    score                  DECIMAL(5, 2),
    grade                  VARCHAR(8),
    comment                VARCHAR(1000),
    status                 VARCHAR(16)   NOT NULL,
    submitted_at           TIMESTAMP,
    created_at             TIMESTAMP     NOT NULL,
    updated_at             TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_perf_review_source
    ON perf_review (tenant_id, cycle_id, employee_id, review_type, reviewer_employee_id);
CREATE INDEX idx_perf_review_employee ON perf_review (tenant_id, cycle_id, employee_id);

CREATE TABLE perf_calibration (
    id               VARCHAR(32)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    cycle_id         VARCHAR(32)   NOT NULL,
    employee_id      VARCHAR(32)   NOT NULL,
    calibrated_by    VARCHAR(64),
    original_score   DECIMAL(5, 2),
    calibrated_score DECIMAL(5, 2) NOT NULL,
    original_grade   VARCHAR(8),
    calibrated_grade VARCHAR(8),
    comment          VARCHAR(500),
    created_at       TIMESTAMP     NOT NULL
);

CREATE INDEX idx_perf_calibration_cycle ON perf_calibration (tenant_id, cycle_id, employee_id);

CREATE TABLE perf_result (
    tenant_id     VARCHAR(32)   NOT NULL,
    cycle_id      VARCHAR(32)   NOT NULL,
    employee_id   VARCHAR(32)   NOT NULL,
    self_score    DECIMAL(5, 2),
    manager_score DECIMAL(5, 2),
    final_score   DECIMAL(5, 2) NOT NULL,
    grade         VARCHAR(8),
    bucket        VARCHAR(16),
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, cycle_id, employee_id)
);
