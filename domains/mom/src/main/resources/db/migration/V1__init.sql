-- 丰麟云制造（FL-MOM）P2 批次一：MOM-05 工艺与 BOM、MOM-01 生产计划与排程。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V100__mom_rls.sql 启用并强制行级安全。
-- 数量 DECIMAL(20,4)，工时/分钟 DECIMAL(12,2)，百分比 DECIMAL(6,2)。

-- ---------------------------------------------------------------- 主数据（工厂/车间/工作中心/物料）

CREATE TABLE mom_plant (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    address    VARCHAR(200),
    manager    VARCHAR(64),
    status     VARCHAR(16)  NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_plant_code ON mom_plant (tenant_id, code);

CREATE TABLE mom_workshop (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    plant_id   VARCHAR(40)  NOT NULL,
    plant_code VARCHAR(32),
    code       VARCHAR(32)  NOT NULL,
    name       VARCHAR(128) NOT NULL,
    manager    VARCHAR(64),
    status     VARCHAR(16)  NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_workshop_code ON mom_workshop (tenant_id, code);
CREATE INDEX idx_mom_workshop_plant ON mom_workshop (tenant_id, plant_id);

CREATE TABLE mom_work_center (
    id                        VARCHAR(40)  PRIMARY KEY,
    tenant_id                 VARCHAR(32)  NOT NULL,
    plant_id                  VARCHAR(40)  NOT NULL,
    workshop_id               VARCHAR(40)  NOT NULL,
    workshop_code             VARCHAR(32),
    code                      VARCHAR(32)  NOT NULL,
    name                      VARCHAR(128) NOT NULL,
    capacity_minutes_per_day  DECIMAL(12, 2) NOT NULL,
    efficiency                DECIMAL(6, 2)  NOT NULL,
    status                    VARCHAR(16)  NOT NULL,
    created_at                TIMESTAMP    NOT NULL,
    updated_at                TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_work_center_code ON mom_work_center (tenant_id, code);
CREATE INDEX idx_mom_work_center_workshop ON mom_work_center (tenant_id, workshop_id);

CREATE TABLE mom_work_center_calendar (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    work_center_id    VARCHAR(40)    NOT NULL,
    calendar_date     DATE           NOT NULL,
    available_minutes DECIMAL(12, 2) NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    remark            VARCHAR(200),
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_calendar_date
    ON mom_work_center_calendar (tenant_id, work_center_id, calendar_date);

CREATE TABLE mom_material (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    code              VARCHAR(40)    NOT NULL,
    name              VARCHAR(128)   NOT NULL,
    spec              VARCHAR(128),
    unit              VARCHAR(16)    NOT NULL,
    category          VARCHAR(24)    NOT NULL,
    material_type     VARCHAR(8)     NOT NULL,
    source_type       VARCHAR(8)     NOT NULL,
    scm_material_id   VARCHAR(40),
    planning_strategy VARCHAR(8)     NOT NULL,
    lead_days         INT            NOT NULL,
    safety_stock      DECIMAL(20, 4) NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    created_at        TIMESTAMP      NOT NULL,
    updated_at        TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_material_code ON mom_material (tenant_id, code);
CREATE INDEX idx_mom_material_type ON mom_material (tenant_id, material_type);

-- 库存/在途快照：可来源于 SCM 只读内部接口同步，也可在本域维护。
CREATE TABLE mom_inventory (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    material_id    VARCHAR(40)    NOT NULL,
    material_code  VARCHAR(40)    NOT NULL,
    plant_id       VARCHAR(40)    NOT NULL,
    warehouse_id   VARCHAR(40),
    on_hand_qty    DECIMAL(20, 4) NOT NULL,
    in_transit_qty DECIMAL(20, 4) NOT NULL,
    safety_stock   DECIMAL(20, 4) NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_inventory_material
    ON mom_inventory (tenant_id, material_id, plant_id, warehouse_id);

-- 单号序列：按租户 + 前缀递增，保证单号可读且并发安全。
CREATE TABLE mom_code_sequence (
    tenant_id  VARCHAR(32) NOT NULL,
    prefix     VARCHAR(16) NOT NULL,
    next_value INT         NOT NULL,
    PRIMARY KEY (tenant_id, prefix)
);

-- ---------------------------------------------------------------- MOM-05 工艺与 BOM

CREATE TABLE mom_bom (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    bom_no         VARCHAR(40)    NOT NULL,
    material_id    VARCHAR(40)    NOT NULL,
    material_code  VARCHAR(40)    NOT NULL,
    material_name  VARCHAR(128)   NOT NULL,
    version        INT            NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    base_qty       DECIMAL(20, 4) NOT NULL,
    plant_id       VARCHAR(40),
    effective_from DATE,
    effective_to   DATE,
    description    VARCHAR(500),
    created_by     VARCHAR(64),
    released_by    VARCHAR(64),
    released_at    TIMESTAMP,
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_bom_material_version ON mom_bom (tenant_id, material_id, version);
CREATE UNIQUE INDEX uk_mom_bom_no ON mom_bom (tenant_id, bom_no);
CREATE INDEX idx_mom_bom_status ON mom_bom (tenant_id, status);

CREATE TABLE mom_bom_line (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    bom_id                VARCHAR(40)    NOT NULL,
    line_no               INT            NOT NULL,
    component_material_id VARCHAR(40)    NOT NULL,
    component_code        VARCHAR(40)    NOT NULL,
    component_name        VARCHAR(128)   NOT NULL,
    unit                  VARCHAR(16)    NOT NULL,
    quantity              DECIMAL(20, 4) NOT NULL,
    loss_rate             DECIMAL(6, 2)  NOT NULL,
    substitute_group      VARCHAR(40),
    substitute_rank       INT            NOT NULL,
    remark                VARCHAR(200),
    created_at            TIMESTAMP      NOT NULL,
    updated_at            TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_bom_line_no ON mom_bom_line (tenant_id, bom_id, line_no);
CREATE INDEX idx_mom_bom_line_bom ON mom_bom_line (tenant_id, bom_id);

CREATE TABLE mom_routing (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    routing_no     VARCHAR(40)  NOT NULL,
    material_id    VARCHAR(40)  NOT NULL,
    material_code  VARCHAR(40)  NOT NULL,
    material_name  VARCHAR(128) NOT NULL,
    version        INT          NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    plant_id       VARCHAR(40),
    effective_from DATE,
    effective_to   DATE,
    description    VARCHAR(500),
    created_by     VARCHAR(64),
    released_by    VARCHAR(64),
    released_at    TIMESTAMP,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_routing_material_version
    ON mom_routing (tenant_id, material_id, version);
CREATE UNIQUE INDEX uk_mom_routing_no ON mom_routing (tenant_id, routing_no);

CREATE TABLE mom_routing_operation (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    routing_id            VARCHAR(40)    NOT NULL,
    seq_no                INT            NOT NULL,
    operation_code        VARCHAR(32)    NOT NULL,
    name                  VARCHAR(128)   NOT NULL,
    work_center_id        VARCHAR(40)    NOT NULL,
    work_center_code      VARCHAR(32)    NOT NULL,
    work_center_name      VARCHAR(128)   NOT NULL,
    setup_minutes         DECIMAL(12, 2) NOT NULL,
    run_minutes_per_unit  DECIMAL(12, 2) NOT NULL,
    queue_minutes         DECIMAL(12, 2) NOT NULL,
    description           VARCHAR(500),
    created_at            TIMESTAMP      NOT NULL,
    updated_at            TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_routing_op_seq ON mom_routing_operation (tenant_id, routing_id, seq_no);
CREATE INDEX idx_mom_routing_op_center ON mom_routing_operation (tenant_id, work_center_id);

CREATE TABLE mom_operation_parameter (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    operation_id VARCHAR(40)  NOT NULL,
    param_key    VARCHAR(64)  NOT NULL,
    param_value  VARCHAR(200) NOT NULL,
    unit         VARCHAR(16),
    remark       VARCHAR(200),
    created_at   TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_operation_param
    ON mom_operation_parameter (tenant_id, operation_id, param_key);

CREATE TABLE mom_ecn (
    id                 VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    ecn_no             VARCHAR(40)  NOT NULL,
    title              VARCHAR(200) NOT NULL,
    change_reason      VARCHAR(500),
    change_type        VARCHAR(16)  NOT NULL,
    material_id        VARCHAR(40)  NOT NULL,
    material_code      VARCHAR(40)  NOT NULL,
    material_name      VARCHAR(128) NOT NULL,
    target_bom_id      VARCHAR(40),
    target_routing_id  VARCHAR(40),
    status             VARCHAR(16)  NOT NULL,
    effective_date     DATE,
    submitted_by       VARCHAR(64),
    submitted_at       TIMESTAMP,
    approved_by        VARCHAR(64),
    approved_at        TIMESTAMP,
    reject_reason      VARCHAR(500),
    effective_at       TIMESTAMP,
    created_by         VARCHAR(64),
    created_at         TIMESTAMP    NOT NULL,
    updated_at         TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_ecn_no ON mom_ecn (tenant_id, ecn_no);
CREATE INDEX idx_mom_ecn_status ON mom_ecn (tenant_id, status);

CREATE TABLE mom_ecn_line (
    id                     VARCHAR(40)    PRIMARY KEY,
    tenant_id              VARCHAR(32)    NOT NULL,
    ecn_id                 VARCHAR(40)    NOT NULL,
    line_no                INT            NOT NULL,
    change_action          VARCHAR(16)    NOT NULL,
    bom_line_id            VARCHAR(40),
    component_material_id  VARCHAR(40),
    component_code         VARCHAR(40),
    component_name         VARCHAR(128),
    unit                   VARCHAR(16),
    quantity               DECIMAL(20, 4),
    loss_rate              DECIMAL(6, 2),
    substitute_group       VARCHAR(40),
    substitute_rank        INT,
    remark                 VARCHAR(200),
    created_at             TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_ecn_line_no ON mom_ecn_line (tenant_id, ecn_id, line_no);

-- ---------------------------------------------------------------- MOM-01 生产计划与排程

CREATE TABLE mom_mps (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    mps_no      VARCHAR(40)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    plant_id    VARCHAR(40)  NOT NULL,
    period      VARCHAR(16)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    remark      VARCHAR(500),
    created_by  VARCHAR(64),
    released_by VARCHAR(64),
    released_at TIMESTAMP,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_mps_no ON mom_mps (tenant_id, mps_no);

CREATE TABLE mom_mps_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    mps_id        VARCHAR(40)    NOT NULL,
    line_no       INT            NOT NULL,
    material_id   VARCHAR(40)    NOT NULL,
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    unit          VARCHAR(16)    NOT NULL,
    demand_date   DATE           NOT NULL,
    quantity      DECIMAL(20, 4) NOT NULL,
    priority      INT            NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    remark        VARCHAR(200)
);

CREATE UNIQUE INDEX uk_mom_mps_line_no ON mom_mps_line (tenant_id, mps_id, line_no);
CREATE INDEX idx_mom_mps_line_date ON mom_mps_line (tenant_id, demand_date);

CREATE TABLE mom_mrp_run (
    id                  VARCHAR(40)  PRIMARY KEY,
    tenant_id           VARCHAR(32)  NOT NULL,
    run_no              VARCHAR(40)  NOT NULL,
    mps_id              VARCHAR(40)  NOT NULL,
    plant_id            VARCHAR(40)  NOT NULL,
    status              VARCHAR(16)  NOT NULL,
    run_at              TIMESTAMP    NOT NULL,
    run_by              VARCHAR(64),
    demand_count        INT          NOT NULL,
    planned_order_count INT          NOT NULL,
    remark              VARCHAR(500)
);

CREATE UNIQUE INDEX uk_mom_mrp_run_no ON mom_mrp_run (tenant_id, run_no);

CREATE TABLE mom_mrp_demand (
    id                    VARCHAR(40)    PRIMARY KEY,
    tenant_id             VARCHAR(32)    NOT NULL,
    run_id                VARCHAR(40)    NOT NULL,
    level                 INT            NOT NULL,
    material_id           VARCHAR(40)    NOT NULL,
    material_code         VARCHAR(40)    NOT NULL,
    material_name         VARCHAR(128)   NOT NULL,
    unit                  VARCHAR(16)    NOT NULL,
    gross_requirement     DECIMAL(20, 4) NOT NULL,
    on_hand_qty           DECIMAL(20, 4) NOT NULL,
    in_transit_qty        DECIMAL(20, 4) NOT NULL,
    safety_stock          DECIMAL(20, 4) NOT NULL,
    net_requirement       DECIMAL(20, 4) NOT NULL,
    planned_order_qty     DECIMAL(20, 4) NOT NULL,
    planned_start_date    DATE,
    planned_release_date  DATE,
    source_type           VARCHAR(16)    NOT NULL,
    parent_material_code  VARCHAR(40),
    bom_id                VARCHAR(40),
    created_at            TIMESTAMP      NOT NULL
);

CREATE INDEX idx_mom_mrp_demand_run ON mom_mrp_demand (tenant_id, run_id, level);

CREATE TABLE mom_planned_order (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    run_id         VARCHAR(40)    NOT NULL,
    order_no       VARCHAR(40)    NOT NULL,
    material_id    VARCHAR(40)    NOT NULL,
    material_code  VARCHAR(40)    NOT NULL,
    material_name  VARCHAR(128)   NOT NULL,
    unit           VARCHAR(16)    NOT NULL,
    order_type     VARCHAR(8)     NOT NULL,
    quantity       DECIMAL(20, 4) NOT NULL,
    start_date     DATE           NOT NULL,
    due_date       DATE           NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    source_type    VARCHAR(16)    NOT NULL,
    source_ref     VARCHAR(40),
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_planned_order_no ON mom_planned_order (tenant_id, order_no);
CREATE INDEX idx_mom_planned_order_run ON mom_planned_order (tenant_id, run_id);

CREATE TABLE mom_capacity_load (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    plant_id          VARCHAR(40)    NOT NULL,
    work_center_id    VARCHAR(40)    NOT NULL,
    work_center_code  VARCHAR(32)    NOT NULL,
    work_center_name  VARCHAR(128)   NOT NULL,
    load_date         DATE           NOT NULL,
    required_minutes  DECIMAL(12, 2) NOT NULL,
    available_minutes DECIMAL(12, 2) NOT NULL,
    load_rate         DECIMAL(6, 2)  NOT NULL,
    source_type       VARCHAR(16)    NOT NULL,
    source_ref        VARCHAR(40),
    created_at        TIMESTAMP      NOT NULL
);

CREATE INDEX idx_mom_capacity_load_date
    ON mom_capacity_load (tenant_id, plant_id, load_date);

CREATE TABLE mom_schedule (
    id                VARCHAR(40)    PRIMARY KEY,
    tenant_id         VARCHAR(32)    NOT NULL,
    schedule_no       VARCHAR(40)    NOT NULL,
    plant_id          VARCHAR(40)    NOT NULL,
    order_id          VARCHAR(40),
    order_no          VARCHAR(40)    NOT NULL,
    material_id       VARCHAR(40)    NOT NULL,
    material_code     VARCHAR(40)    NOT NULL,
    material_name     VARCHAR(128)   NOT NULL,
    operation_seq     INT            NOT NULL,
    operation_code    VARCHAR(32)    NOT NULL,
    operation_name    VARCHAR(128)   NOT NULL,
    work_center_id    VARCHAR(40)    NOT NULL,
    work_center_code  VARCHAR(32)    NOT NULL,
    work_center_name  VARCHAR(128)   NOT NULL,
    planned_start     TIMESTAMP      NOT NULL,
    planned_end       TIMESTAMP      NOT NULL,
    required_minutes  DECIMAL(12, 2) NOT NULL,
    priority          INT            NOT NULL,
    status            VARCHAR(16)    NOT NULL,
    created_at        TIMESTAMP      NOT NULL
);

CREATE INDEX idx_mom_schedule_no ON mom_schedule (tenant_id, schedule_no);
CREATE INDEX idx_mom_schedule_order ON mom_schedule (tenant_id, order_no);

CREATE TABLE mom_production_order (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    order_no           VARCHAR(40)    NOT NULL,
    material_id        VARCHAR(40)    NOT NULL,
    material_code      VARCHAR(40)    NOT NULL,
    material_name      VARCHAR(128)   NOT NULL,
    unit               VARCHAR(16)    NOT NULL,
    plant_id           VARCHAR(40)    NOT NULL,
    quantity           DECIMAL(20, 4) NOT NULL,
    status             VARCHAR(16)    NOT NULL,
    planned_start_date DATE,
    planned_end_date   DATE,
    source_type        VARCHAR(16)    NOT NULL,
    source_ref         VARCHAR(40),
    mps_id             VARCHAR(40),
    mrp_run_id         VARCHAR(40),
    planned_order_id   VARCHAR(40),
    released_by        VARCHAR(64),
    released_at        TIMESTAMP,
    closed_at          TIMESTAMP,
    remark             VARCHAR(500),
    created_at         TIMESTAMP      NOT NULL,
    updated_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_production_order_no ON mom_production_order (tenant_id, order_no);
CREATE INDEX idx_mom_production_order_status ON mom_production_order (tenant_id, status);

CREATE TABLE mom_production_order_line (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    order_id      VARCHAR(40)    NOT NULL,
    line_no       INT            NOT NULL,
    line_type     VARCHAR(16)    NOT NULL,
    material_id   VARCHAR(40)    NOT NULL,
    material_code VARCHAR(40)    NOT NULL,
    material_name VARCHAR(128)   NOT NULL,
    unit          VARCHAR(16)    NOT NULL,
    required_qty  DECIMAL(20, 4) NOT NULL,
    issued_qty    DECIMAL(20, 4) NOT NULL,
    operation_seq INT,
    remark        VARCHAR(200)
);

CREATE UNIQUE INDEX uk_mom_order_line_no
    ON mom_production_order_line (tenant_id, order_id, line_no);
