-- 丰麟云供应链（FL-SCM-05）需求计划与补货：需求历史与预测（移动平均/指数平滑）、
-- 准确率回算、安全库存与服务水平、补货策略（最小最大/再订货点）、
-- 补货建议与调拨建议、缺料与齐套预警。
-- 面向分销/多仓补货，不重复 MOM 的 MRP 生产排程。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V101__scm_logistics_replenishment_rls.sql
-- 启用并强制行级安全。数量 DECIMAL(20,4)，比率/百分比 DECIMAL(6,2)。

-- ---------------------------------------------------------------- 需求历史

CREATE TABLE scm_demand_history (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    material_id    VARCHAR(40)    NOT NULL,
    material_code  VARCHAR(40)    NOT NULL,
    material_name  VARCHAR(128)   NOT NULL,
    unit           VARCHAR(16)    NOT NULL,
    warehouse_id   VARCHAR(40)    NOT NULL,
    warehouse_name VARCHAR(64),
    period_no      VARCHAR(16)    NOT NULL,
    demand_qty     DECIMAL(20, 4) NOT NULL,
    source_type    VARCHAR(24)    NOT NULL,
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_demand_history
    ON scm_demand_history (tenant_id, material_id, warehouse_id, period_no);
CREATE INDEX idx_scm_demand_history_period ON scm_demand_history (tenant_id, period_no);

-- ---------------------------------------------------------------- 需求预测

CREATE TABLE scm_demand_forecast (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    forecast_no         VARCHAR(40)    NOT NULL,
    period_no           VARCHAR(16)    NOT NULL,
    warehouse_id        VARCHAR(40)    NOT NULL,
    warehouse_name      VARCHAR(64),
    scope               VARCHAR(16)    NOT NULL,
    method              VARCHAR(24)    NOT NULL,
    window_periods      INT            NOT NULL,
    smoothing_alpha     DECIMAL(6, 4)  NOT NULL,
    status              VARCHAR(16)    NOT NULL,
    item_count          INT            NOT NULL,
    total_forecast_qty  DECIMAL(20, 4) NOT NULL,
    avg_accuracy        DECIMAL(6, 2),
    run_by              VARCHAR(64),
    run_at              TIMESTAMP      NOT NULL,
    confirmed_by        VARCHAR(64),
    confirmed_at        TIMESTAMP,
    remark              VARCHAR(500),
    created_at          TIMESTAMP      NOT NULL,
    updated_at          TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_demand_forecast_no ON scm_demand_forecast (tenant_id, forecast_no);
CREATE INDEX idx_scm_demand_forecast_period
    ON scm_demand_forecast (tenant_id, period_no, warehouse_id);

CREATE TABLE scm_demand_forecast_line (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    forecast_id     VARCHAR(40)    NOT NULL,
    line_no         INT            NOT NULL,
    material_id     VARCHAR(40)    NOT NULL,
    material_code   VARCHAR(40)    NOT NULL,
    material_name   VARCHAR(128)   NOT NULL,
    unit            VARCHAR(16)    NOT NULL,
    warehouse_id    VARCHAR(40)    NOT NULL,
    history_avg     DECIMAL(20, 4) NOT NULL,
    forecast_qty    DECIMAL(20, 4) NOT NULL,
    actual_qty      DECIMAL(20, 4),
    absolute_error  DECIMAL(20, 4),
    accuracy_rate   DECIMAL(6, 2),
    recalculated_at TIMESTAMP,
    created_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_demand_forecast_line
    ON scm_demand_forecast_line (tenant_id, forecast_id, material_id, warehouse_id);

-- ---------------------------------------------------------------- 安全库存与服务水平

CREATE TABLE scm_safety_stock_policy (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    material_id     VARCHAR(40)    NOT NULL,
    material_code   VARCHAR(40)    NOT NULL,
    material_name   VARCHAR(128)   NOT NULL,
    unit            VARCHAR(16)    NOT NULL,
    warehouse_id    VARCHAR(40)    NOT NULL,
    warehouse_name  VARCHAR(64),
    service_level   DECIMAL(6, 4)  NOT NULL,
    z_score         DECIMAL(8, 4)  NOT NULL,
    demand_std_dev  DECIMAL(20, 4) NOT NULL,
    lead_time_days  DECIMAL(10, 2) NOT NULL,
    safety_stock    DECIMAL(20, 4) NOT NULL,
    reorder_point   DECIMAL(20, 4) NOT NULL,
    calc_basis      VARCHAR(24)    NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    updated_by      VARCHAR(64),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_safety_stock_policy
    ON scm_safety_stock_policy (tenant_id, material_id, warehouse_id);

-- ---------------------------------------------------------------- 补货策略

CREATE TABLE scm_replenishment_policy (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    policy_no      VARCHAR(40)    NOT NULL,
    material_id    VARCHAR(40)    NOT NULL,
    material_code  VARCHAR(40)    NOT NULL,
    material_name  VARCHAR(128)   NOT NULL,
    unit           VARCHAR(16)    NOT NULL,
    warehouse_id   VARCHAR(40)    NOT NULL,
    warehouse_name VARCHAR(64),
    policy_type    VARCHAR(16)    NOT NULL,
    min_qty        DECIMAL(20, 4) NOT NULL,
    max_qty        DECIMAL(20, 4) NOT NULL,
    reorder_point  DECIMAL(20, 4) NOT NULL,
    order_qty      DECIMAL(20, 4) NOT NULL,
    lead_time_days INT            NOT NULL,
    safety_stock   DECIMAL(20, 4) NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_replenishment_policy_no
    ON scm_replenishment_policy (tenant_id, policy_no);
CREATE UNIQUE INDEX uk_scm_replenishment_policy_key
    ON scm_replenishment_policy (tenant_id, material_id, warehouse_id);

-- ---------------------------------------------------------------- 补货与调拨建议

CREATE TABLE scm_replenishment_suggestion (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    suggestion_no         VARCHAR(40)    NOT NULL,
    period_no             VARCHAR(16)    NOT NULL,
    suggestion_type       VARCHAR(16)    NOT NULL,
    material_id           VARCHAR(40)    NOT NULL,
    material_code         VARCHAR(40)    NOT NULL,
    material_name         VARCHAR(128)   NOT NULL,
    unit                  VARCHAR(16)    NOT NULL,
    warehouse_id          VARCHAR(40)    NOT NULL,
    warehouse_name        VARCHAR(64),
    source_warehouse_id   VARCHAR(40),
    source_warehouse_name VARCHAR(64),
    policy_id             VARCHAR(40),
    policy_type           VARCHAR(16),
    forecast_id           VARCHAR(40),
    current_qty           DECIMAL(20, 4) NOT NULL,
    available_qty         DECIMAL(20, 4) NOT NULL,
    safety_stock          DECIMAL(20, 4) NOT NULL,
    reorder_point         DECIMAL(20, 4) NOT NULL,
    suggested_qty         DECIMAL(20, 4) NOT NULL,
    suggested_date        DATE,
    priority              VARCHAR(16)    NOT NULL,
    status                VARCHAR(16)    NOT NULL,
    reason                VARCHAR(500),
    event_id              VARCHAR(40),
    created_at            TIMESTAMP      NOT NULL,
    updated_at            TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_scm_replenishment_suggestion
    ON scm_replenishment_suggestion (tenant_id, period_no, suggestion_type, material_id,
                                     warehouse_id);
CREATE INDEX idx_scm_replenishment_suggestion_status
    ON scm_replenishment_suggestion (tenant_id, status);

-- ---------------------------------------------------------------- 缺料与齐套预警

CREATE TABLE scm_shortage_alert (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    alert_no       VARCHAR(40)   NOT NULL,
    alert_type     VARCHAR(24)   NOT NULL,
    material_id    VARCHAR(40)   NOT NULL,
    material_code  VARCHAR(40)   NOT NULL,
    material_name  VARCHAR(128)  NOT NULL,
    unit           VARCHAR(16)   NOT NULL,
    warehouse_id   VARCHAR(40)   NOT NULL,
    warehouse_name VARCHAR(64),
    source_type    VARCHAR(24)   NOT NULL,
    source_ref     VARCHAR(40)   NOT NULL,
    required_qty   DECIMAL(20, 4) NOT NULL,
    available_qty  DECIMAL(20, 4) NOT NULL,
    shortage_qty   DECIMAL(20, 4) NOT NULL,
    required_date  DATE,
    kitting_rate   DECIMAL(6, 2) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    event_id       VARCHAR(40),
    detected_at    TIMESTAMP     NOT NULL,
    closed_at      TIMESTAMP,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_shortage_alert_no ON scm_shortage_alert (tenant_id, alert_no);
CREATE INDEX idx_scm_shortage_alert_key
    ON scm_shortage_alert (tenant_id, material_id, warehouse_id, alert_type, status);
