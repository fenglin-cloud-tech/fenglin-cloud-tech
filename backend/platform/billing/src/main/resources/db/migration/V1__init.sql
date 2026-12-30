-- 订阅计费核心库（fl_billing）：套餐/订阅/计量/账单/收款/发票/账户/幂等。
-- 金额 DECIMAL(20,4)，数量 DECIMAL(20,6)；对外 JSON 用字符串。

CREATE TABLE product (
    product_code VARCHAR(32)  PRIMARY KEY,
    name         VARCHAR(128) NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    description  VARCHAR(500),
    created_at   TIMESTAMP    NOT NULL
);

CREATE TABLE plan (
    plan_code      VARCHAR(32)  PRIMARY KEY,
    product_code   VARCHAR(32)  NOT NULL,
    plan_name      VARCHAR(128) NOT NULL,
    edition        VARCHAR(16)  NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    latest_version INT          NOT NULL,
    description    VARCHAR(500),
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE TABLE plan_version (
    plan_code        VARCHAR(32)   NOT NULL,
    version          INT           NOT NULL,
    billing_cycle    VARCHAR(16)   NOT NULL,
    currency         VARCHAR(8)    NOT NULL,
    base_price       DECIMAL(20,4) NOT NULL,
    min_seats        INT           NOT NULL,
    max_seats        INT           NOT NULL,
    quota_json       VARCHAR(4000),
    entitlement_json VARCHAR(4000),
    effective_from   TIMESTAMP     NOT NULL,
    effective_to     TIMESTAMP,
    status           VARCHAR(16)   NOT NULL,
    checksum         VARCHAR(64),
    published_at     TIMESTAMP,
    created_at       TIMESTAMP     NOT NULL,
    PRIMARY KEY (plan_code, version)
);

CREATE TABLE plan_meter (
    plan_code     VARCHAR(32)   NOT NULL,
    version       INT           NOT NULL,
    meter_code    VARCHAR(32)   NOT NULL,
    included_qty  DECIMAL(20,6) NOT NULL,
    overage_price DECIMAL(20,4) NOT NULL,
    aggregation   VARCHAR(8)    NOT NULL,
    reset_period  VARCHAR(16)   NOT NULL,
    enforcement   VARCHAR(8)    NOT NULL,
    PRIMARY KEY (plan_code, version, meter_code)
);

CREATE TABLE plan_unit (
    plan_code     VARCHAR(32)   NOT NULL,
    version       INT           NOT NULL,
    unit_code     VARCHAR(32)   NOT NULL,
    included      BOOLEAN       NOT NULL,
    addon_price   DECIMAL(20,4) NOT NULL,
    default_seats INT,
    PRIMARY KEY (plan_code, version, unit_code)
);

CREATE TABLE plan_entitlement (
    plan_code       VARCHAR(32)  NOT NULL,
    version         INT          NOT NULL,
    entitlement_key VARCHAR(64)  NOT NULL,
    value_json      VARCHAR(1000),
    value_type      VARCHAR(16)  NOT NULL,
    PRIMARY KEY (plan_code, version, entitlement_key)
);

CREATE TABLE subscription (
    subscription_id      VARCHAR(40)  PRIMARY KEY,
    tenant_id            VARCHAR(32)  NOT NULL,
    product_code         VARCHAR(32)  NOT NULL,
    plan_code            VARCHAR(32)  NOT NULL,
    plan_version         INT          NOT NULL,
    status               VARCHAR(16)  NOT NULL,
    billing_cycle        VARCHAR(16)  NOT NULL,
    start_at             TIMESTAMP    NOT NULL,
    current_period_start TIMESTAMP    NOT NULL,
    current_period_end   TIMESTAMP    NOT NULL,
    trial_end_at         TIMESTAMP,
    cancel_at_period_end BOOLEAN      NOT NULL,
    seats                INT          NOT NULL,
    auto_renew           BOOLEAN      NOT NULL,
    source               VARCHAR(16)  NOT NULL,
    revision             INT          NOT NULL,
    created_at           TIMESTAMP    NOT NULL,
    updated_at           TIMESTAMP    NOT NULL
);

CREATE INDEX idx_subscription_tenant ON subscription (tenant_id, product_code, status);
CREATE INDEX idx_subscription_period ON subscription (status, current_period_end);

CREATE TABLE subscription_item (
    item_id        VARCHAR(40)   PRIMARY KEY,
    subscription_id VARCHAR(40)  NOT NULL,
    tenant_id      VARCHAR(32)   NOT NULL,
    item_type      VARCHAR(16)   NOT NULL,
    item_code      VARCHAR(32)   NOT NULL,
    quantity       DECIMAL(20,6) NOT NULL,
    unit_price     DECIMAL(20,4) NOT NULL,
    currency       VARCHAR(8)    NOT NULL,
    effective_from TIMESTAMP     NOT NULL,
    effective_to   TIMESTAMP,
    status         VARCHAR(16)   NOT NULL
);

CREATE INDEX idx_subscription_item ON subscription_item (subscription_id, item_type, status);

CREATE TABLE subscription_event (
    id              VARCHAR(40)  PRIMARY KEY,
    subscription_id VARCHAR(40)  NOT NULL,
    tenant_id       VARCHAR(32)  NOT NULL,
    event_type      VARCHAR(32)  NOT NULL,
    from_status     VARCHAR(16),
    to_status       VARCHAR(16),
    effective_at    TIMESTAMP    NOT NULL,
    payload_json    VARCHAR(4000),
    operator_id     VARCHAR(64),
    operator_name   VARCHAR(64),
    reason          VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_subscription_event ON subscription_event (subscription_id, created_at);

CREATE TABLE subscription_change (
    change_id      VARCHAR(40)  PRIMARY KEY,
    subscription_id VARCHAR(40) NOT NULL,
    tenant_id      VARCHAR(32)  NOT NULL,
    change_type    VARCHAR(16)  NOT NULL,
    target_json    VARCHAR(2000),
    effective_at   TIMESTAMP    NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    reason         VARCHAR(500),
    created_at     TIMESTAMP    NOT NULL,
    applied_at     TIMESTAMP
);

CREATE INDEX idx_subscription_change ON subscription_change (status, effective_at);

CREATE TABLE billing_account (
    tenant_id    VARCHAR(32)   PRIMARY KEY,
    billing_mode VARCHAR(16)   NOT NULL,
    credit_limit DECIMAL(20,4) NOT NULL,
    currency     VARCHAR(8)    NOT NULL,
    contact_name VARCHAR(64),
    contact_phone VARCHAR(32),
    contact_email VARCHAR(128),
    status       VARCHAR(16)   NOT NULL,
    created_at   TIMESTAMP     NOT NULL,
    updated_at   TIMESTAMP     NOT NULL
);

CREATE TABLE usage_meter (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    subscription_id VARCHAR(40),
    meter_code      VARCHAR(32)   NOT NULL,
    quantity        DECIMAL(20,6) NOT NULL,
    measured_at     TIMESTAMP     NOT NULL,
    period_start    TIMESTAMP     NOT NULL,
    source          VARCHAR(32)   NOT NULL,
    dedup_key       VARCHAR(128)  NOT NULL
);

CREATE UNIQUE INDEX uk_usage_dedup ON usage_meter (tenant_id, meter_code, dedup_key);
CREATE INDEX idx_usage_tenant_period ON usage_meter (tenant_id, period_start);

CREATE TABLE usage_rollup (
    tenant_id    VARCHAR(32)   NOT NULL,
    meter_code   VARCHAR(32)   NOT NULL,
    period_start TIMESTAMP     NOT NULL,
    quantity     DECIMAL(20,6) NOT NULL,
    included_qty DECIMAL(20,6) NOT NULL,
    overage_qty  DECIMAL(20,6) NOT NULL,
    status       VARCHAR(16)   NOT NULL,
    closed_at    TIMESTAMP,
    updated_at   TIMESTAMP     NOT NULL,
    PRIMARY KEY (tenant_id, meter_code, period_start)
);

CREATE TABLE bill (
    bill_id          VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    subscription_id  VARCHAR(40)   NOT NULL,
    bill_no          VARCHAR(64)   NOT NULL,
    period_start     TIMESTAMP     NOT NULL,
    period_end       TIMESTAMP     NOT NULL,
    currency         VARCHAR(8)    NOT NULL,
    subtotal         DECIMAL(20,4) NOT NULL,
    discount         DECIMAL(20,4) NOT NULL,
    tax_rate         DECIMAL(10,6) NOT NULL,
    tax_amount       DECIMAL(20,4) NOT NULL,
    total_amount     DECIMAL(20,4) NOT NULL,
    paid_amount      DECIMAL(20,4) NOT NULL,
    status           VARCHAR(16)   NOT NULL,
    due_date         TIMESTAMP,
    issued_at        TIMESTAMP,
    paid_at          TIMESTAMP,
    usage_incomplete BOOLEAN       NOT NULL,
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_bill_period ON bill (tenant_id, subscription_id, period_start, period_end);
CREATE UNIQUE INDEX uk_bill_no ON bill (bill_no);
CREATE INDEX idx_bill_tenant ON bill (tenant_id, status);

CREATE TABLE bill_line (
    line_id     VARCHAR(40)   PRIMARY KEY,
    bill_id     VARCHAR(40)   NOT NULL,
    line_type   VARCHAR(16)   NOT NULL,
    item_code   VARCHAR(64),
    description VARCHAR(255)  NOT NULL,
    quantity    DECIMAL(20,6) NOT NULL,
    unit_price  DECIMAL(20,4) NOT NULL,
    amount      DECIMAL(20,4) NOT NULL,
    tax_rate    DECIMAL(10,6) NOT NULL,
    tax_amount  DECIMAL(20,4) NOT NULL,
    sort_order  INT           NOT NULL
);

CREATE INDEX idx_bill_line ON bill_line (bill_id, sort_order);

CREATE TABLE payment_record (
    payment_id      VARCHAR(40)   PRIMARY KEY,
    bill_id         VARCHAR(40)   NOT NULL,
    tenant_id       VARCHAR(32)   NOT NULL,
    amount          DECIMAL(20,4) NOT NULL,
    currency        VARCHAR(8)    NOT NULL,
    method          VARCHAR(16)   NOT NULL,
    reference_no    VARCHAR(64)   NOT NULL,
    paid_at         TIMESTAMP     NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    idempotency_key VARCHAR(64),
    attachment_ref  VARCHAR(255),
    remark          VARCHAR(500),
    created_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_payment_ref ON payment_record (tenant_id, reference_no);

CREATE TABLE billing_invoice (
    invoice_id   VARCHAR(40)   PRIMARY KEY,
    tenant_id    VARCHAR(32)   NOT NULL,
    bill_id      VARCHAR(40)   NOT NULL,
    invoice_no   VARCHAR(64),
    invoice_type VARCHAR(16)   NOT NULL,
    title        VARCHAR(200)  NOT NULL,
    tax_no       VARCHAR(64),
    amount       DECIMAL(20,4) NOT NULL,
    tax_amount   DECIMAL(20,4) NOT NULL,
    total_amount DECIMAL(20,4) NOT NULL,
    status       VARCHAR(16)   NOT NULL,
    applied_at   TIMESTAMP     NOT NULL,
    issued_at    TIMESTAMP,
    sent_at      TIMESTAMP,
    file_ref     VARCHAR(255),
    remark       VARCHAR(500)
);

CREATE UNIQUE INDEX uk_invoice_no ON billing_invoice (tenant_id, invoice_no);
CREATE INDEX idx_invoice_bill ON billing_invoice (bill_id, status);

CREATE TABLE billing_idempotency (
    scope           VARCHAR(64)  NOT NULL,
    idempotency_key VARCHAR(64)  NOT NULL,
    request_hash    VARCHAR(64)  NOT NULL,
    response_json   VARCHAR(8000),
    created_at      TIMESTAMP    NOT NULL,
    PRIMARY KEY (scope, idempotency_key)
);

CREATE TABLE billing_sequence (
    seq_name  VARCHAR(32) PRIMARY KEY,
    seq_value BIGINT      NOT NULL
);
