-- 丰麟云供应链（FL-SCM-04）物流与运输：承运商与线路、运输计划与配载、
-- 运单与状态、轨迹节点、运费计算与结算对账、运输异常与赔付。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V101__scm_logistics_replenishment_rls.sql
-- 启用并强制行级安全。金额 DECIMAL(20,2)，重量/体积/数量 DECIMAL(20,4)。

-- ---------------------------------------------------------------- 承运商与线路

CREATE TABLE scm_carrier (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    code             VARCHAR(32)  NOT NULL,
    name             VARCHAR(128) NOT NULL,
    carrier_type     VARCHAR(24)  NOT NULL,
    service_level    VARCHAR(16)  NOT NULL,
    contact_name     VARCHAR(64),
    contact_phone    VARCHAR(32),
    settlement_cycle VARCHAR(16)  NOT NULL,
    currency         VARCHAR(8)   NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    remark           VARCHAR(500),
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_carrier_code ON scm_carrier (tenant_id, code);
CREATE INDEX idx_scm_carrier_status ON scm_carrier (tenant_id, status);

CREATE TABLE scm_carrier_lane (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    carrier_id       VARCHAR(40)   NOT NULL,
    lane_code        VARCHAR(32)   NOT NULL,
    origin_city      VARCHAR(64)   NOT NULL,
    destination_city VARCHAR(64)   NOT NULL,
    transport_mode   VARCHAR(16)   NOT NULL,
    distance_km      DECIMAL(12, 2) NOT NULL,
    transit_hours    DECIMAL(10, 2) NOT NULL,
    base_freight     DECIMAL(20, 2) NOT NULL,
    price_per_kg     DECIMAL(20, 4) NOT NULL,
    price_per_km     DECIMAL(20, 4) NOT NULL,
    min_charge       DECIMAL(20, 2) NOT NULL,
    status           VARCHAR(16)   NOT NULL,
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_carrier_lane_code
    ON scm_carrier_lane (tenant_id, carrier_id, lane_code);
CREATE INDEX idx_scm_carrier_lane_carrier ON scm_carrier_lane (tenant_id, carrier_id);

-- ---------------------------------------------------------------- 运输计划与配载

CREATE TABLE scm_transport_plan (
    id                     VARCHAR(40)   PRIMARY KEY,
    tenant_id              VARCHAR(32)   NOT NULL,
    plan_no                VARCHAR(40)   NOT NULL,
    carrier_id             VARCHAR(40)   NOT NULL,
    carrier_name           VARCHAR(128)  NOT NULL,
    lane_id                VARCHAR(40)   NOT NULL,
    lane_code              VARCHAR(32)   NOT NULL,
    origin_warehouse_id    VARCHAR(40)   NOT NULL,
    origin_name            VARCHAR(64)   NOT NULL,
    destination_warehouse_id VARCHAR(40) NOT NULL,
    destination_name       VARCHAR(64)   NOT NULL,
    plan_date              DATE          NOT NULL,
    expected_arrival       DATE,
    transport_mode         VARCHAR(16)   NOT NULL,
    status                 VARCHAR(16)   NOT NULL,
    total_quantity         DECIMAL(20, 4) NOT NULL,
    total_weight           DECIMAL(20, 4) NOT NULL,
    total_volume           DECIMAL(20, 4) NOT NULL,
    vehicle_capacity       DECIMAL(20, 4) NOT NULL,
    load_rate              DECIMAL(6, 2) NOT NULL,
    estimated_freight      DECIMAL(20, 2) NOT NULL,
    remark                 VARCHAR(500),
    created_by             VARCHAR(64),
    dispatched_at          TIMESTAMP,
    created_at             TIMESTAMP     NOT NULL,
    updated_at             TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_transport_plan_no ON scm_transport_plan (tenant_id, plan_no);
CREATE INDEX idx_scm_transport_plan_status ON scm_transport_plan (tenant_id, status);

CREATE TABLE scm_transport_plan_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    plan_id       VARCHAR(40)    NOT NULL,
    line_no       INT            NOT NULL,
    source_type   VARCHAR(24)    NOT NULL,
    source_ref    VARCHAR(40),
    material_id   VARCHAR(40),
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    unit          VARCHAR(16)    NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    weight        DECIMAL(20, 4) NOT NULL,
    volume        DECIMAL(20, 4) NOT NULL,
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_plan_line_no ON scm_transport_plan_line (tenant_id, plan_id, line_no);

-- ---------------------------------------------------------------- 运单与轨迹

CREATE TABLE scm_shipment (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    shipment_no      VARCHAR(40)    NOT NULL,
    plan_id          VARCHAR(40)    NOT NULL,
    plan_no          VARCHAR(40)    NOT NULL,
    carrier_id       VARCHAR(40)    NOT NULL,
    carrier_name     VARCHAR(128)   NOT NULL,
    lane_id          VARCHAR(40)    NOT NULL,
    lane_code        VARCHAR(32)    NOT NULL,
    origin_name      VARCHAR(64)    NOT NULL,
    destination_name VARCHAR(64)    NOT NULL,
    transport_mode   VARCHAR(16)    NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    ship_date        DATE           NOT NULL,
    expected_arrival DATE,
    departed_at      TIMESTAMP,
    delivered_at     TIMESTAMP,
    receiver         VARCHAR(64),
    driver           VARCHAR(64),
    vehicle_no       VARCHAR(32),
    total_quantity   DECIMAL(20, 4) NOT NULL,
    total_weight     DECIMAL(20, 4) NOT NULL,
    total_volume     DECIMAL(20, 4) NOT NULL,
    freight_amount   DECIMAL(20, 2) NOT NULL,
    deduction_amount DECIMAL(20, 2) NOT NULL,
    payable_amount   DECIMAL(20, 2) NOT NULL,
    settlement_id    VARCHAR(40),
    settled          BOOLEAN        NOT NULL,
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_shipment_no ON scm_shipment (tenant_id, shipment_no);
CREATE INDEX idx_scm_shipment_status ON scm_shipment (tenant_id, status);
CREATE INDEX idx_scm_shipment_carrier ON scm_shipment (tenant_id, carrier_id, ship_date);

CREATE TABLE scm_shipment_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    shipment_id   VARCHAR(40)    NOT NULL,
    line_no       INT            NOT NULL,
    source_type   VARCHAR(24)    NOT NULL,
    source_ref    VARCHAR(40),
    material_id   VARCHAR(40),
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    unit          VARCHAR(16)    NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    weight        DECIMAL(20, 4) NOT NULL,
    volume        DECIMAL(20, 4) NOT NULL,
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_shipment_line_no ON scm_shipment_line (tenant_id, shipment_id, line_no);

CREATE TABLE scm_shipment_track (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    shipment_id VARCHAR(40)  NOT NULL,
    node_type   VARCHAR(24)  NOT NULL,
    location    VARCHAR(128),
    description VARCHAR(500),
    operator    VARCHAR(64),
    node_time   TIMESTAMP    NOT NULL,
    created_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_scm_shipment_track ON scm_shipment_track (tenant_id, shipment_id, node_time);

-- ---------------------------------------------------------------- 运费结算与对账

CREATE TABLE scm_freight_settlement (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    settlement_no    VARCHAR(40)    NOT NULL,
    carrier_id       VARCHAR(40)    NOT NULL,
    carrier_name     VARCHAR(128)   NOT NULL,
    period_no        VARCHAR(16)    NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    currency         VARCHAR(8)     NOT NULL,
    shipment_count   INT            NOT NULL,
    matched_count    INT            NOT NULL,
    mismatch_count   INT            NOT NULL,
    total_freight    DECIMAL(20, 2) NOT NULL,
    total_deduction  DECIMAL(20, 2) NOT NULL,
    payable_amount   DECIMAL(20, 2) NOT NULL,
    variance_amount  DECIMAL(20, 2) NOT NULL,
    prepared_by      VARCHAR(64),
    prepared_at      TIMESTAMP,
    reconciled_at    TIMESTAMP,
    confirmed_at     TIMESTAMP,
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_settlement_period
    ON scm_freight_settlement (tenant_id, carrier_id, period_no);
CREATE INDEX idx_scm_settlement_status ON scm_freight_settlement (tenant_id, status);

CREATE TABLE scm_freight_settlement_line (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    settlement_id    VARCHAR(40)    NOT NULL,
    shipment_id      VARCHAR(40)    NOT NULL,
    shipment_no      VARCHAR(40)    NOT NULL,
    ship_date        DATE,
    freight_amount   DECIMAL(20, 2) NOT NULL,
    deduction_amount DECIMAL(20, 2) NOT NULL,
    carrier_amount   DECIMAL(20, 2) NOT NULL,
    variance_amount  DECIMAL(20, 2) NOT NULL,
    matched          BOOLEAN        NOT NULL,
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_settlement_line
    ON scm_freight_settlement_line (tenant_id, settlement_id, shipment_id);

-- ---------------------------------------------------------------- 运输异常与赔付

CREATE TABLE scm_transport_exception (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    exception_no        VARCHAR(40)    NOT NULL,
    shipment_id         VARCHAR(40)    NOT NULL,
    shipment_no         VARCHAR(40)    NOT NULL,
    carrier_id          VARCHAR(40)    NOT NULL,
    exception_type      VARCHAR(24)    NOT NULL,
    severity            VARCHAR(16)    NOT NULL,
    status              VARCHAR(16)    NOT NULL,
    occurred_at         TIMESTAMP      NOT NULL,
    description         VARCHAR(500),
    claim_amount        DECIMAL(20, 2) NOT NULL,
    compensation_amount DECIMAL(20, 2) NOT NULL,
    claim_status        VARCHAR(16)    NOT NULL,
    claimed_at          TIMESTAMP,
    closed_at           TIMESTAMP,
    handler             VARCHAR(64),
    created_at          TIMESTAMP      NOT NULL,
    updated_at          TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_transport_exception_no
    ON scm_transport_exception (tenant_id, exception_no);
CREATE INDEX idx_scm_transport_exception_shipment
    ON scm_transport_exception (tenant_id, shipment_id, status);
