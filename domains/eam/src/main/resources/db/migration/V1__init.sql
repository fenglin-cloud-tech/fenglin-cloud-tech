-- 丰麟云资产·固定资产（FL-EAM-01）P0：资产分类、地点、资产来源、资产卡片、附属设备、
-- 资产变更时间线、折旧计提（批次与明细）、盘点计划与盘点任务。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V100__eam_rls.sql 启用行级安全。

CREATE TABLE eam_asset_category (
    id                       VARCHAR(40)  PRIMARY KEY,
    tenant_id                VARCHAR(32)  NOT NULL,
    code                     VARCHAR(32)  NOT NULL,
    name                     VARCHAR(64)  NOT NULL,
    parent_id                VARCHAR(40),
    depreciation_method      VARCHAR(24)  NOT NULL,
    useful_life_months       INT          NOT NULL,
    residual_rate            DECIMAL(6, 4) NOT NULL,
    expense_account_code     VARCHAR(16),
    accumulated_account_code VARCHAR(16),
    status                   VARCHAR(16)  NOT NULL,
    sort_order               INT          NOT NULL,
    created_at               TIMESTAMP    NOT NULL,
    updated_at               TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_eam_asset_category_code ON eam_asset_category (tenant_id, code);

CREATE TABLE eam_location (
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

CREATE UNIQUE INDEX uk_eam_location_code ON eam_location (tenant_id, code);

CREATE TABLE eam_asset_source (
    id          VARCHAR(40) PRIMARY KEY,
    tenant_id   VARCHAR(32) NOT NULL,
    code        VARCHAR(32) NOT NULL,
    name        VARCHAR(64) NOT NULL,
    source_type VARCHAR(24) NOT NULL,
    status      VARCHAR(16) NOT NULL,
    created_at  TIMESTAMP   NOT NULL,
    updated_at  TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_eam_asset_source_code ON eam_asset_source (tenant_id, code);

CREATE TABLE eam_asset (
    id                      VARCHAR(40)   PRIMARY KEY,
    tenant_id               VARCHAR(32)   NOT NULL,
    asset_no                VARCHAR(40)   NOT NULL,
    name                    VARCHAR(128)  NOT NULL,
    category_id             VARCHAR(40)   NOT NULL,
    category_code           VARCHAR(32)   NOT NULL,
    category_name           VARCHAR(64)   NOT NULL,
    spec                    VARCHAR(200),
    purchase_date           DATE          NOT NULL,
    original_cost           DECIMAL(20, 2) NOT NULL,
    residual_rate           DECIMAL(6, 4) NOT NULL,
    useful_life_months      INT           NOT NULL,
    depreciation_method     VARCHAR(24)   NOT NULL,
    department_id           VARCHAR(32),
    department_name         VARCHAR(64),
    custodian_id            VARCHAR(32),
    custodian_name          VARCHAR(64),
    location_id             VARCHAR(40),
    location_name           VARCHAR(64),
    source_id               VARCHAR(40),
    source_name             VARCHAR(64),
    status                  VARCHAR(16)   NOT NULL,
    accumulated_depreciation DECIMAL(20, 2) NOT NULL,
    net_value               DECIMAL(20, 2) NOT NULL,
    depreciated_months      INT           NOT NULL,
    last_depreciation_period VARCHAR(7),
    disposed_at             DATE,
    dispose_type            VARCHAR(24),
    remark                  VARCHAR(500),
    created_at              TIMESTAMP     NOT NULL,
    updated_at              TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_eam_asset_no ON eam_asset (tenant_id, asset_no);
CREATE INDEX idx_eam_asset_category ON eam_asset (tenant_id, category_id);
CREATE INDEX idx_eam_asset_status ON eam_asset (tenant_id, status);
CREATE INDEX idx_eam_asset_department ON eam_asset (tenant_id, department_id);
CREATE INDEX idx_eam_asset_location ON eam_asset (tenant_id, location_id);

CREATE TABLE eam_asset_accessory (
    id         VARCHAR(40)   PRIMARY KEY,
    tenant_id  VARCHAR(32)   NOT NULL,
    asset_id   VARCHAR(40)   NOT NULL,
    name       VARCHAR(128)  NOT NULL,
    spec       VARCHAR(200),
    quantity   INT           NOT NULL,
    unit       VARCHAR(16),
    amount     DECIMAL(20, 2) NOT NULL,
    remark     VARCHAR(500),
    created_at TIMESTAMP     NOT NULL,
    updated_at TIMESTAMP     NOT NULL
);

CREATE INDEX idx_eam_accessory_asset ON eam_asset_accessory (tenant_id, asset_id);

CREATE TABLE eam_asset_event (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    asset_id        VARCHAR(40)  NOT NULL,
    event_type      VARCHAR(24)  NOT NULL,
    event_date      DATE         NOT NULL,
    from_status     VARCHAR(16),
    to_status       VARCHAR(16),
    department_id   VARCHAR(32),
    department_name VARCHAR(64),
    custodian_id    VARCHAR(32),
    custodian_name  VARCHAR(64),
    location_id     VARCHAR(40),
    location_name   VARCHAR(64),
    counterpart     VARCHAR(128),
    amount          DECIMAL(20, 2),
    operator        VARCHAR(64),
    remark          VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL
);

CREATE INDEX idx_eam_event_asset ON eam_asset_event (tenant_id, asset_id, created_at);
CREATE INDEX idx_eam_event_date ON eam_asset_event (tenant_id, event_date);

CREATE TABLE eam_depreciation_run (
    id           VARCHAR(40)   PRIMARY KEY,
    tenant_id    VARCHAR(32)   NOT NULL,
    period_no    VARCHAR(7)    NOT NULL,
    run_at       TIMESTAMP     NOT NULL,
    status       VARCHAR(16)   NOT NULL,
    asset_count  INT           NOT NULL,
    total_amount DECIMAL(20, 2) NOT NULL,
    event_id     VARCHAR(40),
    operator     VARCHAR(64),
    remark       VARCHAR(500),
    created_at   TIMESTAMP     NOT NULL,
    updated_at   TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_eam_depreciation_run_period ON eam_depreciation_run (tenant_id, period_no);

CREATE TABLE eam_depreciation_detail (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    run_id            VARCHAR(40)   NOT NULL,
    asset_id          VARCHAR(40)   NOT NULL,
    asset_no          VARCHAR(40)   NOT NULL,
    asset_name        VARCHAR(128)  NOT NULL,
    category_code     VARCHAR(32)   NOT NULL,
    period_no         VARCHAR(7)    NOT NULL,
    method            VARCHAR(24)   NOT NULL,
    original_cost     DECIMAL(20, 2) NOT NULL,
    net_before        DECIMAL(20, 2) NOT NULL,
    amount            DECIMAL(20, 2) NOT NULL,
    accumulated_after DECIMAL(20, 2) NOT NULL,
    net_after         DECIMAL(20, 2) NOT NULL,
    created_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_eam_depreciation_detail_asset
    ON eam_depreciation_detail (tenant_id, asset_id, period_no);
CREATE INDEX idx_eam_depreciation_detail_run ON eam_depreciation_detail (tenant_id, run_id);

CREATE TABLE eam_inventory_plan (
    id                    VARCHAR(40)   PRIMARY KEY,
    tenant_id             VARCHAR(32)   NOT NULL,
    plan_no               VARCHAR(40)   NOT NULL,
    name                  VARCHAR(128)  NOT NULL,
    start_date            DATE          NOT NULL,
    end_date              DATE          NOT NULL,
    scope_department_id   VARCHAR(32),
    scope_department_name VARCHAR(64),
    owner                 VARCHAR(64),
    status                VARCHAR(16)   NOT NULL,
    task_count            INT           NOT NULL,
    checked_count         INT           NOT NULL,
    gain_count            INT           NOT NULL,
    loss_count            INT           NOT NULL,
    closed_at             TIMESTAMP,
    remark                VARCHAR(500),
    created_at            TIMESTAMP     NOT NULL,
    updated_at            TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_eam_inventory_plan_no ON eam_inventory_plan (tenant_id, plan_no);

CREATE TABLE eam_inventory_task (
    id                      VARCHAR(40)   PRIMARY KEY,
    tenant_id               VARCHAR(32)   NOT NULL,
    plan_id                 VARCHAR(40)   NOT NULL,
    asset_id                VARCHAR(40)   NOT NULL,
    asset_no                VARCHAR(40)   NOT NULL,
    asset_name              VARCHAR(128)  NOT NULL,
    department_name         VARCHAR(64),
    expected_location_id    VARCHAR(40),
    expected_location_name  VARCHAR(64),
    actual_location_id     VARCHAR(40),
    actual_location_name    VARCHAR(64),
    result                  VARCHAR(16)   NOT NULL,
    surplus_name            VARCHAR(128),
    surplus_spec            VARCHAR(200),
    surplus_category_id     VARCHAR(40),
    surplus_original_cost   DECIMAL(20, 2),
    difference_type         VARCHAR(16),
    handled                 BOOLEAN       NOT NULL,
    handler                 VARCHAR(64),
    handled_at              TIMESTAMP,
    remark                  VARCHAR(500),
    checked_at              TIMESTAMP,
    created_at              TIMESTAMP     NOT NULL,
    updated_at              TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_eam_inventory_task_asset
    ON eam_inventory_task (tenant_id, plan_id, asset_id);
CREATE INDEX idx_eam_inventory_task_plan ON eam_inventory_task (tenant_id, plan_id, result);
