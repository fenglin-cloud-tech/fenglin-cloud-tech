-- 号源、挂号与挂号日志（CLN-V02a）。
-- 号源余量 = capacity - booked_count - held_count，扣减必须走带条件的原子 UPDATE 防超卖。

CREATE TABLE cln_schedule_slot (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    campus_id       VARCHAR(40)   NOT NULL,
    department_id   VARCHAR(40)   NOT NULL,
    doctor_id       VARCHAR(40)   NOT NULL,
    doctor_name     VARCHAR(64)   NOT NULL,
    slot_date       DATE          NOT NULL,
    period          VARCHAR(16)   NOT NULL,
    start_time      VARCHAR(8)    NOT NULL,
    end_time        VARCHAR(8)    NOT NULL,
    reg_type        VARCHAR(16)   NOT NULL,
    fee_amount      DECIMAL(20,4) NOT NULL,
    capacity        INTEGER       NOT NULL,
    booked_count    INTEGER       NOT NULL,
    held_count      INTEGER       NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    version         INTEGER       NOT NULL,
    created_by      VARCHAR(64),
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_cln_schedule_slot
    ON cln_schedule_slot (tenant_id, campus_id, department_id, doctor_id, slot_date, period, reg_type);
CREATE INDEX idx_cln_schedule_slot_query
    ON cln_schedule_slot (tenant_id, slot_date, department_id, status);

CREATE TABLE cln_registration (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    registration_no  VARCHAR(40)   NOT NULL,
    patient_id       VARCHAR(40)   NOT NULL,
    slot_id          VARCHAR(40)   NOT NULL,
    campus_id        VARCHAR(40)   NOT NULL,
    department_id    VARCHAR(40)   NOT NULL,
    doctor_id        VARCHAR(40)   NOT NULL,
    visit_date       DATE          NOT NULL,
    period           VARCHAR(16)   NOT NULL,
    reg_type         VARCHAR(16)   NOT NULL,
    channel          VARCHAR(16)   NOT NULL,
    queue_no         VARCHAR(16),
    fee_amount       DECIMAL(20,4) NOT NULL,
    charge_id        VARCHAR(40),
    insurance_type   VARCHAR(24)   NOT NULL,
    status           VARCHAR(24)   NOT NULL,
    payment_status   VARCHAR(24)   NOT NULL,
    hold_expires_at  TIMESTAMP,
    cancel_reason    VARCHAR(200),
    cancelled_at     TIMESTAMP,
    cancelled_by     VARCHAR(64),
    remark           VARCHAR(200),
    -- 有效挂号占位：非 CANCELLED/NO_SHOW 时为 'Y'，释放后为 NULL（唯一索引忽略 NULL）
    active_token     VARCHAR(8),
    version          INTEGER       NOT NULL,
    created_by       VARCHAR(64),
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_cln_registration_no ON cln_registration (tenant_id, registration_no);
-- 防重复挂号：同患者同号源只允许一条有效挂号。
CREATE UNIQUE INDEX uk_cln_registration_active
    ON cln_registration (tenant_id, slot_id, patient_id, active_token);
CREATE INDEX idx_cln_registration_patient
    ON cln_registration (tenant_id, patient_id, visit_date);
CREATE INDEX idx_cln_registration_status
    ON cln_registration (tenant_id, visit_date, status);

CREATE TABLE cln_registration_log (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    registration_id VARCHAR(40)  NOT NULL,
    action          VARCHAR(24)  NOT NULL,
    from_status     VARCHAR(24),
    to_status       VARCHAR(24),
    operator_id     VARCHAR(64),
    operator_name   VARCHAR(64),
    reason          VARCHAR(200),
    created_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_cln_registration_log_reg
    ON cln_registration_log (tenant_id, registration_id, created_at);
