-- 丰麟云合同·法务与诉讼（FL-GRC-02）、内控与审计（FL-GRC-03）P2 批次一：
-- 法务侧覆盖案件登记与阶段（立案/审理/判决/执行/关闭）、外聘律所与律师、法律咨询工单、
-- 知识产权（商标/专利/软著）台账、法律风险台账、案件费用与回款；
-- 审计侧覆盖风险矩阵、内控流程与关键控制点、审计计划与项目、审计底稿、
-- 问题与整改跟踪、举报与调查（匿名编号）。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V101__grc_legal_audit_rls.sql 启用行级安全。

-- ---------------------------------------------------------------- GRC-02 法务与诉讼

CREATE TABLE grc_legal_law_firm (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    code         VARCHAR(32)  NOT NULL,
    name         VARCHAR(128) NOT NULL,
    grade        VARCHAR(16)  NOT NULL,
    contact      VARCHAR(64),
    phone        VARCHAR(32),
    email        VARCHAR(128),
    address      VARCHAR(200),
    status       VARCHAR(16)  NOT NULL,
    remark       VARCHAR(500),
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_law_firm_code ON grc_legal_law_firm (tenant_id, code);

CREATE TABLE grc_legal_lawyer (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    code        VARCHAR(32)    NOT NULL,
    firm_id     VARCHAR(40)    NOT NULL,
    firm_name   VARCHAR(128)   NOT NULL,
    name        VARCHAR(64)    NOT NULL,
    license_no  VARCHAR(64)    NOT NULL,
    specialty   VARCHAR(64),
    phone       VARCHAR(32),
    email       VARCHAR(128),
    hourly_rate DECIMAL(20, 2) NOT NULL,
    status      VARCHAR(16)    NOT NULL,
    remark      VARCHAR(500),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_lawyer_code ON grc_legal_lawyer (tenant_id, code);
CREATE INDEX idx_grc_legal_lawyer_firm ON grc_legal_lawyer (tenant_id, firm_id, status);

CREATE TABLE grc_legal_case (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    case_no         VARCHAR(40)    NOT NULL,
    title           VARCHAR(128)   NOT NULL,
    case_type       VARCHAR(24)    NOT NULL,
    stage           VARCHAR(24)    NOT NULL,
    court           VARCHAR(128),
    cause           VARCHAR(128),
    opposing_party  VARCHAR(128),
    claim_amount    DECIMAL(20, 2) NOT NULL,
    currency        VARCHAR(8)     NOT NULL,
    department_id   VARCHAR(32),
    department_name VARCHAR(64),
    owner_id        VARCHAR(32),
    owner_name      VARCHAR(64),
    law_firm_id     VARCHAR(40),
    law_firm_name   VARCHAR(128),
    lawyer_id       VARCHAR(40),
    lawyer_name     VARCHAR(64),
    filing_date     DATE           NOT NULL,
    judgment_date   DATE,
    enforcement_date DATE,
    closed_at       TIMESTAMP,
    result          VARCHAR(16),
    remark          VARCHAR(500),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_case_no ON grc_legal_case (tenant_id, case_no);
CREATE INDEX idx_grc_legal_case_stage ON grc_legal_case (tenant_id, stage);
CREATE INDEX idx_grc_legal_case_type ON grc_legal_case (tenant_id, case_type);

CREATE TABLE grc_legal_case_stage (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    case_id     VARCHAR(40)  NOT NULL,
    stage       VARCHAR(24)  NOT NULL,
    occurred_at TIMESTAMP    NOT NULL,
    operator    VARCHAR(64),
    summary     VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_grc_legal_case_stage_case
    ON grc_legal_case_stage (tenant_id, case_id, occurred_at);

CREATE TABLE grc_legal_fee (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    case_id       VARCHAR(40)    NOT NULL,
    fee_no        VARCHAR(40)    NOT NULL,
    fee_type      VARCHAR(24)    NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL,
    currency      VARCHAR(8)     NOT NULL,
    incurred_date DATE           NOT NULL,
    payee         VARCHAR(128),
    status        VARCHAR(16)    NOT NULL,
    paid_at       TIMESTAMP,
    invoice_no    VARCHAR(64),
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_fee_no ON grc_legal_fee (tenant_id, fee_no);
CREATE INDEX idx_grc_legal_fee_case ON grc_legal_fee (tenant_id, case_id, incurred_date);

CREATE TABLE grc_legal_recovery (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    case_id       VARCHAR(40)    NOT NULL,
    recovery_no   VARCHAR(40)    NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL,
    currency      VARCHAR(8)     NOT NULL,
    received_date DATE           NOT NULL,
    payer         VARCHAR(128),
    method        VARCHAR(16)    NOT NULL,
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_recovery_no ON grc_legal_recovery (tenant_id, recovery_no);
CREATE INDEX idx_grc_legal_recovery_case
    ON grc_legal_recovery (tenant_id, case_id, received_date);

CREATE TABLE grc_legal_consultation (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    ticket_no       VARCHAR(40)  NOT NULL,
    subject         VARCHAR(128) NOT NULL,
    category        VARCHAR(24)  NOT NULL,
    priority        VARCHAR(16)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    requester_id    VARCHAR(32),
    requester_name  VARCHAR(64),
    department_name VARCHAR(64),
    question        VARCHAR(2000) NOT NULL,
    assignee_id     VARCHAR(32),
    assignee_name   VARCHAR(64),
    answer          VARCHAR(2000),
    answered_at     TIMESTAMP,
    closed_at       TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_consultation_no ON grc_legal_consultation (tenant_id, ticket_no);
CREATE INDEX idx_grc_legal_consultation_status
    ON grc_legal_consultation (tenant_id, status, priority);

CREATE TABLE grc_legal_ip_asset (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    ip_no       VARCHAR(40)  NOT NULL,
    ip_type     VARCHAR(24)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    applicant   VARCHAR(128) NOT NULL,
    owner_dept  VARCHAR(64),
    status      VARCHAR(16)  NOT NULL,
    apply_date  DATE         NOT NULL,
    grant_date  DATE,
    expiry_date DATE,
    remark      VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_ip_no ON grc_legal_ip_asset (tenant_id, ip_no);
CREATE INDEX idx_grc_legal_ip_type ON grc_legal_ip_asset (tenant_id, ip_type, status);

CREATE TABLE grc_legal_risk (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    risk_no         VARCHAR(40)  NOT NULL,
    title           VARCHAR(128) NOT NULL,
    category        VARCHAR(24)  NOT NULL,
    level           VARCHAR(16)  NOT NULL,
    probability     VARCHAR(16)  NOT NULL,
    impact          VARCHAR(16)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    owner_id        VARCHAR(32),
    owner_name      VARCHAR(64),
    department_name VARCHAR(64),
    due_date        DATE,
    mitigation      VARCHAR(1000),
    source          VARCHAR(16)  NOT NULL,
    related_case_id VARCHAR(40),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_legal_risk_no ON grc_legal_risk (tenant_id, risk_no);
CREATE INDEX idx_grc_legal_risk_level ON grc_legal_risk (tenant_id, level, status);

-- ---------------------------------------------------------------- GRC-03 内控与审计

CREATE TABLE grc_audit_risk (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    risk_no         VARCHAR(40)  NOT NULL,
    name            VARCHAR(128) NOT NULL,
    category        VARCHAR(24)  NOT NULL,
    likelihood      INT          NOT NULL,
    impact          INT          NOT NULL,
    score           INT          NOT NULL,
    level           VARCHAR(16)  NOT NULL,
    response        VARCHAR(16)  NOT NULL,
    owner_name      VARCHAR(64),
    department_name VARCHAR(64),
    status          VARCHAR(16)  NOT NULL,
    remark          VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_risk_no ON grc_audit_risk (tenant_id, risk_no);
CREATE INDEX idx_grc_audit_risk_level ON grc_audit_risk (tenant_id, level, status);

CREATE TABLE grc_audit_process (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    code            VARCHAR(32)  NOT NULL,
    name            VARCHAR(128) NOT NULL,
    domain          VARCHAR(24)  NOT NULL,
    owner_name      VARCHAR(64),
    department_name VARCHAR(64),
    status          VARCHAR(16)  NOT NULL,
    description     VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_process_code ON grc_audit_process (tenant_id, code);

CREATE TABLE grc_audit_control_point (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    process_id   VARCHAR(40)  NOT NULL,
    code         VARCHAR(32)  NOT NULL,
    name         VARCHAR(128) NOT NULL,
    control_type VARCHAR(16)  NOT NULL,
    frequency    VARCHAR(24)  NOT NULL,
    key_control  BOOLEAN      NOT NULL,
    test_method  VARCHAR(500),
    owner_name   VARCHAR(64),
    status       VARCHAR(16)  NOT NULL,
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_control_point_code
    ON grc_audit_control_point (tenant_id, process_id, code);

CREATE TABLE grc_audit_plan (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    plan_no     VARCHAR(40)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    plan_year   INT          NOT NULL,
    plan_type   VARCHAR(24)  NOT NULL,
    scope       VARCHAR(500),
    start_date  DATE         NOT NULL,
    end_date    DATE         NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    owner_name  VARCHAR(64),
    approved_at TIMESTAMP,
    remark      VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_plan_no ON grc_audit_plan (tenant_id, plan_no);

CREATE TABLE grc_audit_project (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    project_no      VARCHAR(40)  NOT NULL,
    plan_id         VARCHAR(40)  NOT NULL,
    name            VARCHAR(128) NOT NULL,
    audit_type      VARCHAR(24)  NOT NULL,
    objective       VARCHAR(1000),
    risk_level      VARCHAR(16)  NOT NULL,
    start_date      DATE         NOT NULL,
    end_date        DATE         NOT NULL,
    lead_auditor    VARCHAR(64),
    department_name VARCHAR(64),
    status          VARCHAR(16)  NOT NULL,
    closed_at       TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_project_no ON grc_audit_project (tenant_id, project_no);
CREATE INDEX idx_grc_audit_project_plan ON grc_audit_project (tenant_id, plan_id, status);

CREATE TABLE grc_audit_workpaper (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    project_id     VARCHAR(40)  NOT NULL,
    workpaper_no   VARCHAR(40)  NOT NULL,
    title          VARCHAR(128) NOT NULL,
    procedure_desc VARCHAR(1000),
    sample_size    INT          NOT NULL,
    conclusion     VARCHAR(1000),
    status         VARCHAR(16)  NOT NULL,
    prepared_by    VARCHAR(64),
    reviewed_by    VARCHAR(64),
    submitted_at   TIMESTAMP,
    reviewed_at    TIMESTAMP,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_workpaper_no ON grc_audit_workpaper (tenant_id, workpaper_no);
CREATE INDEX idx_grc_audit_workpaper_project
    ON grc_audit_workpaper (tenant_id, project_id, status);

CREATE TABLE grc_audit_finding (
    id                 VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    project_id         VARCHAR(40)  NOT NULL,
    project_no         VARCHAR(40)  NOT NULL,
    finding_no         VARCHAR(40)  NOT NULL,
    title              VARCHAR(128) NOT NULL,
    description        VARCHAR(2000),
    severity           VARCHAR(16)  NOT NULL,
    category           VARCHAR(24)  NOT NULL,
    responsible_dept   VARCHAR(64),
    responsible_person VARCHAR(64),
    status             VARCHAR(16)  NOT NULL,
    due_date           DATE         NOT NULL,
    raised_by          VARCHAR(64),
    raised_at          TIMESTAMP    NOT NULL,
    closed_at          TIMESTAMP,
    created_at         TIMESTAMP    NOT NULL,
    updated_at         TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_finding_no ON grc_audit_finding (tenant_id, finding_no);
CREATE INDEX idx_grc_audit_finding_project
    ON grc_audit_finding (tenant_id, project_id, status);
CREATE INDEX idx_grc_audit_finding_severity
    ON grc_audit_finding (tenant_id, severity, status);

CREATE TABLE grc_audit_rectification (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    finding_id  VARCHAR(40)  NOT NULL,
    action      VARCHAR(1000) NOT NULL,
    owner_name  VARCHAR(64),
    due_date    DATE         NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    evidence    VARCHAR(1000),
    submitted_at TIMESTAMP,
    verified_at TIMESTAMP,
    verified_by VARCHAR(64),
    remark      VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_grc_audit_rectification_finding
    ON grc_audit_rectification (tenant_id, finding_id, status);

CREATE TABLE grc_audit_report (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    report_no     VARCHAR(40)  NOT NULL,
    channel       VARCHAR(16)  NOT NULL,
    category      VARCHAR(24)  NOT NULL,
    anonymous     BOOLEAN      NOT NULL,
    reporter_code VARCHAR(40)  NOT NULL,
    content       VARCHAR(2000) NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    received_at   TIMESTAMP    NOT NULL,
    closed_at     TIMESTAMP,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_report_no ON grc_audit_report (tenant_id, report_no);
CREATE INDEX idx_grc_audit_report_status ON grc_audit_report (tenant_id, status);

CREATE TABLE grc_audit_investigation (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    report_id         VARCHAR(40)  NOT NULL,
    investigation_no  VARCHAR(40)  NOT NULL,
    lead_investigator VARCHAR(64),
    team_members      VARCHAR(200),
    start_date        DATE         NOT NULL,
    conclusion        VARCHAR(2000),
    status            VARCHAR(16)  NOT NULL,
    closed_at         TIMESTAMP,
    created_at        TIMESTAMP    NOT NULL,
    updated_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_grc_audit_investigation_no
    ON grc_audit_investigation (tenant_id, investigation_no);
CREATE INDEX idx_grc_audit_investigation_report
    ON grc_audit_investigation (tenant_id, report_id, status);
