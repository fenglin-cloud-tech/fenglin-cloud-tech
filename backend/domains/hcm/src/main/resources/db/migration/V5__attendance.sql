-- 丰麟云人力·考勤与排班（FL-HCM-02）P0：班次、排班模板、员工排班、打卡记录、
-- 假期类型与额度、请假申请、加班申请与调休、考勤异常申诉、月度考勤汇总与月结锁定。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V101__attendance_rls.sql 启用行级安全。

CREATE TABLE att_shift (
    id                   VARCHAR(32)  PRIMARY KEY,
    tenant_id            VARCHAR(32)  NOT NULL,
    code                 VARCHAR(32)  NOT NULL,
    name                 VARCHAR(64)  NOT NULL,
    start_time           TIME         NOT NULL,
    end_time             TIME         NOT NULL,
    break_minutes        INT          NOT NULL,
    flex_minutes         INT          NOT NULL,
    late_grace_minutes   INT          NOT NULL,
    early_grace_minutes  INT          NOT NULL,
    status               VARCHAR(16)  NOT NULL,
    created_at           TIMESTAMP    NOT NULL,
    updated_at           TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_att_shift_code ON att_shift (tenant_id, code);

CREATE TABLE att_schedule_template (
    id          VARCHAR(32)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    shift_id    VARCHAR(32)  NOT NULL,
    workdays    VARCHAR(32)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_att_schedule_template_code
    ON att_schedule_template (tenant_id, code);

CREATE TABLE att_schedule (
    id            VARCHAR(32)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    employee_id   VARCHAR(32)  NOT NULL,
    shift_id      VARCHAR(32)  NOT NULL,
    schedule_date DATE         NOT NULL,
    source        VARCHAR(16)  NOT NULL,
    template_id   VARCHAR(32),
    department_id VARCHAR(32),
    status        VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_att_schedule_employee_date
    ON att_schedule (tenant_id, employee_id, schedule_date);
CREATE INDEX idx_att_schedule_date ON att_schedule (tenant_id, schedule_date);

CREATE TABLE att_clock_record (
    id               VARCHAR(32)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    employee_id      VARCHAR(32)  NOT NULL,
    work_date        DATE         NOT NULL,
    clock_type       VARCHAR(8)   NOT NULL,
    clock_time       TIMESTAMP    NOT NULL,
    source           VARCHAR(16)  NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    late_minutes     INT          NOT NULL,
    early_minutes    INT          NOT NULL,
    ip               VARCHAR(64),
    wifi_ssid        VARCHAR(64),
    latitude         DECIMAL(10, 6),
    longitude        DECIMAL(10, 6),
    device           VARCHAR(128),
    idempotency_key  VARCHAR(64),
    remark           VARCHAR(255),
    created_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_att_clock_idempotency
    ON att_clock_record (tenant_id, idempotency_key);
CREATE INDEX idx_att_clock_employee_date
    ON att_clock_record (tenant_id, employee_id, work_date);

CREATE TABLE att_leave_type (
    id                VARCHAR(32)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    code              VARCHAR(32)  NOT NULL,
    name              VARCHAR(64)  NOT NULL,
    paid              BOOLEAN      NOT NULL,
    annual_quota      DECIMAL(6, 2) NOT NULL,
    unit              VARCHAR(8)   NOT NULL,
    requires_balance  BOOLEAN      NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    created_at        TIMESTAMP    NOT NULL,
    updated_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_att_leave_type_code ON att_leave_type (tenant_id, code);

CREATE TABLE att_leave_balance (
    tenant_id     VARCHAR(32)   NOT NULL,
    employee_id   VARCHAR(32)   NOT NULL,
    leave_type_id VARCHAR(32)   NOT NULL,
    leave_year    INT           NOT NULL,
    granted_days  DECIMAL(6, 2) NOT NULL,
    used_days     DECIMAL(6, 2) NOT NULL,
    created_at    TIMESTAMP     NOT NULL,
    updated_at    TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, employee_id, leave_type_id, leave_year)
);

CREATE TABLE att_leave_request (
    id                   VARCHAR(32)   PRIMARY KEY,
    tenant_id            VARCHAR(32)   NOT NULL,
    employee_id          VARCHAR(32)   NOT NULL,
    leave_type_id        VARCHAR(32)   NOT NULL,
    start_date           DATE          NOT NULL,
    end_date             DATE          NOT NULL,
    days                 DECIMAL(6, 2) NOT NULL,
    reason               VARCHAR(500),
    status               VARCHAR(16)   NOT NULL,
    approver_employee_id VARCHAR(32),
    approver_iam_user_id VARCHAR(32),
    approver_name        VARCHAR(64),
    approver_source      VARCHAR(16),
    approved_at          TIMESTAMP,
    comment              VARCHAR(500),
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NOT NULL
);

CREATE INDEX idx_att_leave_employee_date
    ON att_leave_request (tenant_id, employee_id, start_date);
CREATE INDEX idx_att_leave_status ON att_leave_request (tenant_id, status);

CREATE TABLE att_overtime_request (
    id                   VARCHAR(32)   PRIMARY KEY,
    tenant_id            VARCHAR(32)   NOT NULL,
    employee_id          VARCHAR(32)   NOT NULL,
    overtime_date        DATE          NOT NULL,
    start_time           TIME          NOT NULL,
    end_time             TIME          NOT NULL,
    hours                DECIMAL(6, 2) NOT NULL,
    overtime_type        VARCHAR(16)   NOT NULL,
    reason               VARCHAR(500),
    status               VARCHAR(16)   NOT NULL,
    comp_time_days       DECIMAL(6, 2) NOT NULL,
    approver_employee_id VARCHAR(32),
    approver_iam_user_id VARCHAR(32),
    approver_name        VARCHAR(64),
    approver_source      VARCHAR(16),
    approved_at          TIMESTAMP,
    comment              VARCHAR(500),
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NOT NULL
);

CREATE INDEX idx_att_overtime_employee_date
    ON att_overtime_request (tenant_id, employee_id, overtime_date);

CREATE TABLE att_exception (
    id            VARCHAR(32)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    employee_id   VARCHAR(32)  NOT NULL,
    work_date     DATE         NOT NULL,
    exception_type VARCHAR(16) NOT NULL,
    detail        VARCHAR(255),
    status        VARCHAR(16)  NOT NULL,
    appeal_reason VARCHAR(500),
    appealed_at   TIMESTAMP,
    resolved_by   VARCHAR(64),
    resolved_at   TIMESTAMP,
    resolution    VARCHAR(500),
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_att_exception_key
    ON att_exception (tenant_id, employee_id, work_date, exception_type);
CREATE INDEX idx_att_exception_status ON att_exception (tenant_id, status);

CREATE TABLE att_month_summary (
    tenant_id      VARCHAR(32)   NOT NULL,
    employee_id    VARCHAR(32)   NOT NULL,
    summary_month  VARCHAR(7)    NOT NULL,
    work_days      INT           NOT NULL,
    present_days   INT           NOT NULL,
    late_count     INT           NOT NULL,
    early_count    INT           NOT NULL,
    absent_days    DECIMAL(6, 2) NOT NULL,
    leave_days     DECIMAL(6, 2) NOT NULL,
    overtime_hours DECIMAL(8, 2) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    closed_at      TIMESTAMP,
    closed_by      VARCHAR(64),
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, employee_id, summary_month)
);

CREATE TABLE att_month_close (
    tenant_id      VARCHAR(32) NOT NULL,
    summary_month  VARCHAR(7)  NOT NULL,
    status         VARCHAR(16) NOT NULL,
    employee_count INT         NOT NULL,
    closed_at      TIMESTAMP   NOT NULL,
    closed_by      VARCHAR(64),
    created_at     TIMESTAMP   NOT NULL,
    updated_at     TIMESTAMP   NOT NULL,
    PRIMARY KEY (tenant_id, summary_month)
);
