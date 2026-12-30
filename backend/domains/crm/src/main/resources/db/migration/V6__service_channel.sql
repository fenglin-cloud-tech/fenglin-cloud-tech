-- 丰麟云客户（FL-CRM-01）P2 批次二扩展：售后服务与工单（CRM-05）、渠道与经销（CRM-06）。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V102__crm_service_channel_rls.sql 启用并强制行级安全。
-- 金额 DECIMAL(20,2)，数量/单价 DECIMAL(20,4)，折扣率/返利率 DECIMAL(8,4)。
-- 备件领用只登记来源 SCM 的库存引用（stock_ref 指向 scm_stock），本域不写入 SCM 任何表；
-- 渠道订单为独立单据，可选关联本域销售订单 crm_order_id，不复制销售订单行。

-- ---------------------------------------------------------------- 售后服务：工程师

CREATE TABLE crm_service_engineer (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    engineer_no  VARCHAR(40)  NOT NULL,
    name         VARCHAR(64)  NOT NULL,
    phone        VARCHAR(32),
    email        VARCHAR(128),
    skill_tags   VARCHAR(500),
    region       VARCHAR(64),
    level        VARCHAR(16)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    open_requests INT         NOT NULL,
    created_by   VARCHAR(64),
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_service_engineer_no ON crm_service_engineer (tenant_id, engineer_no);
CREATE INDEX idx_crm_service_engineer_status ON crm_service_engineer (tenant_id, status);

-- ---------------------------------------------------------------- 售后服务：服务合同与保养计划

CREATE TABLE crm_service_contract (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    contract_no       VARCHAR(40)    NOT NULL,
    name              VARCHAR(160)   NOT NULL,
    account_id        VARCHAR(40)    NOT NULL,
    account_name      VARCHAR(160)   NOT NULL,
    sales_contract_id VARCHAR(40),
    service_level     VARCHAR(16)    NOT NULL,
    start_date        DATE,
    end_date          DATE,
    amount            DECIMAL(20, 2) NOT NULL,
    currency          VARCHAR(8)     NOT NULL,
    response_minutes  INT            NOT NULL,
    resolve_minutes   INT            NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    signed_at         TIMESTAMP,
    owner_id          VARCHAR(64),
    owner_name        VARCHAR(64),
    remark            VARCHAR(500),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_service_contract_no ON crm_service_contract (tenant_id, contract_no);
CREATE INDEX idx_crm_service_contract_account ON crm_service_contract (tenant_id, account_id);
CREATE INDEX idx_crm_service_contract_status ON crm_service_contract (tenant_id, status);

CREATE TABLE crm_service_maintenance_plan (
    id                  VARCHAR(40)  PRIMARY KEY,
    tenant_id           VARCHAR(32)  NOT NULL,
    plan_no             VARCHAR(40)  NOT NULL,
    name                VARCHAR(160) NOT NULL,
    service_contract_id VARCHAR(40)  NOT NULL,
    account_id          VARCHAR(40)  NOT NULL,
    account_name        VARCHAR(160) NOT NULL,
    equipment_name      VARCHAR(160) NOT NULL,
    equipment_code      VARCHAR(64),
    cycle_type          VARCHAR(16)  NOT NULL,
    cycle_days          INT          NOT NULL,
    last_service_date   DATE,
    next_service_date   DATE,
    status              VARCHAR(16)  NOT NULL,
    owner_id            VARCHAR(64),
    owner_name          VARCHAR(64),
    remark              VARCHAR(500),
    created_by          VARCHAR(64),
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_service_plan_no ON crm_service_maintenance_plan (tenant_id, plan_no);
CREATE INDEX idx_crm_service_plan_contract ON crm_service_maintenance_plan (tenant_id,
    service_contract_id);
CREATE INDEX idx_crm_service_plan_next ON crm_service_maintenance_plan (tenant_id,
    next_service_date);

-- ---------------------------------------------------------------- 售后服务：服务请求（工单）

CREATE TABLE crm_service_request (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    request_no          VARCHAR(40)    NOT NULL,
    title               VARCHAR(160)   NOT NULL,
    description         VARCHAR(1000),
    account_id          VARCHAR(40)    NOT NULL,
    account_name        VARCHAR(160)   NOT NULL,
    contact_name        VARCHAR(64),
    contact_phone       VARCHAR(32),
    service_type        VARCHAR(16)    NOT NULL,
    priority            VARCHAR(16)    NOT NULL,
    status              VARCHAR(16)    NOT NULL,
    service_contract_id VARCHAR(40),
    maintenance_plan_id VARCHAR(40),
    engineer_id         VARCHAR(40),
    engineer_name       VARCHAR(64),
    reported_at         TIMESTAMP      NOT NULL,
    assigned_at         TIMESTAMP,
    started_at          TIMESTAMP,
    completed_at        TIMESTAMP,
    follow_up_at        TIMESTAMP,
    closed_at           TIMESTAMP,
    response_minutes    INT            NOT NULL,
    resolve_minutes     INT            NOT NULL,
    response_due_at     TIMESTAMP      NOT NULL,
    resolve_due_at      TIMESTAMP      NOT NULL,
    response_breached   BOOLEAN        NOT NULL,
    resolve_breached    BOOLEAN        NOT NULL,
    escalation_level    INT            NOT NULL,
    escalated_at        TIMESTAMP,
    satisfaction_score  INT,
    satisfaction_comment VARCHAR(500),
    completion_summary  VARCHAR(1000),
    close_remark        VARCHAR(500),
    cancel_reason       VARCHAR(500),
    created_by          VARCHAR(64),
    created_at          TIMESTAMP      NOT NULL,
    updated_at          TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_service_request_no ON crm_service_request (tenant_id, request_no);
CREATE INDEX idx_crm_service_request_status ON crm_service_request (tenant_id, status);
CREATE INDEX idx_crm_service_request_account ON crm_service_request (tenant_id, account_id);
CREATE INDEX idx_crm_service_request_engineer ON crm_service_request (tenant_id, engineer_id);
CREATE INDEX idx_crm_service_request_due ON crm_service_request (tenant_id, resolve_due_at);

CREATE TABLE crm_service_request_log (
    id          VARCHAR(40)   PRIMARY KEY,
    tenant_id   VARCHAR(32)   NOT NULL,
    request_id  VARCHAR(40)   NOT NULL,
    action      VARCHAR(32)   NOT NULL,
    detail      VARCHAR(1000),
    operator    VARCHAR(64),
    occurred_at TIMESTAMP     NOT NULL,
    created_at  TIMESTAMP     NOT NULL
);

CREATE INDEX idx_crm_service_log_request ON crm_service_request_log (tenant_id, request_id,
    occurred_at);

CREATE TABLE crm_service_part_usage (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    request_id    VARCHAR(40)    NOT NULL,
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(160)   NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    unit          VARCHAR(16)    NOT NULL,
    warehouse_id  VARCHAR(40),
    stock_ref     VARCHAR(64),
    unit_price    DECIMAL(20, 4) NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    issued_at     TIMESTAMP,
    remark        VARCHAR(500),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_service_part_request ON crm_service_part_usage (tenant_id, request_id);
CREATE INDEX idx_crm_service_part_material ON crm_service_part_usage (tenant_id, material_code);

CREATE TABLE crm_service_follow_up (
    id                 VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    request_id         VARCHAR(40)  NOT NULL,
    method             VARCHAR(16)  NOT NULL,
    contacted_name     VARCHAR(64),
    result             VARCHAR(500),
    satisfaction_score INT          NOT NULL,
    comment            VARCHAR(500),
    followed_at        TIMESTAMP    NOT NULL,
    operator           VARCHAR(64),
    created_at         TIMESTAMP    NOT NULL
);

CREATE INDEX idx_crm_service_follow_request ON crm_service_follow_up (tenant_id, request_id);

-- ---------------------------------------------------------------- 渠道与经销：经销商与等级

CREATE TABLE crm_channel_dealer (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    dealer_no        VARCHAR(40)    NOT NULL,
    name             VARCHAR(160)   NOT NULL,
    short_name       VARCHAR(80),
    level            VARCHAR(16)    NOT NULL,
    region           VARCHAR(64),
    contact_name     VARCHAR(64),
    phone            VARCHAR(32),
    email            VARCHAR(128),
    tax_no           VARCHAR(64),
    address          VARCHAR(500),
    qualification_no VARCHAR(64),
    credit_limit     DECIMAL(20, 2) NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    approved_by      VARCHAR(64),
    approved_at      TIMESTAMP,
    reject_reason    VARCHAR(500),
    owner_id         VARCHAR(64),
    owner_name       VARCHAR(64),
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_channel_dealer_no ON crm_channel_dealer (tenant_id, dealer_no);
CREATE INDEX idx_crm_channel_dealer_status ON crm_channel_dealer (tenant_id, status);
CREATE INDEX idx_crm_channel_dealer_level ON crm_channel_dealer (tenant_id, level);

-- ---------------------------------------------------------------- 渠道与经销：政策与价格

CREATE TABLE crm_channel_policy (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    policy_no        VARCHAR(40)    NOT NULL,
    name             VARCHAR(160)   NOT NULL,
    dealer_level     VARCHAR(16)    NOT NULL,
    product_category VARCHAR(64),
    discount_rate    DECIMAL(8, 4)  NOT NULL,
    min_amount       DECIMAL(20, 2) NOT NULL,
    start_date       DATE,
    end_date         DATE,
    status           VARCHAR(16)    NOT NULL,
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_channel_policy_no ON crm_channel_policy (tenant_id, policy_no);
CREATE INDEX idx_crm_channel_policy_status ON crm_channel_policy (tenant_id, status);

CREATE TABLE crm_channel_policy_price (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    policy_id    VARCHAR(40)    NOT NULL,
    product_code VARCHAR(40)    NOT NULL,
    product_name VARCHAR(160)   NOT NULL,
    list_price   DECIMAL(20, 4) NOT NULL,
    channel_price DECIMAL(20, 4) NOT NULL,
    min_price    DECIMAL(20, 4) NOT NULL,
    remark       VARCHAR(500),
    created_at   TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_channel_price_policy ON crm_channel_policy_price (tenant_id, policy_id);

-- ---------------------------------------------------------------- 渠道与经销：返利规则与结算

CREATE TABLE crm_channel_rebate_rule (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    rule_no      VARCHAR(40)    NOT NULL,
    name         VARCHAR(160)   NOT NULL,
    dealer_level VARCHAR(16)    NOT NULL,
    basis        VARCHAR(16)    NOT NULL,
    rebate_rate  DECIMAL(8, 4)  NOT NULL,
    min_amount   DECIMAL(20, 2) NOT NULL,
    period_type  VARCHAR(16)    NOT NULL,
    start_date   DATE,
    end_date     DATE,
    status       VARCHAR(16)    NOT NULL,
    remark       VARCHAR(500),
    created_by   VARCHAR(64),
    created_at   TIMESTAMP      NOT NULL,
    updated_at   TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_channel_rebate_rule_no ON crm_channel_rebate_rule (tenant_id, rule_no);
CREATE INDEX idx_crm_channel_rebate_rule_status ON crm_channel_rebate_rule (tenant_id, status);

CREATE TABLE crm_channel_rebate_settlement (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    settlement_no VARCHAR(40)    NOT NULL,
    dealer_id     VARCHAR(40)    NOT NULL,
    dealer_name   VARCHAR(160)   NOT NULL,
    rule_id       VARCHAR(40)    NOT NULL,
    rule_name     VARCHAR(160)   NOT NULL,
    period        VARCHAR(32)    NOT NULL,
    period_start  DATE           NOT NULL,
    period_end    DATE           NOT NULL,
    order_amount  DECIMAL(20, 2) NOT NULL,
    rebate_rate   DECIMAL(8, 4)  NOT NULL,
    rebate_amount DECIMAL(20, 2) NOT NULL,
    currency      VARCHAR(8)     NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    settled_at    TIMESTAMP,
    settled_by    VARCHAR(64),
    remark        VARCHAR(500),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_channel_settlement_no ON crm_channel_rebate_settlement (tenant_id,
    settlement_no);
CREATE INDEX idx_crm_channel_settlement_dealer ON crm_channel_rebate_settlement (tenant_id,
    dealer_id);
CREATE INDEX idx_crm_channel_settlement_status ON crm_channel_rebate_settlement (tenant_id,
    status);

-- ---------------------------------------------------------------- 渠道与经销：渠道订单与库存上报

CREATE TABLE crm_channel_order (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    channel_order_no  VARCHAR(40)    NOT NULL,
    dealer_id         VARCHAR(40)    NOT NULL,
    dealer_name       VARCHAR(160)   NOT NULL,
    order_date        DATE,
    currency          VARCHAR(8)     NOT NULL,
    total_amount      DECIMAL(20, 2) NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    crm_order_id      VARCHAR(40),
    product_summary   VARCHAR(500),
    owner_id          VARCHAR(64),
    owner_name        VARCHAR(64),
    remark            VARCHAR(500),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_channel_order_no ON crm_channel_order (tenant_id, channel_order_no);
CREATE INDEX idx_crm_channel_order_dealer ON crm_channel_order (tenant_id, dealer_id);
CREATE INDEX idx_crm_channel_order_status ON crm_channel_order (tenant_id, status);

CREATE TABLE crm_channel_inventory_report (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    report_no           VARCHAR(40)    NOT NULL,
    dealer_id           VARCHAR(40)    NOT NULL,
    dealer_name         VARCHAR(160)   NOT NULL,
    report_date         DATE           NOT NULL,
    product_code        VARCHAR(40)    NOT NULL,
    product_name        VARCHAR(160)   NOT NULL,
    quantity_on_hand    DECIMAL(20, 4) NOT NULL,
    quantity_in_transit DECIMAL(20, 4) NOT NULL,
    quantity_sold       DECIMAL(20, 4) NOT NULL,
    warehouse_name      VARCHAR(160),
    remark              VARCHAR(500),
    created_at          TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_channel_inventory_dealer ON crm_channel_inventory_report (tenant_id,
    dealer_id, report_date);
CREATE INDEX idx_crm_channel_inventory_product ON crm_channel_inventory_report (tenant_id,
    product_code);
