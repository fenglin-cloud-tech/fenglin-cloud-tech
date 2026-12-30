-- 丰麟云制造 MOM-V01 制造成本核算扩展包（EXT(MOM)）：
-- 标准成本、实际成本归集（料/工/费）、在制品与完工结转、价差/量差、成本还原。
-- 只新增扩展表，不 ALTER 宿主内核表；所有业务表带 tenant_id，
-- PostgreSQL 环境由 V105__mom_mfg_costing_rls.sql 启用并强制行级安全。
-- 金额 DECIMAL(20,4)，费率/单价 DECIMAL(20,6)，数量 DECIMAL(20,4)。

-- ---------------------------------------------------------------- 标准成本

-- 标准成本头：物料 + 工厂 + 期间 + 版本，金额按成本要素汇总。
CREATE TABLE mom_cost_standard (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    standard_no     VARCHAR(40)    NOT NULL,
    material_id     VARCHAR(40)    NOT NULL,
    material_code   VARCHAR(40)    NOT NULL,
    material_name   VARCHAR(128)   NOT NULL,
    plant_id        VARCHAR(40)    NOT NULL,
    period_no       VARCHAR(7)     NOT NULL,
    version         INT            NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    source          VARCHAR(16)    NOT NULL,
    base_qty        DECIMAL(20, 4) NOT NULL,
    material_cost   DECIMAL(20, 4) NOT NULL,
    labor_cost      DECIMAL(20, 4) NOT NULL,
    overhead_cost   DECIMAL(20, 4) NOT NULL,
    total_cost      DECIMAL(20, 4) NOT NULL,
    currency        VARCHAR(8)     NOT NULL,
    description     VARCHAR(200),
    created_by      VARCHAR(64),
    released_by     VARCHAR(64),
    released_at     TIMESTAMP,
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_cost_standard_version
    ON mom_cost_standard (tenant_id, material_id, plant_id, period_no, version);
CREATE INDEX idx_mom_cost_standard_lookup
    ON mom_cost_standard (tenant_id, material_id, plant_id, period_no, status);

-- 标准成本行：MATERIAL 为组件耗用，LABOR/OVERHEAD 为工序工时与费率。
CREATE TABLE mom_cost_standard_line (
    id                      VARCHAR(40)    PRIMARY KEY,
    tenant_id               VARCHAR(32)    NOT NULL,
    standard_id             VARCHAR(40)    NOT NULL,
    line_no                 INT            NOT NULL,
    element                 VARCHAR(16)    NOT NULL,
    cost_object             VARCHAR(16)    NOT NULL,
    component_material_id   VARCHAR(40),
    component_material_code VARCHAR(40),
    operation_seq           INT,
    operation_code          VARCHAR(32),
    work_center_id          VARCHAR(40),
    quantity                DECIMAL(20, 4) NOT NULL,
    rate                    DECIMAL(20, 6) NOT NULL,
    amount                  DECIMAL(20, 4) NOT NULL,
    unit                    VARCHAR(16),
    remark                  VARCHAR(200),
    created_at              TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_cost_standard_line_no
    ON mom_cost_standard_line (tenant_id, standard_id, line_no);
CREATE INDEX idx_mom_cost_standard_line_std
    ON mom_cost_standard_line (tenant_id, standard_id);

-- ---------------------------------------------------------------- 实际成本归集

-- 工单成本归集：料/工/费按来源单据幂等，来源可为 SCM 领料、薪酬、费用分配或手工。
CREATE TABLE mom_cost_collect (
    id                      VARCHAR(40)    PRIMARY KEY,
    tenant_id               VARCHAR(32)    NOT NULL,
    collect_no              VARCHAR(40)    NOT NULL,
    order_id                VARCHAR(40)    NOT NULL,
    order_no                VARCHAR(40)    NOT NULL,
    material_id             VARCHAR(40)    NOT NULL,
    material_code           VARCHAR(40)    NOT NULL,
    plant_id                VARCHAR(40)    NOT NULL,
    period_no               VARCHAR(7)     NOT NULL,
    element                 VARCHAR(16)    NOT NULL,
    source_type             VARCHAR(24)    NOT NULL,
    source_ref              VARCHAR(64)    NOT NULL,
    component_material_id   VARCHAR(40),
    component_material_code VARCHAR(40),
    quantity                DECIMAL(20, 4) NOT NULL,
    unit                    VARCHAR(16),
    rate                    DECIMAL(20, 6) NOT NULL,
    amount                  DECIMAL(20, 4) NOT NULL,
    currency                VARCHAR(8)     NOT NULL,
    collected_by            VARCHAR(64),
    collected_at            TIMESTAMP      NOT NULL,
    remark                  VARCHAR(500),
    created_at              TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_cost_collect_source
    ON mom_cost_collect (tenant_id, order_id, element, source_type, source_ref);
CREATE INDEX idx_mom_cost_collect_period
    ON mom_cost_collect (tenant_id, period_no, order_id);

-- ---------------------------------------------------------------- 成本结算

-- 成本结算批次：按期间 + 工厂运行，汇总实际/标准/差异/结转/期末在制。
CREATE TABLE mom_cost_run (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    run_no             VARCHAR(40)    NOT NULL,
    period_no          VARCHAR(7)     NOT NULL,
    plant_id           VARCHAR(40),
    status             VARCHAR(16)    NOT NULL,
    order_count        INT            NOT NULL,
    total_actual       DECIMAL(20, 4) NOT NULL,
    total_standard     DECIMAL(20, 4) NOT NULL,
    total_variance     DECIMAL(20, 4) NOT NULL,
    total_transferred  DECIMAL(20, 4) NOT NULL,
    total_closing_wip  DECIMAL(20, 4) NOT NULL,
    currency           VARCHAR(8)     NOT NULL,
    run_by             VARCHAR(64)    NOT NULL,
    run_at             TIMESTAMP      NOT NULL,
    remark             VARCHAR(500)
);

CREATE UNIQUE INDEX uk_mom_cost_run_no ON mom_cost_run (tenant_id, run_no);
CREATE INDEX idx_mom_cost_run_period ON mom_cost_run (tenant_id, period_no, plant_id);

-- 工单结算：实际成本、标准成本、结转成本、期末在制与差异汇总。
CREATE TABLE mom_cost_settlement (
    id                     VARCHAR(40)    PRIMARY KEY,
    tenant_id              VARCHAR(32)    NOT NULL,
    run_id                 VARCHAR(40)    NOT NULL,
    order_id               VARCHAR(40)    NOT NULL,
    order_no               VARCHAR(40)    NOT NULL,
    material_id            VARCHAR(40)    NOT NULL,
    material_code          VARCHAR(40)    NOT NULL,
    plant_id               VARCHAR(40)    NOT NULL,
    period_no              VARCHAR(7)     NOT NULL,
    order_qty              DECIMAL(20, 4) NOT NULL,
    completed_qty          DECIMAL(20, 4) NOT NULL,
    opening_wip            DECIMAL(20, 4) NOT NULL,
    opening_material       DECIMAL(20, 4) NOT NULL,
    opening_labor          DECIMAL(20, 4) NOT NULL,
    opening_overhead       DECIMAL(20, 4) NOT NULL,
    opening_material_qty   DECIMAL(20, 4) NOT NULL,
    opening_labor_qty      DECIMAL(20, 4) NOT NULL,
    opening_overhead_qty   DECIMAL(20, 4) NOT NULL,
    actual_material        DECIMAL(20, 4) NOT NULL,
    actual_labor           DECIMAL(20, 4) NOT NULL,
    actual_overhead        DECIMAL(20, 4) NOT NULL,
    actual_material_qty    DECIMAL(20, 4) NOT NULL,
    actual_labor_qty       DECIMAL(20, 4) NOT NULL,
    actual_overhead_qty    DECIMAL(20, 4) NOT NULL,
    actual_total           DECIMAL(20, 4) NOT NULL,
    standard_material      DECIMAL(20, 4) NOT NULL,
    standard_labor         DECIMAL(20, 4) NOT NULL,
    standard_overhead      DECIMAL(20, 4) NOT NULL,
    standard_total         DECIMAL(20, 4) NOT NULL,
    transferred_material   DECIMAL(20, 4) NOT NULL,
    transferred_labor      DECIMAL(20, 4) NOT NULL,
    transferred_overhead   DECIMAL(20, 4) NOT NULL,
    transferred_cost       DECIMAL(20, 4) NOT NULL,
    closing_wip            DECIMAL(20, 4) NOT NULL,
    closing_material       DECIMAL(20, 4) NOT NULL,
    closing_labor          DECIMAL(20, 4) NOT NULL,
    closing_overhead       DECIMAL(20, 4) NOT NULL,
    closing_material_qty   DECIMAL(20, 4) NOT NULL,
    closing_labor_qty      DECIMAL(20, 4) NOT NULL,
    closing_overhead_qty   DECIMAL(20, 4) NOT NULL,
    unit_cost              DECIMAL(20, 4) NOT NULL,
    variance_total         DECIMAL(20, 4) NOT NULL,
    standard_id            VARCHAR(40),
    status                 VARCHAR(16)    NOT NULL,
    created_at             TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_cost_settlement_order
    ON mom_cost_settlement (tenant_id, run_id, order_id);
CREATE INDEX idx_mom_cost_settlement_period
    ON mom_cost_settlement (tenant_id, period_no, order_id);

-- 成本差异：价差/量差（材料）、工资率/效率差异（人工）、耗费/产量差异（制造费用）。
CREATE TABLE mom_cost_variance (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    settlement_id   VARCHAR(40)    NOT NULL,
    run_id          VARCHAR(40)    NOT NULL,
    order_id        VARCHAR(40)    NOT NULL,
    order_no        VARCHAR(40)    NOT NULL,
    period_no       VARCHAR(7)     NOT NULL,
    element         VARCHAR(16)    NOT NULL,
    variance_type   VARCHAR(16)    NOT NULL,
    actual_qty      DECIMAL(20, 4),
    standard_qty    DECIMAL(20, 4),
    actual_rate     DECIMAL(20, 6),
    standard_rate   DECIMAL(20, 6),
    amount          DECIMAL(20, 4) NOT NULL,
    favorable       BOOLEAN        NOT NULL,
    remark          VARCHAR(200),
    created_at      TIMESTAMP      NOT NULL
);

CREATE INDEX idx_mom_cost_variance_order
    ON mom_cost_variance (tenant_id, order_id, period_no);
CREATE INDEX idx_mom_cost_variance_settlement
    ON mom_cost_variance (tenant_id, settlement_id);

-- 在制品余额：按工单 + 期间滚动，上期期末自动成为下期期初（跨期结转）。
CREATE TABLE mom_wip_balance (
    id                     VARCHAR(40)    PRIMARY KEY,
    tenant_id              VARCHAR(32)    NOT NULL,
    order_id               VARCHAR(40)    NOT NULL,
    order_no               VARCHAR(40)    NOT NULL,
    material_id            VARCHAR(40)    NOT NULL,
    material_code          VARCHAR(40)    NOT NULL,
    plant_id               VARCHAR(40)    NOT NULL,
    period_no              VARCHAR(7)     NOT NULL,
    opening_wip            DECIMAL(20, 4) NOT NULL,
    opening_material       DECIMAL(20, 4) NOT NULL,
    opening_labor          DECIMAL(20, 4) NOT NULL,
    opening_overhead       DECIMAL(20, 4) NOT NULL,
    opening_material_qty   DECIMAL(20, 4) NOT NULL,
    opening_labor_qty      DECIMAL(20, 4) NOT NULL,
    opening_overhead_qty   DECIMAL(20, 4) NOT NULL,
    current_material       DECIMAL(20, 4) NOT NULL,
    current_labor          DECIMAL(20, 4) NOT NULL,
    current_overhead       DECIMAL(20, 4) NOT NULL,
    current_material_qty   DECIMAL(20, 4) NOT NULL,
    current_labor_qty      DECIMAL(20, 4) NOT NULL,
    current_overhead_qty   DECIMAL(20, 4) NOT NULL,
    current_total          DECIMAL(20, 4) NOT NULL,
    transferred_material   DECIMAL(20, 4) NOT NULL,
    transferred_labor      DECIMAL(20, 4) NOT NULL,
    transferred_overhead   DECIMAL(20, 4) NOT NULL,
    transferred_cost       DECIMAL(20, 4) NOT NULL,
    closing_wip            DECIMAL(20, 4) NOT NULL,
    closing_material       DECIMAL(20, 4) NOT NULL,
    closing_labor          DECIMAL(20, 4) NOT NULL,
    closing_overhead       DECIMAL(20, 4) NOT NULL,
    closing_material_qty   DECIMAL(20, 4) NOT NULL,
    closing_labor_qty      DECIMAL(20, 4) NOT NULL,
    closing_overhead_qty   DECIMAL(20, 4) NOT NULL,
    status                 VARCHAR(16)    NOT NULL,
    run_id                 VARCHAR(40),
    updated_at             TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_wip_balance_order_period
    ON mom_wip_balance (tenant_id, order_id, period_no);
CREATE INDEX idx_mom_wip_balance_period
    ON mom_wip_balance (tenant_id, period_no, plant_id);
