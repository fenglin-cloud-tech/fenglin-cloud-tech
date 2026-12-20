-- 丰麟云客户（FL-CRM-01）零售 P0 扩展：门店与收银台、班次与交班、POS 收银、
-- 促销价格引擎、全渠道订单、门店库存与渠道库存对账。
-- 对应行业矩阵缺口 retail-chain G-01/G-02/G-03（CRM-V01/V02/V03）。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V103__crm_retail_rls.sql 启用并强制行级安全。
-- 金额 DECIMAL(20,2)，数量/单价/折扣率 DECIMAL(20,4) 或 DECIMAL(8,4)。
-- 本域只维护门店可售库存快照，不写入 SCM 库存台账；全渠道外部单据以 channel_code + external_order_no 幂等。

-- ---------------------------------------------------------------- 门店与收银台

CREATE TABLE crm_retail_store (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    store_no      VARCHAR(40)  NOT NULL,
    name          VARCHAR(160) NOT NULL,
    region        VARCHAR(64),
    address       VARCHAR(300),
    contact_name  VARCHAR(64),
    contact_phone VARCHAR(32),
    status        VARCHAR(16)  NOT NULL,
    remark        VARCHAR(500),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_retail_store_no ON crm_retail_store (tenant_id, store_no);
CREATE INDEX idx_crm_retail_store_status ON crm_retail_store (tenant_id, status);

CREATE TABLE crm_retail_register (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    store_id    VARCHAR(40)  NOT NULL,
    register_no VARCHAR(40)  NOT NULL,
    name        VARCHAR(80)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    remark      VARCHAR(500),
    created_by  VARCHAR(64),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_retail_register_no
    ON crm_retail_register (tenant_id, store_id, register_no);
CREATE INDEX idx_crm_retail_register_store ON crm_retail_register (tenant_id, store_id);

-- ---------------------------------------------------------------- 班次与交班

CREATE TABLE crm_pos_shift (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    shift_no          VARCHAR(40)    NOT NULL,
    store_id          VARCHAR(40)    NOT NULL,
    store_name        VARCHAR(160)   NOT NULL,
    register_id       VARCHAR(40)    NOT NULL,
    register_no       VARCHAR(40)    NOT NULL,
    cashier_id        VARCHAR(64),
    cashier_name      VARCHAR(64),
    status            VARCHAR(16)    NOT NULL,
    opening_cash      DECIMAL(20, 2) NOT NULL,
    cash_sales        DECIMAL(20, 2) NOT NULL,
    cash_refunds      DECIMAL(20, 2) NOT NULL,
    expected_cash     DECIMAL(20, 2) NOT NULL,
    counted_cash      DECIMAL(20, 2),
    difference_amount DECIMAL(20, 2),
    order_count       INT            NOT NULL,
    opened_at         TIMESTAMP      NOT NULL,
    closed_at         TIMESTAMP,
    closed_by         VARCHAR(64),
    remark            VARCHAR(500),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_pos_shift_no ON crm_pos_shift (tenant_id, shift_no);
CREATE INDEX idx_crm_pos_shift_store ON crm_pos_shift (tenant_id, store_id, status);
CREATE INDEX idx_crm_pos_shift_register ON crm_pos_shift (tenant_id, register_id, status);

-- ---------------------------------------------------------------- POS 订单与明细

CREATE TABLE crm_pos_order (
    id                        VARCHAR(40)    PRIMARY KEY,
    tenant_id                 VARCHAR(32)    NOT NULL,
    order_no                  VARCHAR(40)    NOT NULL,
    client_order_no           VARCHAR(64),
    store_id                  VARCHAR(40)    NOT NULL,
    store_name                VARCHAR(160)   NOT NULL,
    register_id               VARCHAR(40),
    shift_id                  VARCHAR(40),
    member_id                 VARCHAR(40),
    member_name               VARCHAR(80),
    status                    VARCHAR(24)    NOT NULL,
    sales_channel             VARCHAR(16)    NOT NULL,
    offline_flag              BOOLEAN        NOT NULL,
    subtotal_amount           DECIMAL(20, 2) NOT NULL,
    discount_amount           DECIMAL(20, 2) NOT NULL,
    promotion_discount_amount DECIMAL(20, 2) NOT NULL,
    total_amount              DECIMAL(20, 2) NOT NULL,
    paid_amount               DECIMAL(20, 2) NOT NULL,
    refunded_amount           DECIMAL(20, 2) NOT NULL,
    currency                  VARCHAR(8)     NOT NULL,
    occurred_at               TIMESTAMP      NOT NULL,
    paid_at                   TIMESTAMP,
    synced_at                 TIMESTAMP,
    cancel_reason             VARCHAR(500),
    remark                    VARCHAR(500),
    created_by                VARCHAR(64),
    created_at                TIMESTAMP      NOT NULL,
    updated_at                TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_pos_order_no ON crm_pos_order (tenant_id, order_no);
-- 离线补传幂等键：同一客户端单号只允许生成一张 POS 单，重复补传返回原单。
CREATE UNIQUE INDEX uk_crm_pos_order_client ON crm_pos_order (tenant_id, client_order_no);
CREATE INDEX idx_crm_pos_order_store ON crm_pos_order (tenant_id, store_id, status);
CREATE INDEX idx_crm_pos_order_shift ON crm_pos_order (tenant_id, shift_id);
CREATE INDEX idx_crm_pos_order_paid_at ON crm_pos_order (tenant_id, paid_at);

CREATE TABLE crm_pos_order_line (
    id                        VARCHAR(40)    PRIMARY KEY,
    tenant_id                 VARCHAR(32)    NOT NULL,
    order_id                  VARCHAR(40)    NOT NULL,
    line_no                   INT            NOT NULL,
    sku_code                  VARCHAR(64)    NOT NULL,
    sku_name                  VARCHAR(160)   NOT NULL,
    unit                      VARCHAR(16),
    quantity                  DECIMAL(20, 4) NOT NULL,
    list_price                DECIMAL(20, 4) NOT NULL,
    unit_price                DECIMAL(20, 4) NOT NULL,
    line_amount               DECIMAL(20, 2) NOT NULL,
    discount_amount           DECIMAL(20, 2) NOT NULL,
    promotion_discount_amount DECIMAL(20, 2) NOT NULL,
    net_amount                DECIMAL(20, 2) NOT NULL,
    refunded_quantity         DECIMAL(20, 4) NOT NULL,
    refunded_amount           DECIMAL(20, 2) NOT NULL,
    remark                    VARCHAR(500),
    created_at                TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_pos_order_line_order ON crm_pos_order_line (tenant_id, order_id);

-- ---------------------------------------------------------------- 支付与退货

CREATE TABLE crm_pos_payment (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    order_id        VARCHAR(40)    NOT NULL,
    payment_no      VARCHAR(40)    NOT NULL,
    method          VARCHAR(24)    NOT NULL,
    amount          DECIMAL(20, 2) NOT NULL,
    status          VARCHAR(24)    NOT NULL,
    transaction_no  VARCHAR(64),
    paid_at         TIMESTAMP      NOT NULL,
    refunded_amount DECIMAL(20, 2) NOT NULL,
    remark          VARCHAR(500),
    created_by      VARCHAR(64),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_pos_payment_no ON crm_pos_payment (tenant_id, payment_no);
-- 支付渠道流水幂等键：同一渠道流水号只允许入账一次。
CREATE UNIQUE INDEX uk_crm_pos_payment_txn ON crm_pos_payment (tenant_id, method, transaction_no);
CREATE INDEX idx_crm_pos_payment_order ON crm_pos_payment (tenant_id, order_id);

CREATE TABLE crm_pos_refund (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    refund_no     VARCHAR(40)    NOT NULL,
    order_id      VARCHAR(40)    NOT NULL,
    payment_id    VARCHAR(40),
    amount        DECIMAL(20, 2) NOT NULL,
    reason        VARCHAR(500)   NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    operator_id   VARCHAR(64),
    operator_name VARCHAR(64),
    refunded_at   TIMESTAMP      NOT NULL,
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_pos_refund_no ON crm_pos_refund (tenant_id, refund_no);
CREATE INDEX idx_crm_pos_refund_order ON crm_pos_refund (tenant_id, order_id);

CREATE TABLE crm_pos_refund_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    refund_id     VARCHAR(40)    NOT NULL,
    order_line_id VARCHAR(40)    NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL,
    created_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_pos_refund_line_refund ON crm_pos_refund_line (tenant_id, refund_id);

-- ---------------------------------------------------------------- 门店日结

CREATE TABLE crm_pos_dayclose (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    dayclose_no       VARCHAR(40)    NOT NULL,
    store_id          VARCHAR(40)    NOT NULL,
    store_name        VARCHAR(160)   NOT NULL,
    business_date     DATE           NOT NULL,
    order_count       INT            NOT NULL,
    gross_amount      DECIMAL(20, 2) NOT NULL,
    discount_amount   DECIMAL(20, 2) NOT NULL,
    refund_amount     DECIMAL(20, 2) NOT NULL,
    net_amount        DECIMAL(20, 2) NOT NULL,
    cash_amount       DECIMAL(20, 2) NOT NULL,
    non_cash_amount   DECIMAL(20, 2) NOT NULL,
    opening_cash      DECIMAL(20, 2) NOT NULL,
    expected_cash     DECIMAL(20, 2) NOT NULL,
    counted_cash      DECIMAL(20, 2) NOT NULL,
    difference_amount DECIMAL(20, 2) NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    closed_by         VARCHAR(64),
    closed_at         TIMESTAMP      NOT NULL,
    remark            VARCHAR(500),
    created_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_pos_dayclose_no ON crm_pos_dayclose (tenant_id, dayclose_no);
-- 同一门店同一营业日只允许一次日结。
CREATE UNIQUE INDEX uk_crm_pos_dayclose_date
    ON crm_pos_dayclose (tenant_id, store_id, business_date);

-- ---------------------------------------------------------------- 促销与价格

CREATE TABLE crm_promo_campaign (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    campaign_no    VARCHAR(40)    NOT NULL,
    name           VARCHAR(160)   NOT NULL,
    type           VARCHAR(32)    NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    priority       INT            NOT NULL,
    stackable      BOOLEAN        NOT NULL,
    store_id       VARCHAR(40),
    start_at       TIMESTAMP,
    end_at         TIMESTAMP,
    min_amount     DECIMAL(20, 2) NOT NULL,
    discount_rate  DECIMAL(8, 4),
    reduce_amount  DECIMAL(20, 2),
    description    VARCHAR(500),
    created_by     VARCHAR(64),
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_promo_campaign_no ON crm_promo_campaign (tenant_id, campaign_no);
CREATE INDEX idx_crm_promo_campaign_status ON crm_promo_campaign (tenant_id, status, priority);

CREATE TABLE crm_promo_rule (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    campaign_id    VARCHAR(40)    NOT NULL,
    sku_code       VARCHAR(64),
    min_quantity   DECIMAL(20, 4) NOT NULL,
    min_amount     DECIMAL(20, 2) NOT NULL,
    discount_rate  DECIMAL(8, 4),
    reduce_amount  DECIMAL(20, 2),
    created_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_promo_rule_campaign ON crm_promo_rule (tenant_id, campaign_id);

CREATE TABLE crm_promo_allocation (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    order_id        VARCHAR(40)    NOT NULL,
    order_line_id   VARCHAR(40)    NOT NULL,
    campaign_id     VARCHAR(40)    NOT NULL,
    campaign_name   VARCHAR(160),
    rule_id         VARCHAR(40),
    discount_amount DECIMAL(20, 2) NOT NULL,
    created_at      TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_promo_allocation_order ON crm_promo_allocation (tenant_id, order_id);

CREATE TABLE crm_price_calc_log (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    store_id       VARCHAR(40),
    member_id      VARCHAR(40),
    request_json   VARCHAR(4000)  NOT NULL,
    result_json    VARCHAR(4000)  NOT NULL,
    total_discount DECIMAL(20, 2) NOT NULL,
    total_payable  DECIMAL(20, 2) NOT NULL,
    created_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_price_calc_log_created ON crm_price_calc_log (tenant_id, created_at);

-- ---------------------------------------------------------------- 全渠道订单

CREATE TABLE crm_omni_channel (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    channel_code VARCHAR(40)  NOT NULL,
    channel_name VARCHAR(120) NOT NULL,
    channel_type VARCHAR(24)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    remark       VARCHAR(500),
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_omni_channel_code ON crm_omni_channel (tenant_id, channel_code);

CREATE TABLE crm_omni_order (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    omni_no           VARCHAR(40)    NOT NULL,
    external_order_no VARCHAR(64)    NOT NULL,
    channel_id        VARCHAR(40)    NOT NULL,
    channel_code      VARCHAR(40)    NOT NULL,
    channel_type      VARCHAR(24)    NOT NULL,
    store_id          VARCHAR(40),
    status            VARCHAR(24)    NOT NULL,
    member_id         VARCHAR(40),
    member_name       VARCHAR(80),
    receiver_name     VARCHAR(64),
    receiver_phone    VARCHAR(32),
    receiver_address  VARCHAR(300),
    subtotal_amount   DECIMAL(20, 2) NOT NULL,
    discount_amount   DECIMAL(20, 2) NOT NULL,
    total_amount      DECIMAL(20, 2) NOT NULL,
    currency          VARCHAR(8)     NOT NULL,
    pickup_required   BOOLEAN        NOT NULL,
    pickup_code       VARCHAR(32),
    remark            VARCHAR(500),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_omni_order_no ON crm_omni_order (tenant_id, omni_no);
-- 外部渠道单号幂等键：同一渠道同一外部单号只接入一次。
CREATE UNIQUE INDEX uk_crm_omni_order_external
    ON crm_omni_order (tenant_id, channel_code, external_order_no);
CREATE INDEX idx_crm_omni_order_status ON crm_omni_order (tenant_id, status);

CREATE TABLE crm_omni_order_line (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    omni_order_id     VARCHAR(40)    NOT NULL,
    line_no           INT            NOT NULL,
    sku_code          VARCHAR(64)    NOT NULL,
    sku_name          VARCHAR(160)   NOT NULL,
    quantity          DECIMAL(20, 4) NOT NULL,
    unit_price        DECIMAL(20, 4) NOT NULL,
    amount            DECIMAL(20, 2) NOT NULL,
    fulfilled_quantity DECIMAL(20, 4) NOT NULL,
    remark            VARCHAR(500),
    created_at        TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_omni_order_line_order ON crm_omni_order_line (tenant_id, omni_order_id);

CREATE TABLE crm_omni_split (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    order_id     VARCHAR(40)    NOT NULL,
    split_no     VARCHAR(40)    NOT NULL,
    store_id     VARCHAR(40)    NOT NULL,
    store_name   VARCHAR(160)   NOT NULL,
    status       VARCHAR(16)    NOT NULL,
    total_amount DECIMAL(20, 2) NOT NULL,
    created_at   TIMESTAMP      NOT NULL,
    updated_at   TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_omni_split_no ON crm_omni_split (tenant_id, split_no);
CREATE INDEX idx_crm_omni_split_order ON crm_omni_split (tenant_id, order_id);

CREATE TABLE crm_omni_fulfillment (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    order_id        VARCHAR(40)  NOT NULL,
    split_id        VARCHAR(40)  NOT NULL,
    fulfillment_no  VARCHAR(40)  NOT NULL,
    store_id        VARCHAR(40)  NOT NULL,
    store_name      VARCHAR(160) NOT NULL,
    type            VARCHAR(16)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    carrier         VARCHAR(64),
    tracking_no     VARCHAR(64),
    fulfilled_at    TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_omni_fulfillment_no
    ON crm_omni_fulfillment (tenant_id, fulfillment_no);
CREATE INDEX idx_crm_omni_fulfillment_order ON crm_omni_fulfillment (tenant_id, order_id);

CREATE TABLE crm_omni_fulfillment_line (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    fulfillment_id VARCHAR(40)    NOT NULL,
    order_line_id  VARCHAR(40)    NOT NULL,
    sku_code       VARCHAR(64)    NOT NULL,
    quantity       DECIMAL(20, 4) NOT NULL,
    created_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_omni_fulfillment_line
    ON crm_omni_fulfillment_line (tenant_id, fulfillment_id);

CREATE TABLE crm_omni_pickup (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    order_id    VARCHAR(40)  NOT NULL,
    pickup_code VARCHAR(32)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    verified_at TIMESTAMP,
    verified_by VARCHAR(64),
    remark      VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_crm_omni_pickup_code ON crm_omni_pickup (tenant_id, pickup_code);
CREATE INDEX idx_crm_omni_pickup_order ON crm_omni_pickup (tenant_id, order_id);

-- ---------------------------------------------------------------- 门店库存与渠道库存对账

CREATE TABLE crm_retail_inventory (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    store_id           VARCHAR(40)    NOT NULL,
    store_name         VARCHAR(160)   NOT NULL,
    sku_code           VARCHAR(64)    NOT NULL,
    sku_name           VARCHAR(160)   NOT NULL,
    on_hand_quantity   DECIMAL(20, 4) NOT NULL,
    reserved_quantity  DECIMAL(20, 4) NOT NULL,
    available_quantity DECIMAL(20, 4) NOT NULL,
    sold_quantity      DECIMAL(20, 4) NOT NULL,
    unit_cost          DECIMAL(20, 4) NOT NULL,
    created_at         TIMESTAMP      NOT NULL,
    updated_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_crm_retail_inventory_sku
    ON crm_retail_inventory (tenant_id, store_id, sku_code);
CREATE INDEX idx_crm_retail_inventory_sku_code ON crm_retail_inventory (tenant_id, sku_code);

CREATE TABLE crm_retail_inventory_recon (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    recon_no          VARCHAR(40)    NOT NULL,
    store_id          VARCHAR(40)    NOT NULL,
    store_name        VARCHAR(160)   NOT NULL,
    business_date     DATE           NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    line_count        INT            NOT NULL,
    system_quantity   DECIMAL(20, 4) NOT NULL,
    channel_quantity  DECIMAL(20, 4) NOT NULL,
    diff_quantity     DECIMAL(20, 4) NOT NULL,
    diff_amount       DECIMAL(20, 2) NOT NULL,
    remark            VARCHAR(500),
    created_by        VARCHAR(64),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL,
    confirmed_at      TIMESTAMP,
    confirmed_by      VARCHAR(64)
);

CREATE UNIQUE INDEX uk_crm_retail_recon_no ON crm_retail_inventory_recon (tenant_id, recon_no);

CREATE TABLE crm_retail_inventory_recon_line (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    recon_id         VARCHAR(40)    NOT NULL,
    sku_code         VARCHAR(64)    NOT NULL,
    sku_name         VARCHAR(160)   NOT NULL,
    system_quantity  DECIMAL(20, 4) NOT NULL,
    channel_quantity DECIMAL(20, 4) NOT NULL,
    diff_quantity    DECIMAL(20, 4) NOT NULL,
    unit_cost        DECIMAL(20, 4) NOT NULL,
    diff_amount      DECIMAL(20, 2) NOT NULL,
    reason           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL
);

CREATE INDEX idx_crm_retail_recon_line ON crm_retail_inventory_recon_line (tenant_id, recon_id);
