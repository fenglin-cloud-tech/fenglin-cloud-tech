-- 教育收费与退费（FIN-V02）：收费项目、账单与明细、缴费流水、减免、退费、票据与出账批次。
-- MVP 与 EDU 同库部署（表前缀 fin_edu_ 隔离）；金额 numeric(20,4)，尾差落在账单最后一行。

CREATE TABLE fin_edu_fee_item (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    item_code         VARCHAR(32)   NOT NULL,
    name              VARCHAR(128)  NOT NULL,
    fee_type          VARCHAR(24)   NOT NULL,
    school_year       VARCHAR(9),
    term              VARCHAR(16)   NOT NULL,
    level             VARCHAR(24)   NOT NULL,
    major_code        VARCHAR(32)   NOT NULL,
    amount            DECIMAL(20,4) NOT NULL,
    currency          VARCHAR(3)    NOT NULL,
    tax_code          VARCHAR(32),
    invoice_type      VARCHAR(24)   NOT NULL,
    reduction_allowed BOOLEAN       NOT NULL,
    refund_rule_code  VARCHAR(32),
    effective_from    DATE,
    effective_to      DATE,
    status            VARCHAR(16)   NOT NULL,
    version           INTEGER       NOT NULL,
    created_by        VARCHAR(64),
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

-- 空学期/空专业以空串落库，便于普通唯一索引表达「全专业适用」。
CREATE UNIQUE INDEX uk_fin_edu_fee_item
    ON fin_edu_fee_item (tenant_id, item_code, term, level, major_code);
CREATE INDEX idx_fin_edu_fee_item_query
    ON fin_edu_fee_item (tenant_id, term, fee_type, status);

CREATE TABLE fin_edu_bill (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    bill_no          VARCHAR(40)   NOT NULL,
    student_id       VARCHAR(40),
    student_no       VARCHAR(32),
    campus_id        VARCHAR(40)   NOT NULL,
    department_id    VARCHAR(40),
    major_code       VARCHAR(32),
    grade            VARCHAR(8),
    term             VARCHAR(16)   NOT NULL,
    bill_type        VARCHAR(16)   NOT NULL,
    total_amount     DECIMAL(20,4) NOT NULL,
    reduction_amount DECIMAL(20,4) NOT NULL,
    payable_amount   DECIMAL(20,4) NOT NULL,
    paid_amount      DECIMAL(20,4) NOT NULL,
    refunded_amount  DECIMAL(20,4) NOT NULL,
    status           VARCHAR(24)   NOT NULL,
    payment_status   VARCHAR(24)   NOT NULL,
    due_date         DATE          NOT NULL,
    issued_at        TIMESTAMP,
    batch_no         VARCHAR(32),
    source_type      VARCHAR(16),
    source_id        VARCHAR(40),
    applicant_ref    VARCHAR(40),
    ar_invoice_id    VARCHAR(40),
    ar_sync_status   VARCHAR(16),
    currency         VARCHAR(3)    NOT NULL,
    adjust_reason    VARCHAR(200),
    -- 同学期 TERM 账单唯一占位：非 CANCELLED 且 bill_type=TERM 时为 'Y'
    active_token     VARCHAR(8),
    version          INTEGER       NOT NULL,
    created_by       VARCHAR(64),
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_edu_bill_no ON fin_edu_bill (tenant_id, bill_no);
CREATE UNIQUE INDEX uk_fin_edu_bill_term
    ON fin_edu_bill (tenant_id, student_id, term, bill_type, active_token);
CREATE INDEX idx_fin_edu_bill_query
    ON fin_edu_bill (tenant_id, term, campus_id, payment_status);
CREATE INDEX idx_fin_edu_bill_student ON fin_edu_bill (tenant_id, student_id, term);
CREATE INDEX idx_fin_edu_bill_due ON fin_edu_bill (tenant_id, status, due_date);

CREATE TABLE fin_edu_bill_line (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    bill_id          VARCHAR(40)   NOT NULL,
    line_no          SMALLINT      NOT NULL,
    fee_item_id      VARCHAR(40)   NOT NULL,
    item_name        VARCHAR(128)  NOT NULL,
    fee_type         VARCHAR(24)   NOT NULL,
    quantity         DECIMAL(20,4) NOT NULL,
    unit_price       DECIMAL(20,6) NOT NULL,
    amount           DECIMAL(20,4) NOT NULL,
    reduction_amount DECIMAL(20,4) NOT NULL,
    payable_amount   DECIMAL(20,4) NOT NULL,
    refund_rule_code VARCHAR(32),
    remark           VARCHAR(200)
);

CREATE UNIQUE INDEX uk_fin_edu_bill_line ON fin_edu_bill_line (tenant_id, bill_id, line_no);
CREATE INDEX idx_fin_edu_bill_line_type ON fin_edu_bill_line (tenant_id, bill_id, fee_type);

CREATE TABLE fin_edu_payment (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    payment_no         VARCHAR(40)   NOT NULL,
    bill_id            VARCHAR(40)   NOT NULL,
    student_id         VARCHAR(40),
    student_no         VARCHAR(32),
    amount             DECIMAL(20,4) NOT NULL,
    currency           VARCHAR(3)    NOT NULL,
    channel            VARCHAR(24)   NOT NULL,
    channel_trade_no   VARCHAR(64),
    paid_at            TIMESTAMP,
    status             VARCHAR(16)   NOT NULL,
    batch_no           VARCHAR(32),
    fail_code          VARCHAR(32),
    fail_reason        VARCHAR(200),
    receipt_no         VARCHAR(64),
    receipt_status     VARCHAR(24)   NOT NULL,
    operator_id        VARCHAR(64),
    operator_name      VARCHAR(64),
    original_payment_id VARCHAR(40),
    version            INTEGER       NOT NULL,
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_edu_payment_no ON fin_edu_payment (tenant_id, payment_no);
CREATE UNIQUE INDEX uk_fin_edu_payment_trade
    ON fin_edu_payment (tenant_id, channel, channel_trade_no);
CREATE INDEX idx_fin_edu_payment_bill ON fin_edu_payment (tenant_id, bill_id, status);
CREATE INDEX idx_fin_edu_payment_batch ON fin_edu_payment (tenant_id, batch_no, status);

CREATE TABLE fin_edu_refund (
    id                     VARCHAR(40)   PRIMARY KEY,
    tenant_id              VARCHAR(32)   NOT NULL,
    refund_no              VARCHAR(40)   NOT NULL,
    bill_id                VARCHAR(40)   NOT NULL,
    student_id             VARCHAR(40),
    student_no             VARCHAR(32),
    term                   VARCHAR(16)   NOT NULL,
    refund_type            VARCHAR(24)   NOT NULL,
    calc_mode              VARCHAR(24)   NOT NULL,
    base_amount            DECIMAL(20,4) NOT NULL,
    consumed_hours         DECIMAL(8,2),
    total_hours            DECIMAL(8,2),
    refund_ratio           DECIMAL(6,4),
    refund_amount          DECIMAL(20,4) NOT NULL,
    deducted_amount        DECIMAL(20,4) NOT NULL,
    effective_date         DATE          NOT NULL,
    status                 VARCHAR(24)   NOT NULL,
    approval_chain         VARCHAR(4000),
    required_levels        INTEGER       NOT NULL,
    approved_levels        INTEGER       NOT NULL,
    original_payment_id    VARCHAR(40),
    payee_channel          VARCHAR(24),
    payee_account_encrypted VARCHAR(512),
    invoice_action         VARCHAR(16),
    invoice_no             VARCHAR(64),
    paid_at                TIMESTAMP,
    voucher_no             VARCHAR(64),
    remark                 VARCHAR(500),
    version                INTEGER       NOT NULL,
    created_by             VARCHAR(64),
    created_at             TIMESTAMP     NOT NULL,
    updated_at             TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_edu_refund_no ON fin_edu_refund (tenant_id, refund_no);
CREATE INDEX idx_fin_edu_refund_bill ON fin_edu_refund (tenant_id, bill_id, status);
CREATE INDEX idx_fin_edu_refund_status ON fin_edu_refund (tenant_id, status, effective_date);

CREATE TABLE fin_edu_reduction (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    reduction_no   VARCHAR(40)   NOT NULL,
    student_id     VARCHAR(40)   NOT NULL,
    student_no     VARCHAR(32),
    bill_id        VARCHAR(40),
    fee_item_id    VARCHAR(40),
    term           VARCHAR(16)   NOT NULL,
    reduction_type VARCHAR(24)   NOT NULL,
    amount         DECIMAL(20,4),
    ratio          DECIMAL(6,4),
    defer_to_date  DATE,
    status         VARCHAR(24)   NOT NULL,
    approval_chain VARCHAR(4000),
    evidence       VARCHAR(4000),
    remark         VARCHAR(500),
    version        INTEGER       NOT NULL,
    created_by     VARCHAR(64),
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_fin_edu_reduction_no ON fin_edu_reduction (tenant_id, reduction_no);
CREATE INDEX idx_fin_edu_reduction_student
    ON fin_edu_reduction (tenant_id, student_id, term, status);
CREATE INDEX idx_fin_edu_reduction_bill ON fin_edu_reduction (tenant_id, bill_id, status);

CREATE TABLE fin_edu_refund_log (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    refund_id     VARCHAR(40),
    reduction_id  VARCHAR(40),
    node          VARCHAR(24)  NOT NULL,
    action        VARCHAR(24)  NOT NULL,
    operator_id   VARCHAR(64),
    operator_name VARCHAR(64),
    comment       VARCHAR(500),
    payload       VARCHAR(4000),
    created_at    TIMESTAMP    NOT NULL
);

CREATE INDEX idx_fin_edu_refund_log_refund
    ON fin_edu_refund_log (tenant_id, refund_id, created_at);
CREATE INDEX idx_fin_edu_refund_log_reduction
    ON fin_edu_refund_log (tenant_id, reduction_id, created_at);

CREATE TABLE fin_edu_bill_batch (
    tenant_id    VARCHAR(32)   NOT NULL,
    batch_no     VARCHAR(32)   NOT NULL,
    term         VARCHAR(16)   NOT NULL,
    total        INTEGER       NOT NULL,
    succeeded    INTEGER       NOT NULL,
    skipped      INTEGER       NOT NULL,
    failed       INTEGER       NOT NULL,
    total_amount DECIMAL(20,4) NOT NULL,
    status       VARCHAR(24)   NOT NULL,
    failed_items VARCHAR(8000),
    elapsed_ms   BIGINT        NOT NULL,
    created_at   TIMESTAMP     NOT NULL,
    updated_at   TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, batch_no)
);

CREATE TABLE fin_edu_invoice (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    payment_id     VARCHAR(40)  NOT NULL,
    bill_id        VARCHAR(40)  NOT NULL,
    invoice_type   VARCHAR(24)  NOT NULL,
    invoice_no     VARCHAR(64),
    status         VARCHAR(24)  NOT NULL,
    title          VARCHAR(128),
    tax_no         VARCHAR(32),
    issued_at      TIMESTAMP,
    red_flushed_at TIMESTAMP,
    fail_reason    VARCHAR(300),
    created_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_fin_edu_invoice_payment ON fin_edu_invoice (tenant_id, payment_id);
CREATE INDEX idx_fin_edu_invoice_bill ON fin_edu_invoice (tenant_id, bill_id);
