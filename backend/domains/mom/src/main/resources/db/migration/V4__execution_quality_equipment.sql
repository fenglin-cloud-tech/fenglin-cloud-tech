-- 丰麟云制造（FL-MOM）P2 批次一剩余三单元：MOM-02 工单与车间执行、MOM-03 质量管理、
-- MOM-04 设备与 TPM。所有业务表带 tenant_id；PostgreSQL 环境由 V101 启用并强制行级安全。
-- 数量 DECIMAL(20,4)，工时/分钟 DECIMAL(12,2)，百分比 DECIMAL(6,2)。

-- ---------------------------------------------------------------- MOM-02 工单与车间执行

-- 班组：派工的执行组织，归属车间。
CREATE TABLE mom_team (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    plant_id    VARCHAR(40)  NOT NULL,
    workshop_id VARCHAR(40)  NOT NULL,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    leader      VARCHAR(64),
    shift       VARCHAR(16),
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_team_code ON mom_team (tenant_id, code);
CREATE INDEX idx_mom_team_workshop ON mom_team (tenant_id, workshop_id);

-- 工位：派工的具体作业位置，挂在 MOM-01 工作中心下，可绑定班组与设备。
CREATE TABLE mom_workstation (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    plant_id       VARCHAR(40)  NOT NULL,
    workshop_id    VARCHAR(40)  NOT NULL,
    work_center_id VARCHAR(40)  NOT NULL,
    team_id        VARCHAR(40),
    equipment_id   VARCHAR(40),
    code           VARCHAR(32)  NOT NULL,
    name           VARCHAR(128) NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_workstation_code ON mom_workstation (tenant_id, code);
CREATE INDEX idx_mom_workstation_center ON mom_workstation (tenant_id, work_center_id);

-- 派工单：工单工序 → 工位/班组，来源 MOM-01 生产工单与已发布工艺路线。
CREATE TABLE mom_dispatch (
    id                 VARCHAR(40)    PRIMARY KEY,
    tenant_id          VARCHAR(32)    NOT NULL,
    dispatch_no        VARCHAR(40)    NOT NULL,
    order_id           VARCHAR(40)    NOT NULL,
    order_no           VARCHAR(40)    NOT NULL,
    material_id        VARCHAR(40)    NOT NULL,
    material_code      VARCHAR(40)    NOT NULL,
    material_name      VARCHAR(128)   NOT NULL,
    operation_seq      INT            NOT NULL,
    operation_code     VARCHAR(32)    NOT NULL,
    operation_name     VARCHAR(128)   NOT NULL,
    work_center_id     VARCHAR(40)    NOT NULL,
    work_center_code   VARCHAR(32),
    work_center_name   VARCHAR(128),
    workstation_id     VARCHAR(40)    NOT NULL,
    workstation_code   VARCHAR(32)    NOT NULL,
    team_id            VARCHAR(40),
    team_code          VARCHAR(32),
    assigned_to        VARCHAR(64),
    planned_qty        DECIMAL(20, 4) NOT NULL,
    good_qty           DECIMAL(20, 4) NOT NULL,
    defect_qty         DECIMAL(20, 4) NOT NULL,
    run_minutes_per_unit DECIMAL(12, 2) NOT NULL,
    status             VARCHAR(16)    NOT NULL,
    planned_start      TIMESTAMP,
    planned_end        TIMESTAMP,
    dispatched_by      VARCHAR(64),
    dispatched_at      TIMESTAMP,
    started_at         TIMESTAMP,
    completed_at       TIMESTAMP,
    remark             VARCHAR(500),
    created_at         TIMESTAMP      NOT NULL,
    updated_at         TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_dispatch_no ON mom_dispatch (tenant_id, dispatch_no);
CREATE UNIQUE INDEX uk_mom_dispatch_order_op ON mom_dispatch (tenant_id, order_id, operation_seq);
CREATE INDEX idx_mom_dispatch_status ON mom_dispatch (tenant_id, status);

-- 工序报工：良品/不良/返修数量与工时，可关联工位设备与批次。
CREATE TABLE mom_production_report (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    report_no        VARCHAR(40)    NOT NULL,
    dispatch_id      VARCHAR(40)    NOT NULL,
    order_id         VARCHAR(40)    NOT NULL,
    order_no         VARCHAR(40)    NOT NULL,
    operation_seq    INT            NOT NULL,
    operation_code   VARCHAR(32)    NOT NULL,
    operation_name   VARCHAR(128)   NOT NULL,
    workstation_id   VARCHAR(40),
    team_id          VARCHAR(40),
    equipment_id     VARCHAR(40),
    batch_no         VARCHAR(40),
    good_qty         DECIMAL(20, 4) NOT NULL,
    defect_qty       DECIMAL(20, 4) NOT NULL,
    rework_qty       DECIMAL(20, 4) NOT NULL,
    labor_minutes    DECIMAL(12, 2) NOT NULL,
    standard_minutes DECIMAL(12, 2) NOT NULL,
    shift            VARCHAR(16),
    defect_reason    VARCHAR(200),
    reported_by      VARCHAR(64)    NOT NULL,
    reported_at      TIMESTAMP      NOT NULL,
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_report_no ON mom_production_report (tenant_id, report_no);
CREATE INDEX idx_mom_report_order ON mom_production_report (tenant_id, order_id, operation_seq);
CREATE INDEX idx_mom_report_equipment ON mom_production_report (tenant_id, equipment_id, reported_at);

-- 在制 WIP：按工单 + 工序汇总累计投入、良品与待转出数量。
CREATE TABLE mom_wip (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    order_id       VARCHAR(40)    NOT NULL,
    order_no       VARCHAR(40)    NOT NULL,
    operation_seq  INT            NOT NULL,
    operation_code VARCHAR(32)    NOT NULL,
    workstation_id VARCHAR(40),
    batch_no       VARCHAR(40),
    input_qty      DECIMAL(20, 4) NOT NULL,
    good_qty       DECIMAL(20, 4) NOT NULL,
    defect_qty     DECIMAL(20, 4) NOT NULL,
    wip_qty        DECIMAL(20, 4) NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_wip_order_op ON mom_wip (tenant_id, order_id, operation_seq);
CREATE INDEX idx_mom_wip_status ON mom_wip (tenant_id, status);

-- 条码：工单条码 / 批次条码 / 工序条码，供扫码报工与批次追溯。
CREATE TABLE mom_barcode (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    barcode        VARCHAR(64)    NOT NULL,
    barcode_type   VARCHAR(16)    NOT NULL,
    order_id       VARCHAR(40)    NOT NULL,
    order_no       VARCHAR(40)    NOT NULL,
    batch_no       VARCHAR(40),
    operation_seq  INT,
    material_id    VARCHAR(40),
    material_code  VARCHAR(40),
    quantity       DECIMAL(20, 4) NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    printed_at     TIMESTAMP,
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_barcode ON mom_barcode (tenant_id, barcode);
CREATE INDEX idx_mom_barcode_order ON mom_barcode (tenant_id, order_id);

-- 安灯呼叫：设备/物料/质量/工艺/安全异常，分级响应与关闭。
CREATE TABLE mom_andon_call (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    call_no        VARCHAR(40)  NOT NULL,
    order_id       VARCHAR(40),
    order_no       VARCHAR(40),
    dispatch_id    VARCHAR(40),
    workstation_id VARCHAR(40),
    work_center_id VARCHAR(40),
    call_type      VARCHAR(16)  NOT NULL,
    call_level     VARCHAR(8)   NOT NULL,
    description    VARCHAR(500) NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    raised_by      VARCHAR(64),
    raised_at      TIMESTAMP    NOT NULL,
    responded_by   VARCHAR(64),
    responded_at   TIMESTAMP,
    resolved_by    VARCHAR(64),
    resolved_at    TIMESTAMP,
    resolution     VARCHAR(500),
    created_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_andon_no ON mom_andon_call (tenant_id, call_no);
CREATE INDEX idx_mom_andon_status ON mom_andon_call (tenant_id, status);

-- ---------------------------------------------------------------- MOM-03 质量管理

-- 抽样方案：按批量区间给出样本量与允收/拒收数（AQL 简化口径）。
CREATE TABLE mom_sampling_plan (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    plan_no         VARCHAR(40)    NOT NULL,
    name            VARCHAR(128)   NOT NULL,
    inspection_type VARCHAR(16)    NOT NULL,
    lot_size_min    INT            NOT NULL,
    lot_size_max    INT            NOT NULL,
    sample_size     INT            NOT NULL,
    aql             DECIMAL(6, 2)  NOT NULL,
    accept_qty      INT            NOT NULL,
    reject_qty      INT            NOT NULL,
    status          VARCHAR(16)    NOT NULL,
    remark          VARCHAR(500),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_sampling_plan_no ON mom_sampling_plan (tenant_id, plan_no);

-- 检验单：IQC 来料 / IPQC 过程 / OQC 出货，含样本量与判定结果。
CREATE TABLE mom_inspection (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    inspection_no    VARCHAR(40)    NOT NULL,
    inspection_type  VARCHAR(16)    NOT NULL,
    order_id         VARCHAR(40),
    order_no         VARCHAR(40),
    material_id      VARCHAR(40)    NOT NULL,
    material_code    VARCHAR(40)    NOT NULL,
    material_name    VARCHAR(128)   NOT NULL,
    batch_no         VARCHAR(40),
    serial_no        VARCHAR(40),
    sampling_plan_id VARCHAR(40),
    lot_qty          DECIMAL(20, 4) NOT NULL,
    sample_qty       INT            NOT NULL,
    defect_qty       INT            NOT NULL,
    result           VARCHAR(16)    NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    inspector        VARCHAR(64),
    inspected_at     TIMESTAMP,
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_inspection_no ON mom_inspection (tenant_id, inspection_no);
CREATE INDEX idx_mom_inspection_type ON mom_inspection (tenant_id, inspection_type, status);

-- 检验项与判定：测量值/标准值/不良数与单项判定。
CREATE TABLE mom_inspection_item (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    inspection_id  VARCHAR(40)  NOT NULL,
    item_no        INT          NOT NULL,
    item_name      VARCHAR(128) NOT NULL,
    item_type      VARCHAR(16)  NOT NULL,
    standard_value VARCHAR(200),
    measured_value VARCHAR(200),
    sample_qty     INT          NOT NULL,
    defect_qty     INT          NOT NULL,
    result         VARCHAR(16)  NOT NULL,
    remark         VARCHAR(200),
    created_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_inspection_item_no
    ON mom_inspection_item (tenant_id, inspection_id, item_no);

-- 不良处理 NCR：来源检验单，处置方式（返工/返修/报废/退货/让步接收）。
CREATE TABLE mom_ncr (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    ncr_no         VARCHAR(40)    NOT NULL,
    inspection_id  VARCHAR(40),
    inspection_no  VARCHAR(40),
    order_id       VARCHAR(40),
    order_no       VARCHAR(40),
    material_id    VARCHAR(40)    NOT NULL,
    material_code  VARCHAR(40)    NOT NULL,
    material_name  VARCHAR(128)   NOT NULL,
    batch_no       VARCHAR(40),
    defect_qty     DECIMAL(20, 4) NOT NULL,
    defect_type    VARCHAR(16)    NOT NULL,
    defect_desc    VARCHAR(500)   NOT NULL,
    severity       VARCHAR(16)    NOT NULL,
    disposition    VARCHAR(16),
    status         VARCHAR(16)    NOT NULL,
    owner          VARCHAR(64),
    raised_by      VARCHAR(64),
    raised_at      TIMESTAMP      NOT NULL,
    disposed_by    VARCHAR(64),
    disposed_at    TIMESTAMP,
    closed_at      TIMESTAMP,
    remark         VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_ncr_no ON mom_ncr (tenant_id, ncr_no);
CREATE INDEX idx_mom_ncr_status ON mom_ncr (tenant_id, status);

-- 8D 报告：D1~D8 结构化文本，关联 NCR。
CREATE TABLE mom_8d_report (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    report_no     VARCHAR(40)  NOT NULL,
    ncr_id        VARCHAR(40)  NOT NULL,
    ncr_no        VARCHAR(40)  NOT NULL,
    title         VARCHAR(200) NOT NULL,
    team_leader   VARCHAR(64),
    team_members  VARCHAR(500),
    d1_content    VARCHAR(1000),
    d2_content    VARCHAR(1000),
    d3_content    VARCHAR(1000),
    d4_content    VARCHAR(1000),
    d5_content    VARCHAR(1000),
    d6_content    VARCHAR(1000),
    d7_content    VARCHAR(1000),
    d8_content    VARCHAR(1000),
    status        VARCHAR(16)  NOT NULL,
    opened_at     TIMESTAMP    NOT NULL,
    closed_at     TIMESTAMP,
    created_by    VARCHAR(64),
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_8d_no ON mom_8d_report (tenant_id, report_no);
CREATE INDEX idx_mom_8d_ncr ON mom_8d_report (tenant_id, ncr_id);

-- 批次/序列号追溯：生产、消耗、检验、派工事件按批次或序列号串联。
CREATE TABLE mom_traceability (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    trace_no       VARCHAR(40)    NOT NULL,
    trace_type     VARCHAR(16)    NOT NULL,
    ref_no         VARCHAR(64)    NOT NULL,
    order_id       VARCHAR(40),
    order_no       VARCHAR(40),
    material_id    VARCHAR(40),
    material_code  VARCHAR(40),
    operation_seq  INT,
    batch_no       VARCHAR(40),
    serial_no      VARCHAR(40),
    parent_ref     VARCHAR(64),
    event_type     VARCHAR(16)    NOT NULL,
    quantity       DECIMAL(20, 4) NOT NULL,
    occurred_at    TIMESTAMP      NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_trace_no ON mom_traceability (tenant_id, trace_no);
CREATE INDEX idx_mom_trace_batch ON mom_traceability (tenant_id, batch_no);
CREATE INDEX idx_mom_trace_serial ON mom_traceability (tenant_id, serial_no);

-- SPC 控制图数据：子组样本、均值/极差与上下控制限。
CREATE TABLE mom_spc_sample (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    chart_type     VARCHAR(16)    NOT NULL,
    item_name      VARCHAR(128)   NOT NULL,
    material_code  VARCHAR(40),
    batch_no       VARCHAR(40),
    subgroup_no    INT            NOT NULL,
    sample_values  VARCHAR(500)   NOT NULL,
    sample_size    INT            NOT NULL,
    mean_value     DECIMAL(20, 4) NOT NULL,
    range_value    DECIMAL(20, 4) NOT NULL,
    std_dev        DECIMAL(20, 4) NOT NULL,
    ucl            DECIMAL(20, 4) NOT NULL,
    lcl            DECIMAL(20, 4) NOT NULL,
    cl             DECIMAL(20, 4) NOT NULL,
    measured_at    TIMESTAMP      NOT NULL,
    recorded_by    VARCHAR(64),
    created_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_mom_spc_item ON mom_spc_sample (tenant_id, item_name, measured_at);

-- ---------------------------------------------------------------- MOM-04 设备与 TPM

-- 设备台账：仅维护设备运行属性，资产主数据通过 eam_asset_id 关联 EAM，不复制金额/折旧。
CREATE TABLE mom_equipment (
    id                 VARCHAR(40)  PRIMARY KEY,
    tenant_id          VARCHAR(32)  NOT NULL,
    equipment_no       VARCHAR(40)  NOT NULL,
    name               VARCHAR(128) NOT NULL,
    eam_asset_id       VARCHAR(40)  NOT NULL,
    eam_asset_no       VARCHAR(40),
    equipment_type     VARCHAR(24)  NOT NULL,
    model              VARCHAR(128),
    spec               VARCHAR(200),
    plant_id           VARCHAR(40)  NOT NULL,
    work_center_id     VARCHAR(40),
    work_center_code   VARCHAR(32),
    location           VARCHAR(128),
    status             VARCHAR(16)  NOT NULL,
    commissioned_date  DATE,
    remark             VARCHAR(500),
    created_at         TIMESTAMP    NOT NULL,
    updated_at         TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_mom_equipment_no ON mom_equipment (tenant_id, equipment_no);
CREATE UNIQUE INDEX uk_mom_equipment_asset ON mom_equipment (tenant_id, eam_asset_id);

-- 点检/保养计划：按周期生成任务，记录下次到期日。
CREATE TABLE mom_equipment_check_plan (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    plan_no         VARCHAR(40)    NOT NULL,
    equipment_id    VARCHAR(40)    NOT NULL,
    equipment_no    VARCHAR(40)    NOT NULL,
    plan_type       VARCHAR(16)    NOT NULL,
    name            VARCHAR(128)   NOT NULL,
    cycle_days      INT            NOT NULL,
    standard_minutes DECIMAL(12, 2) NOT NULL,
    items           VARCHAR(1000),
    next_due_date   DATE           NOT NULL,
    assignee        VARCHAR(64),
    status          VARCHAR(16)    NOT NULL,
    remark          VARCHAR(500),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_check_plan_no ON mom_equipment_check_plan (tenant_id, plan_no);
CREATE INDEX idx_mom_check_plan_equipment ON mom_equipment_check_plan (tenant_id, equipment_id);

-- 点检/保养任务：计划的一次执行，记录结果、执行人与耗时。
CREATE TABLE mom_equipment_check_task (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    task_no          VARCHAR(40)    NOT NULL,
    plan_id          VARCHAR(40)    NOT NULL,
    equipment_id     VARCHAR(40)    NOT NULL,
    equipment_no     VARCHAR(40)    NOT NULL,
    plan_type        VARCHAR(16)    NOT NULL,
    planned_date     DATE           NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    result           VARCHAR(16),
    executor         VARCHAR(64),
    executed_at      TIMESTAMP,
    consumed_minutes DECIMAL(12, 2),
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_check_task_no ON mom_equipment_check_task (tenant_id, task_no);
CREATE INDEX idx_mom_check_task_equipment ON mom_equipment_check_task (tenant_id, equipment_id, status);

-- 维修工单：故障报修 → 派工维修 → 完工，可回写停机分钟。
CREATE TABLE mom_maintenance_order (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    order_no         VARCHAR(40)    NOT NULL,
    equipment_id     VARCHAR(40)    NOT NULL,
    equipment_no     VARCHAR(40)    NOT NULL,
    maintenance_type VARCHAR(16)    NOT NULL,
    priority         VARCHAR(8)     NOT NULL,
    fault_desc       VARCHAR(500)   NOT NULL,
    status           VARCHAR(16)    NOT NULL,
    reported_by      VARCHAR(64),
    reported_at      TIMESTAMP      NOT NULL,
    assigned_to      VARCHAR(64),
    started_at       TIMESTAMP,
    completed_at     TIMESTAMP,
    downtime_minutes DECIMAL(12, 2) NOT NULL,
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_maintenance_no ON mom_maintenance_order (tenant_id, order_no);
CREATE INDEX idx_mom_maintenance_status ON mom_maintenance_order (tenant_id, status);

-- 备件领用：备件主数据在 SCM，本表只引用 scm_material_id 与编码，不复制物料主数据。
CREATE TABLE mom_spare_part_issue (
    id                   VARCHAR(40)    PRIMARY KEY,
    tenant_id            VARCHAR(32)    NOT NULL,
    issue_no             VARCHAR(40)    NOT NULL,
    maintenance_order_id VARCHAR(40),
    equipment_id         VARCHAR(40)    NOT NULL,
    eam_asset_id         VARCHAR(40),
    scm_material_id      VARCHAR(40)    NOT NULL,
    material_code        VARCHAR(40)    NOT NULL,
    material_name        VARCHAR(128),
    warehouse_id         VARCHAR(40),
    quantity             DECIMAL(20, 4) NOT NULL,
    unit                 VARCHAR(16),
    status               VARCHAR(16)    NOT NULL,
    issued_by            VARCHAR(64),
    issued_at            TIMESTAMP      NOT NULL,
    remark               VARCHAR(500),
    created_at           TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_mom_spare_issue_no ON mom_spare_part_issue (tenant_id, issue_no);
CREATE INDEX idx_mom_spare_issue_equipment ON mom_spare_part_issue (tenant_id, equipment_id);

-- 停机记录：计划/非计划停机，供 OEE 可用率与停机分析。
CREATE TABLE mom_equipment_downtime (
    id                   VARCHAR(40)    PRIMARY KEY,
    tenant_id            VARCHAR(32)    NOT NULL,
    equipment_id         VARCHAR(40)    NOT NULL,
    equipment_no         VARCHAR(40)    NOT NULL,
    maintenance_order_id VARCHAR(40),
    order_id             VARCHAR(40),
    downtime_type        VARCHAR(16)    NOT NULL,
    reason_code          VARCHAR(32)    NOT NULL,
    reason               VARCHAR(200),
    start_at             TIMESTAMP      NOT NULL,
    end_at               TIMESTAMP      NOT NULL,
    minutes              DECIMAL(12, 2) NOT NULL,
    recorded_by          VARCHAR(64),
    recorded_at          TIMESTAMP      NOT NULL,
    remark               VARCHAR(500),
    created_at           TIMESTAMP      NOT NULL
);

CREATE INDEX idx_mom_downtime_equipment ON mom_equipment_downtime (tenant_id, equipment_id, start_at);

-- IoT 采集数据：设备状态/计数/温度等时序点位，供 OEE 与预测性维护使用。
CREATE TABLE mom_iot_reading (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    equipment_id VARCHAR(40)    NOT NULL,
    equipment_no VARCHAR(40),
    metric       VARCHAR(64)    NOT NULL,
    metric_value DECIMAL(20, 4) NOT NULL,
    unit         VARCHAR(16),
    quality      VARCHAR(16)    NOT NULL,
    source       VARCHAR(64),
    collected_at TIMESTAMP      NOT NULL,
    created_at   TIMESTAMP      NOT NULL
);

CREATE INDEX idx_mom_iot_equipment ON mom_iot_reading (tenant_id, equipment_id, collected_at);
