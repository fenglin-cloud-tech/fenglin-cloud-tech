-- 丰麟云客户（FL-CRM-01）P1 扩展：订单与履约、会员与营销。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V101__crm_order_member_rls.sql 启用并强制行级安全。
-- 金额 DECIMAL(20,2)，数量/单价 DECIMAL(20,4)，积分 INT，折扣率 DECIMAL(8,4)。
-- 库存分配仅记录分配量与仓库，不跨域写入 SCM；发票仅保存 FIN 发票号与金额引用，不回写来源域。

-- ---------------------------------------------------------------- 订单与履约

CREATE TABLE crm_sales_order (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    order_no         VARCHAR(40)    NOT NULL,
    name             VARCHAR(160)   NOT NULL,
    source_type      VARCHAR(16)    NOT NULL,
    quote_id         VARCHAR(40),
    contract_id      VARCHAR(40),
    account_id       VARCHAR(40)    NOT NULL,
    account_name     VARCHAR(160)   NOT NULL,
    order_date       DATE,
    currency         VARCHAR(8)     NOT NULL,
    subtotal_amount  DECIMAL(20, 2) NOT NULL,
    discount_amount  DECIMAL(20, 2) NOT NULL,
    total_amount     DECIMAL(20, 2) NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    payment_status   VARCHAR(16)    NOT NULL,
    paid_amount      DECIMAL(20, 2) NOT NULL,
    invoiced_amount  DECIMAL(20, 2) NOT NULL,
    invoice_status   VARCHAR(24)    NOT NULL,
    confirmed_at     TIMESTAMP,
    confirmed_by     VARCHAR(64),
    allocated_at     TIMESTAMP,
    shipped_at       TIMESTAMP,
    received_at      TIMESTAMP,
    closed_at        TIMESTAMP,
    cancel_reason    VARCHAR(500),
    owner_id         VARCHAR(64),
    owner_name       VARCHAR(64),
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_sales_order_no ON crm_sales_order (tenant_id, order_no);
CREATE INDEX idx_crm_sales_order_status ON crm_sales_order (tenant_id, status);
CREATE INDEX idx_crm_sales_order_account ON crm_sales_order (tenant_id, account_id);
CREATE INDEX idx_crm_sales_order_contract ON crm_sales_order (tenant_id, contract_id);

CREATE TABLE crm_sales_order_line (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    order_id            VARCHAR(40)    NOT NULL,
    line_no             INT            NOT NULL,
    product_code        VARCHAR(40)    NOT NULL,
    product_name        VARCHAR(160)   NOT NULL,
    spec                VARCHAR(200),
    unit                VARCHAR(16)    NOT NULL,
    quantity            DECIMAL(20, 4) NOT NULL,
    list_price          DECIMAL(20, 4) NOT NULL,
    unit_price          DECIMAL(20, 4) NOT NULL,
    amount              DECIMAL(20, 2) NOT NULL,
    allocated_quantity  DECIMAL(20, 4) NOT NULL,
    warehouse_id        VARCHAR(40),
    warehouse_name      VARCHAR(160),
    shipped_quantity    DECIMAL(20, 4) NOT NULL,
    received_quantity   DECIMAL(20, 4) NOT NULL,
    returned_quantity   DECIMAL(20, 4) NOT NULL,
    remark              VARCHAR(500),
    created_at          TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_order_line ON crm_sales_order_line (tenant_id, order_id);

CREATE TABLE crm_order_shipment (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    shipment_no     VARCHAR(40)  NOT NULL,
    order_id        VARCHAR(40)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    warehouse_id    VARCHAR(40),
    warehouse_name  VARCHAR(160),
    carrier         VARCHAR(64),
    tracking_no     VARCHAR(64),
    shipped_at      TIMESTAMP,
    shipped_by      VARCHAR(64),
    received_at     TIMESTAMP,
    received_by     VARCHAR(64),
    receiver_name   VARCHAR(64),
    remark          VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_shipment_no ON crm_order_shipment (tenant_id, shipment_no);
CREATE INDEX idx_crm_shipment_order ON crm_order_shipment (tenant_id, order_id);

CREATE TABLE crm_order_shipment_line (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    shipment_id    VARCHAR(40)    NOT NULL,
    order_line_id  VARCHAR(40)    NOT NULL,
    quantity       DECIMAL(20, 4) NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_shipment_line ON crm_order_shipment_line (tenant_id, shipment_id);

CREATE TABLE crm_order_return (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    return_no   VARCHAR(40)    NOT NULL,
    order_id    VARCHAR(40)    NOT NULL,
    shipment_id VARCHAR(40),
    reason      VARCHAR(500)   NOT NULL,
    status      VARCHAR(16)    NOT NULL,
    quantity    DECIMAL(20, 4) NOT NULL,
    amount      DECIMAL(20, 2) NOT NULL,
    created_by  VARCHAR(64),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_return_no ON crm_order_return (tenant_id, return_no);
CREATE INDEX idx_crm_return_order ON crm_order_return (tenant_id, order_id);

CREATE TABLE crm_order_return_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    return_id     VARCHAR(40)    NOT NULL,
    order_line_id VARCHAR(40)    NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL,
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_return_line ON crm_order_return_line (tenant_id, return_id);

CREATE TABLE crm_order_payment (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    order_id    VARCHAR(40)    NOT NULL,
    payment_no  VARCHAR(40)    NOT NULL,
    amount      DECIMAL(20, 2) NOT NULL,
    paid_at     TIMESTAMP      NOT NULL,
    method      VARCHAR(24)    NOT NULL,
    remark      VARCHAR(500),
    created_by  VARCHAR(64),
    created_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_order_payment_no ON crm_order_payment (tenant_id, payment_no);
CREATE INDEX idx_crm_order_payment_order ON crm_order_payment (tenant_id, order_id);

CREATE TABLE crm_order_invoice (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    order_id      VARCHAR(40)    NOT NULL,
    invoice_no    VARCHAR(40)    NOT NULL,
    invoice_date  DATE,
    amount        DECIMAL(20, 2) NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    source_system VARCHAR(16)    NOT NULL,
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_order_invoice_no ON crm_order_invoice (tenant_id, invoice_no);
CREATE INDEX idx_crm_order_invoice_order ON crm_order_invoice (tenant_id, order_id);

-- ---------------------------------------------------------------- 会员与营销

CREATE TABLE crm_member_level (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    code          VARCHAR(16)    NOT NULL,
    name          VARCHAR(32)    NOT NULL,
    min_points    INT            NOT NULL,
    discount_rate DECIMAL(8, 4)  NOT NULL,
    sort_order    INT            NOT NULL,
    description   VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_member_level_code ON crm_member_level (tenant_id, code);

CREATE TABLE crm_member (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    member_no      VARCHAR(40)  NOT NULL,
    name           VARCHAR(64)  NOT NULL,
    mobile         VARCHAR(32),
    email          VARCHAR(128),
    gender         VARCHAR(16),
    birthday       DATE,
    account_id     VARCHAR(40),
    account_name   VARCHAR(160),
    level_code     VARCHAR(16)  NOT NULL,
    points_balance INT          NOT NULL,
    total_points   INT          NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    join_date      DATE,
    tags           VARCHAR(500),
    remark         VARCHAR(500),
    created_by     VARCHAR(64),
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_member_no ON crm_member (tenant_id, member_no);
CREATE INDEX idx_crm_member_level ON crm_member (tenant_id, level_code);
CREATE INDEX idx_crm_member_status ON crm_member (tenant_id, status);

CREATE TABLE crm_member_points_ledger (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    member_id     VARCHAR(40)  NOT NULL,
    change_type   VARCHAR(16)  NOT NULL,
    points        INT          NOT NULL,
    balance_after INT          NOT NULL,
    source        VARCHAR(32),
    business_no   VARCHAR(64),
    remark        VARCHAR(500),
    operator      VARCHAR(64),
    occurred_at   TIMESTAMP    NOT NULL,
    created_at    TIMESTAMP    NOT NULL
);

CREATE INDEX idx_crm_points_member ON crm_member_points_ledger (tenant_id, member_id, occurred_at);

CREATE TABLE crm_coupon (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    coupon_code   VARCHAR(40)    NOT NULL,
    name          VARCHAR(120)   NOT NULL,
    type          VARCHAR(16)    NOT NULL,
    face_value    DECIMAL(20, 2) NOT NULL,
    discount_rate DECIMAL(8, 4)  NOT NULL,
    min_amount    DECIMAL(20, 2) NOT NULL,
    member_id     VARCHAR(40),
    campaign_id   VARCHAR(40),
    status        VARCHAR(16)    NOT NULL,
    valid_from    DATE,
    valid_to      DATE,
    issued_at     TIMESTAMP,
    used_at       TIMESTAMP,
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_coupon_code ON crm_coupon (tenant_id, coupon_code);
CREATE INDEX idx_crm_coupon_member ON crm_coupon (tenant_id, member_id);
CREATE INDEX idx_crm_coupon_campaign ON crm_coupon (tenant_id, campaign_id);
CREATE INDEX idx_crm_coupon_status ON crm_coupon (tenant_id, status);

CREATE TABLE crm_member_segment (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    segment_no   VARCHAR(40)  NOT NULL,
    name         VARCHAR(120) NOT NULL,
    criteria     VARCHAR(1000),
    member_count INT          NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    created_by   VARCHAR(64),
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_segment_no ON crm_member_segment (tenant_id, segment_no);

CREATE TABLE crm_campaign (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    campaign_no  VARCHAR(40)    NOT NULL,
    name         VARCHAR(160)   NOT NULL,
    type         VARCHAR(24)    NOT NULL,
    channel      VARCHAR(32),
    segment_id   VARCHAR(40),
    status       VARCHAR(16)    NOT NULL,
    budget       DECIMAL(20, 2) NOT NULL,
    start_date   DATE,
    end_date     DATE,
    goal         INT,
    description  VARCHAR(1000),
    launched_at  TIMESTAMP,
    launched_by  VARCHAR(64),
    created_by   VARCHAR(64),
    created_at   TIMESTAMP      NOT NULL,
    updated_at   TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_campaign_no ON crm_campaign (tenant_id, campaign_no);
CREATE INDEX idx_crm_campaign_status ON crm_campaign (tenant_id, status);

CREATE TABLE crm_campaign_member (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    campaign_id VARCHAR(40)  NOT NULL,
    member_id   VARCHAR(40)  NOT NULL,
    member_no   VARCHAR(40)  NOT NULL,
    member_name VARCHAR(64)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    joined_at   TIMESTAMP    NOT NULL,
    remark      VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_campaign_member ON crm_campaign_member (tenant_id, campaign_id,
    member_id);

CREATE TABLE crm_campaign_metric (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    campaign_id  VARCHAR(40)    NOT NULL,
    metric_date  DATE           NOT NULL,
    impressions  INT            NOT NULL,
    clicks       INT            NOT NULL,
    leads        INT            NOT NULL,
    conversions  INT            NOT NULL,
    cost         DECIMAL(20, 2) NOT NULL,
    revenue      DECIMAL(20, 2) NOT NULL,
    created_at   TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_campaign_metric ON crm_campaign_metric (tenant_id, campaign_id, metric_date);

CREATE TABLE crm_marketing_event (
    id          VARCHAR(40)   PRIMARY KEY,
    tenant_id   VARCHAR(32)   NOT NULL,
    member_id   VARCHAR(40),
    campaign_id VARCHAR(40),
    event_type  VARCHAR(32)   NOT NULL,
    channel     VARCHAR(32),
    occurred_at TIMESTAMP     NOT NULL,
    payload     VARCHAR(1000),
    created_at  TIMESTAMP     NOT NULL
);

CREATE INDEX idx_crm_marketing_event_campaign ON crm_marketing_event (tenant_id, campaign_id,
    occurred_at);
CREATE INDEX idx_crm_marketing_event_member ON crm_marketing_event (tenant_id, member_id,
    occurred_at);
