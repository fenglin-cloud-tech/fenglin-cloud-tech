-- 丰麟云供应链（FL-SCM-01）P1：供应商管理、采购管理、库存与仓储。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V100__scm_rls.sql 启用并强制行级安全。
-- 金额 DECIMAL(20,2)，单价/成本 DECIMAL(20,4)，数量 DECIMAL(20,4)。

-- ---------------------------------------------------------------- 供应商管理

CREATE TABLE scm_supplier_category (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    status     VARCHAR(16)  NOT NULL,
    sort_order INT          NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_supplier_category_code ON scm_supplier_category (tenant_id, code);

CREATE TABLE scm_supplier (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    code           VARCHAR(40)   NOT NULL,
    name           VARCHAR(128)  NOT NULL,
    category_id    VARCHAR(40),
    category_code  VARCHAR(32),
    category_name  VARCHAR(64),
    level          VARCHAR(24)   NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    tax_no         VARCHAR(32),
    contact_name   VARCHAR(64),
    contact_phone  VARCHAR(32),
    contact_email  VARCHAR(128),
    address        VARCHAR(200),
    bank_name      VARCHAR(128),
    bank_account   VARCHAR(64),
    payment_terms  VARCHAR(64),
    currency       VARCHAR(8)    NOT NULL,
    remark         VARCHAR(500),
    created_by     VARCHAR(64),
    submitted_by   VARCHAR(64),
    submitted_at   TIMESTAMP,
    approved_by    VARCHAR(64),
    approved_at    TIMESTAMP,
    reject_reason  VARCHAR(500),
    freeze_reason  VARCHAR(500),
    blacklist_reason VARCHAR(500),
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_supplier_code ON scm_supplier (tenant_id, code);
CREATE INDEX idx_scm_supplier_status ON scm_supplier (tenant_id, status);
CREATE INDEX idx_scm_supplier_category ON scm_supplier (tenant_id, category_id);

CREATE TABLE scm_supplier_qualification (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    supplier_id VARCHAR(40) NOT NULL,
    type       VARCHAR(32)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    file_ref   VARCHAR(200) NOT NULL,
    file_name  VARCHAR(128),
    issued_at  DATE,
    expires_at DATE,
    status     VARCHAR(16)  NOT NULL,
    remark     VARCHAR(500),
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE INDEX idx_scm_supplier_qual ON scm_supplier_qualification (tenant_id, supplier_id);

CREATE TABLE scm_supplier_evaluation (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    supplier_id    VARCHAR(40)    NOT NULL,
    period_no      VARCHAR(16)    NOT NULL,
    delivery_score DECIMAL(6, 2)  NOT NULL,
    quality_score  DECIMAL(6, 2)  NOT NULL,
    price_score    DECIMAL(6, 2)  NOT NULL,
    service_score  DECIMAL(6, 2)  NOT NULL,
    total_score    DECIMAL(6, 2)  NOT NULL,
    grade          VARCHAR(16)    NOT NULL,
    evaluator      VARCHAR(64),
    evaluated_at   TIMESTAMP      NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_supplier_eval_period
    ON scm_supplier_evaluation (tenant_id, supplier_id, period_no);

-- ---------------------------------------------------------------- 采购管理

CREATE TABLE scm_purchase_requisition (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    requisition_no   VARCHAR(40)   NOT NULL,
    title            VARCHAR(128)  NOT NULL,
    department_id    VARCHAR(32),
    department_name  VARCHAR(64),
    applicant        VARCHAR(64),
    required_date    DATE,
    status           VARCHAR(16)   NOT NULL,
    currency         VARCHAR(8)    NOT NULL,
    total_amount     DECIMAL(20, 2) NOT NULL,
    remark           VARCHAR(500),
    submitted_by     VARCHAR(64),
    submitted_at     TIMESTAMP,
    approved_by      VARCHAR(64),
    approved_at      TIMESTAMP,
    reject_reason    VARCHAR(500),
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_requisition_no ON scm_purchase_requisition (tenant_id, requisition_no);
CREATE INDEX idx_scm_requisition_status ON scm_purchase_requisition (tenant_id, status);

CREATE TABLE scm_purchase_requisition_line (
    id                   VARCHAR(40)    PRIMARY KEY,
    tenant_id            VARCHAR(32)    NOT NULL,
    requisition_id       VARCHAR(40)    NOT NULL,
    line_no              INT            NOT NULL,
    material_id          VARCHAR(40),
    material_code        VARCHAR(40)    NOT NULL,
    material_name        VARCHAR(128)   NOT NULL,
    spec                 VARCHAR(200),
    unit                 VARCHAR(16)    NOT NULL,
    quantity             DECIMAL(20, 4) NOT NULL,
    estimated_unit_price DECIMAL(20, 4) NOT NULL,
    amount               DECIMAL(20, 2) NOT NULL,
    remark               VARCHAR(500),
    created_at           TIMESTAMP      NOT NULL,
    updated_at           TIMESTAMP      NOT NULL
);

CREATE INDEX idx_scm_requisition_line ON scm_purchase_requisition_line (tenant_id, requisition_id);

CREATE TABLE scm_purchase_rfq (
    id                VARCHAR(40)  PRIMARY KEY,
    tenant_id         VARCHAR(32)  NOT NULL,
    rfq_no            VARCHAR(40)  NOT NULL,
    requisition_id    VARCHAR(40)  NOT NULL,
    title             VARCHAR(128) NOT NULL,
    status            VARCHAR(16)  NOT NULL,
    deadline          DATE,
    buyer             VARCHAR(64),
    awarded_supplier_id   VARCHAR(40),
    awarded_supplier_name VARCHAR(128),
    awarded_quote_id  VARCHAR(40),
    remark            VARCHAR(500),
    created_at        TIMESTAMP    NOT NULL,
    updated_at        TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_rfq_no ON scm_purchase_rfq (tenant_id, rfq_no);
CREATE INDEX idx_scm_rfq_requisition ON scm_purchase_rfq (tenant_id, requisition_id);

CREATE TABLE scm_purchase_quote (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    rfq_id        VARCHAR(40)    NOT NULL,
    supplier_id   VARCHAR(40)    NOT NULL,
    supplier_name VARCHAR(128)   NOT NULL,
    quote_no      VARCHAR(40)    NOT NULL,
    lead_days     INT            NOT NULL,
    valid_until   DATE,
    total_amount  DECIMAL(20, 2) NOT NULL,
    selected      BOOLEAN        NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_quote_no ON scm_purchase_quote (tenant_id, quote_no);
CREATE INDEX idx_scm_quote_rfq ON scm_purchase_quote (tenant_id, rfq_id);

CREATE TABLE scm_purchase_quote_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    quote_id      VARCHAR(40)    NOT NULL,
    material_id   VARCHAR(40),
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    unit          VARCHAR(16)    NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    unit_price    DECIMAL(20, 4) NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL
);

CREATE INDEX idx_scm_quote_line ON scm_purchase_quote_line (tenant_id, quote_id);

CREATE TABLE scm_purchase_order (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    order_no       VARCHAR(40)    NOT NULL,
    requisition_id VARCHAR(40),
    rfq_id         VARCHAR(40),
    supplier_id    VARCHAR(40)    NOT NULL,
    supplier_code  VARCHAR(40)    NOT NULL,
    supplier_name  VARCHAR(128)   NOT NULL,
    contract_id    VARCHAR(40),
    order_date     DATE           NOT NULL,
    expected_date  DATE,
    status         VARCHAR(24)    NOT NULL,
    currency       VARCHAR(8)     NOT NULL,
    amount_net     DECIMAL(20, 2) NOT NULL,
    tax_amount     DECIMAL(20, 2) NOT NULL,
    total_amount   DECIMAL(20, 2) NOT NULL,
    payment_terms  VARCHAR(64),
    remark         VARCHAR(500),
    submitted_by   VARCHAR(64),
    submitted_at   TIMESTAMP,
    approved_by    VARCHAR(64),
    approved_at    TIMESTAMP,
    cancel_reason  VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_order_no ON scm_purchase_order (tenant_id, order_no);
CREATE INDEX idx_scm_order_status ON scm_purchase_order (tenant_id, status);
CREATE INDEX idx_scm_order_supplier ON scm_purchase_order (tenant_id, supplier_id);

CREATE TABLE scm_purchase_order_line (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    order_id          VARCHAR(40)    NOT NULL,
    line_no           INT            NOT NULL,
    material_id       VARCHAR(40),
    material_code     VARCHAR(40)    NOT NULL,
    material_name     VARCHAR(128)   NOT NULL,
    spec              VARCHAR(200),
    unit              VARCHAR(16)    NOT NULL,
    quantity          DECIMAL(20, 4) NOT NULL,
    received_quantity DECIMAL(20, 4) NOT NULL,
    unit_price        DECIMAL(20, 4) NOT NULL,
    amount            DECIMAL(20, 2) NOT NULL,
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE INDEX idx_scm_order_line ON scm_purchase_order_line (tenant_id, order_id);

CREATE TABLE scm_goods_receipt (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    receipt_no    VARCHAR(40)    NOT NULL,
    type          VARCHAR(16)    NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    order_id      VARCHAR(40)    NOT NULL,
    order_no      VARCHAR(40)    NOT NULL,
    supplier_id   VARCHAR(40)    NOT NULL,
    supplier_name VARCHAR(128)   NOT NULL,
    warehouse_id  VARCHAR(40)    NOT NULL,
    receipt_date  DATE           NOT NULL,
    total_amount  DECIMAL(20, 2) NOT NULL,
    operator      VARCHAR(64),
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL,
    confirmed_at  TIMESTAMP
);

CREATE UNIQUE INDEX uk_scm_receipt_no ON scm_goods_receipt (tenant_id, receipt_no);
CREATE INDEX idx_scm_receipt_order ON scm_goods_receipt (tenant_id, order_id);

CREATE TABLE scm_goods_receipt_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    receipt_id    VARCHAR(40)    NOT NULL,
    order_line_id VARCHAR(40)    NOT NULL,
    material_id   VARCHAR(40),
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    unit          VARCHAR(16)    NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    unit_price    DECIMAL(20, 4) NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL,
    batch_no      VARCHAR(64)    NOT NULL,
    location_id   VARCHAR(40),
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_scm_receipt_line ON scm_goods_receipt_line (tenant_id, receipt_id);

CREATE TABLE scm_price_library (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    material_id   VARCHAR(40),
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    supplier_id   VARCHAR(40),
    supplier_name VARCHAR(128),
    price         DECIMAL(20, 4) NOT NULL,
    currency      VARCHAR(8)     NOT NULL,
    effective_from DATE          NOT NULL,
    effective_to  DATE,
    source        VARCHAR(16)    NOT NULL,
    source_ref    VARCHAR(40)    NOT NULL,
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_price_source
    ON scm_price_library (tenant_id, source, source_ref, material_code);
CREATE INDEX idx_scm_price_material ON scm_price_library (tenant_id, material_code);

-- ---------------------------------------------------------------- 库存与仓储

CREATE TABLE scm_warehouse (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    address    VARCHAR(200),
    manager    VARCHAR(64),
    status     VARCHAR(16)  NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_warehouse_code ON scm_warehouse (tenant_id, code);

CREATE TABLE scm_location (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    warehouse_id VARCHAR(40)  NOT NULL,
    code         VARCHAR(32)  NOT NULL,
    name         VARCHAR(64)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_location_code ON scm_location (tenant_id, warehouse_id, code);

CREATE TABLE scm_material (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    sku            VARCHAR(40)    NOT NULL,
    name           VARCHAR(128)   NOT NULL,
    spec           VARCHAR(200),
    unit           VARCHAR(16)    NOT NULL,
    category       VARCHAR(64),
    batch_managed  BOOLEAN        NOT NULL,
    safety_stock   DECIMAL(20, 4) NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_material_sku ON scm_material (tenant_id, sku);

CREATE TABLE scm_stock (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    warehouse_id      VARCHAR(40)    NOT NULL,
    location_id       VARCHAR(40),
    material_id       VARCHAR(40)    NOT NULL,
    material_code     VARCHAR(40)    NOT NULL,
    material_name     VARCHAR(128)   NOT NULL,
    unit              VARCHAR(16)    NOT NULL,
    batch_no          VARCHAR(64)    NOT NULL,
    quantity          DECIMAL(20, 4) NOT NULL,
    reserved_quantity DECIMAL(20, 4) NOT NULL,
    avg_cost          DECIMAL(20, 4) NOT NULL,
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_stock_key
    ON scm_stock (tenant_id, warehouse_id, location_id, material_id, batch_no);
CREATE INDEX idx_scm_stock_material ON scm_stock (tenant_id, material_id);

CREATE TABLE scm_stock_movement (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    movement_type   VARCHAR(24)    NOT NULL,
    warehouse_id    VARCHAR(40)    NOT NULL,
    location_id     VARCHAR(40),
    material_id     VARCHAR(40),
    material_code   VARCHAR(40)    NOT NULL,
    material_name   VARCHAR(128)   NOT NULL,
    unit            VARCHAR(16),
    batch_no        VARCHAR(64),
    quantity        DECIMAL(20, 4) NOT NULL,
    unit_cost       DECIMAL(20, 4) NOT NULL,
    amount          DECIMAL(20, 2) NOT NULL,
    balance_after   DECIMAL(20, 4) NOT NULL,
    source_type     VARCHAR(24),
    source_ref      VARCHAR(40),
    operator        VARCHAR(64),
    occurred_at     TIMESTAMP      NOT NULL,
    remark          VARCHAR(500),
    created_at      TIMESTAMP      NOT NULL
);

CREATE INDEX idx_scm_movement_material
    ON scm_stock_movement (tenant_id, material_id, occurred_at);
CREATE INDEX idx_scm_movement_source
    ON scm_stock_movement (tenant_id, source_type, source_ref);

CREATE TABLE scm_stock_reservation (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    material_id   VARCHAR(40)    NOT NULL,
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    warehouse_id  VARCHAR(40)    NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    source_type   VARCHAR(24),
    source_ref    VARCHAR(40),
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_scm_reservation_material
    ON scm_stock_reservation (tenant_id, material_id, status);

CREATE TABLE scm_stocktake (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    stocktake_no  VARCHAR(40)  NOT NULL,
    warehouse_id  VARCHAR(40)  NOT NULL,
    warehouse_name VARCHAR(64) NOT NULL,
    name          VARCHAR(128) NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    planned_date  DATE,
    completed_at  TIMESTAMP,
    adjusted_at   TIMESTAMP,
    operator      VARCHAR(64),
    remark        VARCHAR(500),
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_scm_stocktake_no ON scm_stocktake (tenant_id, stocktake_no);

CREATE TABLE scm_stocktake_line (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    stocktake_id        VARCHAR(40)    NOT NULL,
    material_id         VARCHAR(40)    NOT NULL,
    material_code       VARCHAR(40)    NOT NULL,
    material_name       VARCHAR(128)   NOT NULL,
    unit                VARCHAR(16),
    location_id         VARCHAR(40),
    location_name       VARCHAR(64),
    batch_no            VARCHAR(64)    NOT NULL,
    book_quantity       DECIMAL(20, 4) NOT NULL,
    counted_quantity    DECIMAL(20, 4) NOT NULL,
    difference_quantity DECIMAL(20, 4) NOT NULL,
    unit_cost           DECIMAL(20, 4) NOT NULL,
    difference_amount   DECIMAL(20, 2) NOT NULL,
    adjusted            BOOLEAN        NOT NULL,
    remark              VARCHAR(500),
    created_at          TIMESTAMP      NOT NULL,
    updated_at          TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_stocktake_line
    ON scm_stocktake_line (tenant_id, stocktake_id, material_id, location_id, batch_no);
CREATE INDEX idx_scm_stocktake_line_take ON scm_stocktake_line (tenant_id, stocktake_id);

CREATE TABLE scm_stock_alert (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    material_id   VARCHAR(40)    NOT NULL,
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    warehouse_id  VARCHAR(40)    NOT NULL,
    warehouse_name VARCHAR(64),
    unit          VARCHAR(16),
    quantity      DECIMAL(20, 4) NOT NULL,
    safety_stock  DECIMAL(20, 4) NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    event_id      VARCHAR(40),
    detected_at   TIMESTAMP      NOT NULL,
    resolved_at   TIMESTAMP,
    last_detected_at TIMESTAMP   NOT NULL,
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_stock_alert
    ON scm_stock_alert (tenant_id, material_id, warehouse_id);
CREATE INDEX idx_scm_stock_alert_status ON scm_stock_alert (tenant_id, status);
