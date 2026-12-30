-- 施工进度计量（PM-V01 工程进度计量与产值结算）：
-- 工程量清单、WBS 进度填报、形象进度、月度计量、变更签证、分包计量与结算。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V101__construction_progress_rls.sql 启用行级安全。
-- 金额 DECIMAL(20,2)，工程量 DECIMAL(18,4)，比例 DECIMAL(8,4)（小数口径，0.05 = 5%）。

-- ---------------------------------------------------------------- 工程量清单

CREATE TABLE pm_boq_item (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    project_id         VARCHAR(40)    NOT NULL,
    wbs_id             VARCHAR(40),
    item_code          VARCHAR(40)    NOT NULL,
    name               VARCHAR(160)   NOT NULL,
    unit               VARCHAR(16)    NOT NULL,
    contract_quantity  DECIMAL(18, 4) NOT NULL,
    unit_price         DECIMAL(20, 2) NOT NULL,
    amount             DECIMAL(20, 2) NOT NULL,
    change_quantity    DECIMAL(18, 4) NOT NULL,
    measured_quantity  DECIMAL(18, 4) NOT NULL,
    status             VARCHAR(16)    NOT NULL,
    remark             VARCHAR(500),
    created_by         VARCHAR(64),
    created_at         TIMESTAMP      NOT NULL,
    updated_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_boq_code ON pm_boq_item (tenant_id, project_id, item_code);
CREATE INDEX idx_pm_boq_project ON pm_boq_item (tenant_id, project_id, wbs_id);

-- ---------------------------------------------------------------- 进度填报与形象进度

CREATE TABLE pm_wbs_progress_report (
    id                 VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    project_id         VARCHAR(40)  NOT NULL,
    wbs_id             VARCHAR(40)  NOT NULL,
    period_no          VARCHAR(7)   NOT NULL,
    reported_percent   DECIMAL(8, 4) NOT NULL,
    cumulative_percent DECIMAL(8, 4) NOT NULL,
    description        VARCHAR(500),
    status             VARCHAR(16)  NOT NULL,
    reporter_id        VARCHAR(64),
    reporter_name      VARCHAR(64),
    approver           VARCHAR(64),
    submitted_at       TIMESTAMP,
    approved_at        TIMESTAMP,
    reject_reason      VARCHAR(500),
    created_at         TIMESTAMP    NOT NULL,
    updated_at         TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_pm_wbs_progress_period
    ON pm_wbs_progress_report (tenant_id, project_id, wbs_id, period_no);
CREATE INDEX idx_pm_wbs_progress_project
    ON pm_wbs_progress_report (tenant_id, project_id, period_no, status);

CREATE TABLE pm_visual_progress (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    project_id      VARCHAR(40)  NOT NULL,
    period_no       VARCHAR(7)   NOT NULL,
    milestone_id    VARCHAR(40),
    node_name       VARCHAR(160) NOT NULL,
    planned_percent DECIMAL(8, 4) NOT NULL,
    actual_percent  DECIMAL(8, 4) NOT NULL,
    description     VARCHAR(500),
    status          VARCHAR(16)  NOT NULL,
    reporter_id     VARCHAR(64),
    reporter_name   VARCHAR(64),
    confirmed_by    VARCHAR(64),
    confirmed_at    TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_pm_visual_progress_node
    ON pm_visual_progress (tenant_id, project_id, period_no, node_name);
CREATE INDEX idx_pm_visual_progress_project
    ON pm_visual_progress (tenant_id, project_id, period_no, status);

-- ---------------------------------------------------------------- 变更签证

CREATE TABLE pm_change_order (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    project_id        VARCHAR(40)    NOT NULL,
    change_no         VARCHAR(40)    NOT NULL,
    change_type       VARCHAR(16)    NOT NULL,
    title             VARCHAR(200)   NOT NULL,
    reason            VARCHAR(1000),
    boq_item_id       VARCHAR(40),
    quantity_delta    DECIMAL(18, 4) NOT NULL,
    amount            DECIMAL(20, 2) NOT NULL,
    measured_quantity DECIMAL(18, 4) NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    requester_id      VARCHAR(64),
    requester_name    VARCHAR(64),
    approver          VARCHAR(64),
    decided_at        TIMESTAMP,
    decision_note     VARCHAR(500),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_change_order_no ON pm_change_order (tenant_id, change_no);
CREATE INDEX idx_pm_change_order_project
    ON pm_change_order (tenant_id, project_id, status);

-- ---------------------------------------------------------------- 月度计量

CREATE TABLE pm_measurement_sheet (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    project_id       VARCHAR(40)    NOT NULL,
    contract_id      VARCHAR(40),
    sheet_no         VARCHAR(40)    NOT NULL,
    period_no        VARCHAR(7)     NOT NULL,
    measurement_date DATE,
    boq_amount       DECIMAL(20, 2) NOT NULL,
    change_amount    DECIMAL(20, 2) NOT NULL,
    gross_amount     DECIMAL(20, 2) NOT NULL,
    retention_rate   DECIMAL(8, 4)  NOT NULL,
    retention_amount DECIMAL(20, 2) NOT NULL,
    payable_amount   DECIMAL(20, 2) NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    submitted_by     VARCHAR(64),
    submitted_at     TIMESTAMP,
    approved_by      VARCHAR(64),
    approved_at      TIMESTAMP,
    reject_reason    VARCHAR(500),
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

-- 同一项目同一计量期只允许一张计量单：重复计量在数据库层直接阻断。
CREATE UNIQUE INDEX uk_pm_measurement_period
    ON pm_measurement_sheet (tenant_id, project_id, period_no);
CREATE UNIQUE INDEX uk_pm_measurement_no ON pm_measurement_sheet (tenant_id, sheet_no);
CREATE INDEX idx_pm_measurement_project
    ON pm_measurement_sheet (tenant_id, project_id, status);

CREATE TABLE pm_measurement_line (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    sheet_id            VARCHAR(40)    NOT NULL,
    project_id          VARCHAR(40)    NOT NULL,
    boq_item_id         VARCHAR(40)    NOT NULL,
    change_order_id     VARCHAR(40),
    source_type         VARCHAR(16)    NOT NULL,
    line_key            VARCHAR(80)    NOT NULL,
    current_quantity    DECIMAL(18, 4) NOT NULL,
    cumulative_quantity DECIMAL(18, 4) NOT NULL,
    unit_price          DECIMAL(20, 2) NOT NULL,
    amount              DECIMAL(20, 2) NOT NULL,
    remark              VARCHAR(500),
    created_at          TIMESTAMP      NOT NULL
);

-- line_key 对 BOQ 行为 BOQ:{boqItemId}，对变更行为 CHANGE:{changeOrderId}，
-- 保证同一计量单内同一清单项/签证不重复计量。
CREATE UNIQUE INDEX uk_pm_measurement_line_key
    ON pm_measurement_line (tenant_id, sheet_id, line_key);
CREATE INDEX idx_pm_measurement_line_sheet
    ON pm_measurement_line (tenant_id, sheet_id);
CREATE INDEX idx_pm_measurement_line_boq
    ON pm_measurement_line (tenant_id, boq_item_id);

-- ---------------------------------------------------------------- 分包合同、计量与结算

CREATE TABLE pm_subcontract (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    project_id      VARCHAR(40)    NOT NULL,
    subcontract_no  VARCHAR(40)    NOT NULL,
    contract_id     VARCHAR(40),
    supplier_id     VARCHAR(40),
    supplier_name   VARCHAR(160)   NOT NULL,
    name            VARCHAR(160)   NOT NULL,
    contract_amount DECIMAL(20, 2) NOT NULL,
    retention_rate  DECIMAL(8, 4)  NOT NULL,
    measured_amount DECIMAL(20, 2) NOT NULL,
    settled_amount  DECIMAL(20, 2) NOT NULL,
    signed_on       DATE,
    status          VARCHAR(16)    NOT NULL,
    remark          VARCHAR(500),
    created_by      VARCHAR(64),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_subcontract_no ON pm_subcontract (tenant_id, subcontract_no);
CREATE INDEX idx_pm_subcontract_project
    ON pm_subcontract (tenant_id, project_id, status);

CREATE TABLE pm_subcontract_measurement (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    project_id       VARCHAR(40)    NOT NULL,
    subcontract_id   VARCHAR(40)    NOT NULL,
    measure_no       VARCHAR(40)    NOT NULL,
    period_no        VARCHAR(7)     NOT NULL,
    quantity         DECIMAL(18, 4) NOT NULL,
    amount           DECIMAL(20, 2) NOT NULL,
    retention_amount DECIMAL(20, 2) NOT NULL,
    payable_amount   DECIMAL(20, 2) NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    measured_on      DATE,
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

-- 同一分包合同同一计量期只允许一次计量，重复计量返回 409。
CREATE UNIQUE INDEX uk_pm_sub_measure_period
    ON pm_subcontract_measurement (tenant_id, subcontract_id, period_no);
CREATE UNIQUE INDEX uk_pm_sub_measure_no
    ON pm_subcontract_measurement (tenant_id, measure_no);
CREATE INDEX idx_pm_sub_measure_subcontract
    ON pm_subcontract_measurement (tenant_id, subcontract_id, status);

CREATE TABLE pm_subcontract_settlement (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    project_id       VARCHAR(40)    NOT NULL,
    subcontract_id   VARCHAR(40)    NOT NULL,
    settlement_no    VARCHAR(40)    NOT NULL,
    period_no        VARCHAR(7)     NOT NULL,
    amount           DECIMAL(20, 2) NOT NULL,
    deduction_amount DECIMAL(20, 2) NOT NULL,
    retention_rate   DECIMAL(8, 4)  NOT NULL,
    retention_amount DECIMAL(20, 2) NOT NULL,
    payable_amount   DECIMAL(20, 2) NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    confirmed_by     VARCHAR(64),
    confirmed_at     TIMESTAMP,
    remark           VARCHAR(500),
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_sub_settle_period
    ON pm_subcontract_settlement (tenant_id, subcontract_id, period_no);
CREATE UNIQUE INDEX uk_pm_sub_settle_no
    ON pm_subcontract_settlement (tenant_id, settlement_no);
CREATE INDEX idx_pm_sub_settle_subcontract
    ON pm_subcontract_settlement (tenant_id, subcontract_id, status);
