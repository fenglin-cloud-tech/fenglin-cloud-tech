-- 签到、分诊、叫号与接诊（CLN-V02b）。

CREATE TABLE cln_visit (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    visit_no         VARCHAR(40)  NOT NULL,
    patient_id       VARCHAR(40)  NOT NULL,
    registration_id  VARCHAR(40)  NOT NULL,
    campus_id        VARCHAR(40)  NOT NULL,
    department_id    VARCHAR(40)  NOT NULL,
    doctor_id        VARCHAR(40)  NOT NULL,
    parent_visit_id  VARCHAR(40),
    visit_type       VARCHAR(16)  NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    triage_level     VARCHAR(8),
    started_at       TIMESTAMP,
    finished_at      TIMESTAMP,
    chief_complaint  VARCHAR(500),
    diagnosis_summary VARCHAR(500),
    follow_up_days   INTEGER,
    version          INTEGER      NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_cln_visit_no ON cln_visit (tenant_id, visit_no);
CREATE INDEX idx_cln_visit_patient ON cln_visit (tenant_id, patient_id, started_at);
CREATE INDEX idx_cln_visit_dept ON cln_visit (tenant_id, department_id, status);
CREATE INDEX idx_cln_visit_registration ON cln_visit (tenant_id, registration_id);

CREATE TABLE cln_queue_ticket (
    id            VARCHAR(40) PRIMARY KEY,
    tenant_id     VARCHAR(32) NOT NULL,
    queue_date    DATE        NOT NULL,
    campus_id     VARCHAR(40) NOT NULL,
    department_id VARCHAR(40) NOT NULL,
    doctor_id     VARCHAR(40) NOT NULL,
    visit_id      VARCHAR(40) NOT NULL,
    queue_no      VARCHAR(16) NOT NULL,
    priority      INTEGER     NOT NULL,
    status        VARCHAR(16) NOT NULL,
    call_count    INTEGER     NOT NULL,
    called_at     TIMESTAMP,
    called_by     VARCHAR(64),
    served_at     TIMESTAMP,
    skip_reason   VARCHAR(200),
    version       INTEGER     NOT NULL,
    created_at    TIMESTAMP   NOT NULL,
    updated_at    TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_cln_queue_ticket_no
    ON cln_queue_ticket (tenant_id, queue_date, department_id, queue_no);
CREATE INDEX idx_cln_queue_ticket_query
    ON cln_queue_ticket (tenant_id, queue_date, department_id, status, priority);
CREATE INDEX idx_cln_queue_ticket_visit ON cln_queue_ticket (tenant_id, visit_id);

CREATE TABLE cln_triage_record (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    visit_id         VARCHAR(40)  NOT NULL,
    temperature      DECIMAL(4,1),
    pulse            INTEGER,
    respiration      INTEGER,
    systolic         INTEGER,
    diastolic        INTEGER,
    height           DECIMAL(5,1),
    weight           DECIMAL(5,1),
    pain_score       INTEGER,
    triage_level     VARCHAR(8)   NOT NULL,
    override_reason  VARCHAR(200),
    note             VARCHAR(500),
    nurse_id         VARCHAR(64),
    recorded_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_cln_triage_record_visit ON cln_triage_record (tenant_id, visit_id);

CREATE TABLE cln_visit_transfer (
    id                VARCHAR(40) PRIMARY KEY,
    tenant_id         VARCHAR(32) NOT NULL,
    visit_id          VARCHAR(40) NOT NULL,
    from_department_id VARCHAR(40) NOT NULL,
    to_department_id  VARCHAR(40) NOT NULL,
    to_doctor_id      VARCHAR(40),
    reason            VARCHAR(200) NOT NULL,
    transferred_by    VARCHAR(64),
    transferred_at    TIMESTAMP   NOT NULL,
    new_visit_id      VARCHAR(40)
);

CREATE INDEX idx_cln_visit_transfer_visit ON cln_visit_transfer (tenant_id, visit_id);
