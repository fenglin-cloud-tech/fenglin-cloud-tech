-- 物流运输闭环 MVP（SCM-V01a/V01b/V02/V03）独立迁移。
-- 交付形态：SCM 宿主扩展包（与 fl-biz-scm 同进程），表前缀 scm_tms_* / scm_freight_*。
-- 硬约束：不新增第二套运单 SoR。运单、轨迹节点、运输异常、结算汇总仍由 SCM-04
-- （scm_shipment / scm_shipment_track / scm_transport_exception / scm_freight_settlement）承载，
-- 本迁移中的 shipment_id 全部为既有 scm_shipment.id 引用，禁止直写运单业务字段。
-- 金额 DECIMAL(20,4)，单价/费率 DECIMAL(20,6)，数量 DECIMAL(20,4)。

-- ---------------------------------------------------------------- SCM-V01a 运输订单

CREATE TABLE scm_tms_order (
    id                    VARCHAR(40)   PRIMARY KEY,
    tenant_id             VARCHAR(32)   NOT NULL,
    order_no              VARCHAR(40)   NOT NULL,
    source_type           VARCHAR(16)   NOT NULL,
    source_ref            VARCHAR(64),
    source_unique_key     VARCHAR(160),
    external_ref          VARCHAR(4000),
    legal_entity_id       VARCHAR(40)   NOT NULL,
    region_id             VARCHAR(40),
    site_id               VARCHAR(40)   NOT NULL,
    customer_id           VARCHAR(40)   NOT NULL,
    customer_name         VARCHAR(128)  NOT NULL,
    contract_id           VARCHAR(40),
    customer_contact_name VARCHAR(64),
    customer_contact_phone VARCHAR(32),
    origin_site_id        VARCHAR(40),
    origin_address        VARCHAR(256)  NOT NULL,
    origin_city           VARCHAR(64)   NOT NULL,
    origin_lat            DECIMAL(10, 6),
    origin_lng            DECIMAL(10, 6),
    origin_contact        VARCHAR(64),
    origin_phone          VARCHAR(32),
    dest_site_id          VARCHAR(40),
    dest_address          VARCHAR(256)  NOT NULL,
    dest_city             VARCHAR(64)   NOT NULL,
    dest_lat              DECIMAL(10, 6),
    dest_lng              DECIMAL(10, 6),
    dest_contact          VARCHAR(64),
    dest_phone            VARCHAR(32),
    required_pickup_at    TIMESTAMP     NOT NULL,
    required_delivery_at  TIMESTAMP     NOT NULL,
    is_timeout_accepted   BOOLEAN       NOT NULL,
    is_temp_controlled    BOOLEAN       NOT NULL,
    temp_min_c            DECIMAL(6, 2),
    temp_max_c            DECIMAL(6, 2),
    freight_mode          VARCHAR(24)   NOT NULL,
    freight_rule_id       VARCHAR(40),
    carrier_id            VARCHAR(40),
    carrier_name          VARCHAR(128),
    lane_id               VARCHAR(40),
    pod_required          BOOLEAN       NOT NULL,
    total_quantity        DECIMAL(20, 4) NOT NULL,
    total_weight          DECIMAL(20, 4) NOT NULL,
    total_volume          DECIMAL(20, 4) NOT NULL,
    package_count         INT           NOT NULL,
    chargeable_weight     DECIMAL(20, 4),
    freight_estimate_amount DECIMAL(20, 4),
    plan_id               VARCHAR(40),
    plan_no               VARCHAR(40),
    shipment_id           VARCHAR(40),
    shipment_no           VARCHAR(40),
    parent_order_id       VARCHAR(40),
    status                VARCHAR(24)   NOT NULL,
    submitted_at          TIMESTAMP,
    confirmed_at          TIMESTAMP,
    confirmed_by          VARCHAR(40),
    dispatched_at         TIMESTAMP,
    delivered_at          TIMESTAMP,
    receiver              VARCHAR(64),
    cancelled_at          TIMESTAMP,
    cancel_reason         VARCHAR(200),
    credit_override_by    VARCHAR(40),
    remark                VARCHAR(500),
    version               INT           NOT NULL,
    created_at            TIMESTAMP     NOT NULL,
    created_by            VARCHAR(40)   NOT NULL,
    updated_at            TIMESTAMP     NOT NULL,
    updated_by            VARCHAR(40)   NOT NULL,
    deleted_at            TIMESTAMP,
    deleted_by            VARCHAR(40)
);

CREATE UNIQUE INDEX uk_scm_tms_order_no ON scm_tms_order (tenant_id, order_no);
CREATE UNIQUE INDEX uk_scm_tms_order_source ON scm_tms_order (tenant_id, source_unique_key);
CREATE INDEX idx_scm_tms_order_site ON scm_tms_order (tenant_id, site_id, status, created_at);
CREATE INDEX idx_scm_tms_order_customer ON scm_tms_order (tenant_id, customer_id, created_at);
CREATE INDEX idx_scm_tms_order_shipment ON scm_tms_order (tenant_id, shipment_id);

CREATE TABLE scm_tms_order_line (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    order_id       VARCHAR(40)   NOT NULL,
    line_no        INT           NOT NULL,
    source_type    VARCHAR(24),
    source_ref     VARCHAR(64),
    material_id    VARCHAR(40),
    material_code  VARCHAR(40)   NOT NULL,
    material_name  VARCHAR(128)  NOT NULL,
    unit           VARCHAR(16)   NOT NULL,
    quantity       DECIMAL(20, 4) NOT NULL,
    unit_weight    DECIMAL(20, 4),
    unit_volume    DECIMAL(20, 4),
    package_count  INT           NOT NULL,
    weight         DECIMAL(20, 4) NOT NULL,
    volume         DECIMAL(20, 4) NOT NULL,
    goods_note     VARCHAR(200),
    temp_required  BOOLEAN       NOT NULL,
    is_split_out   BOOLEAN       NOT NULL,
    created_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_order_line ON scm_tms_order_line (tenant_id, order_id, line_no);

-- ---------------------------------------------------------------- SCM-V01b 调度与派车

CREATE TABLE scm_tms_vehicle (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    vehicle_no        VARCHAR(32)   NOT NULL,
    asset_id          VARCHAR(40),
    vehicle_type      VARCHAR(24)   NOT NULL,
    is_refrigerated   BOOLEAN       NOT NULL,
    temp_min_c        DECIMAL(6, 2),
    temp_max_c        DECIMAL(6, 2),
    rated_weight_kg   DECIMAL(20, 4) NOT NULL,
    rated_volume_m3   DECIMAL(20, 4) NOT NULL,
    max_load_rate     DECIMAL(6, 2)  NOT NULL,
    owner_type        VARCHAR(16)   NOT NULL,
    carrier_id        VARCHAR(40),
    device_id         VARCHAR(64),
    site_id           VARCHAR(40)   NOT NULL,
    status            VARCHAR(16)   NOT NULL,
    next_maintenance_at DATE,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL,
    version           INT           NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_vehicle_no ON scm_tms_vehicle (tenant_id, vehicle_no);
CREATE INDEX idx_scm_tms_vehicle_site ON scm_tms_vehicle (tenant_id, site_id, status);

CREATE TABLE scm_tms_driver_shift (
    id                     VARCHAR(40)   PRIMARY KEY,
    tenant_id              VARCHAR(32)   NOT NULL,
    driver_id              VARCHAR(40)   NOT NULL,
    driver_name            VARCHAR(64)   NOT NULL,
    shift_date             DATE          NOT NULL,
    start_at               TIMESTAMP     NOT NULL,
    end_at                 TIMESTAMP     NOT NULL,
    shift_type             VARCHAR(16)   NOT NULL,
    vehicle_id             VARCHAR(40),
    driver_license_type    VARCHAR(16),
    qualification_valid_to DATE,
    max_driving_minutes    INT           NOT NULL,
    max_continuous_minutes INT           NOT NULL,
    status                 VARCHAR(16)   NOT NULL,
    created_at             TIMESTAMP     NOT NULL,
    updated_at             TIMESTAMP     NOT NULL,
    version                INT           NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_driver_shift
    ON scm_tms_driver_shift (tenant_id, driver_id, shift_date, start_at);
CREATE INDEX idx_scm_tms_driver_shift ON scm_tms_driver_shift (tenant_id, driver_id, shift_date);

CREATE TABLE scm_tms_dispatch (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    dispatch_no        VARCHAR(40)   NOT NULL,
    legal_entity_id    VARCHAR(40)   NOT NULL,
    region_id          VARCHAR(40),
    site_id            VARCHAR(40)   NOT NULL,
    fleet_id           VARCHAR(40),
    dispatch_date      DATE          NOT NULL,
    route_mode         VARCHAR(16)   NOT NULL,
    vehicle_id         VARCHAR(40),
    vehicle_no         VARCHAR(32),
    driver_id          VARCHAR(40),
    driver_name        VARCHAR(64),
    driver_shift_id    VARCHAR(40),
    carrier_id         VARCHAR(40),
    is_outsourced      BOOLEAN       NOT NULL,
    window_start       TIMESTAMP     NOT NULL,
    window_end         TIMESTAMP     NOT NULL,
    planned_distance_km DECIMAL(12, 2),
    actual_distance_km DECIMAL(12, 2),
    planned_minutes    INT,
    driving_minutes    INT,
    idle_minutes       INT,
    waiting_minutes    INT,
    load_weight        DECIMAL(20, 4) NOT NULL,
    load_volume        DECIMAL(20, 4) NOT NULL,
    load_rate          DECIMAL(6, 2)  NOT NULL,
    trip_started_at    TIMESTAMP,
    trip_completed_at  TIMESTAMP,
    start_odometer_km  DECIMAL(12, 2),
    end_odometer_km    DECIMAL(12, 2),
    status             VARCHAR(16)   NOT NULL,
    reassign_count     INT           NOT NULL,
    reassign_log       VARCHAR(4000),
    adjust_log         VARCHAR(4000),
    override_by        VARCHAR(40),
    override_reason    VARCHAR(200),
    cancelled_at       TIMESTAMP,
    cancel_reason      VARCHAR(200),
    remark             VARCHAR(500),
    version            INT           NOT NULL,
    created_at         TIMESTAMP     NOT NULL,
    created_by         VARCHAR(40)   NOT NULL,
    updated_at         TIMESTAMP     NOT NULL,
    updated_by         VARCHAR(40)   NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_dispatch_no ON scm_tms_dispatch (tenant_id, dispatch_no);
CREATE INDEX idx_scm_tms_dispatch_site ON scm_tms_dispatch (tenant_id, site_id, dispatch_date, status);
CREATE INDEX idx_scm_tms_dispatch_driver ON scm_tms_dispatch (tenant_id, driver_id, dispatch_date);

-- 资源占用：车辆/司机按 30 分钟时段占位，唯一键在数据库层兜底并发派车抢同一运力。
CREATE TABLE scm_tms_occupancy (
    id            VARCHAR(40) PRIMARY KEY,
    tenant_id     VARCHAR(32) NOT NULL,
    resource_type VARCHAR(16) NOT NULL,
    resource_id   VARCHAR(40) NOT NULL,
    slot_start    TIMESTAMP   NOT NULL,
    dispatch_id   VARCHAR(40) NOT NULL,
    created_at    TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_occupancy
    ON scm_tms_occupancy (tenant_id, resource_type, resource_id, slot_start);
CREATE INDEX idx_scm_tms_occupancy_dispatch
    ON scm_tms_occupancy (tenant_id, dispatch_id);

CREATE TABLE scm_tms_dispatch_line (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    dispatch_id    VARCHAR(40)   NOT NULL,
    order_id       VARCHAR(40)   NOT NULL,
    order_no       VARCHAR(40)   NOT NULL,
    active_order_key VARCHAR(80),
    line_no        INT           NOT NULL,
    plan_id        VARCHAR(40),
    shipment_id    VARCHAR(40),
    shipment_no    VARCHAR(40),
    pickup_seq     INT           NOT NULL,
    delivery_seq   INT           NOT NULL,
    weight         DECIMAL(20, 4) NOT NULL,
    volume         DECIMAL(20, 4) NOT NULL,
    package_count  INT           NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    created_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_dispatch_line
    ON scm_tms_dispatch_line (tenant_id, dispatch_id, line_no);
-- 在途调度占用键：调度单取消后置空，允许订单重新入池派车（空值不参与唯一约束）。
CREATE UNIQUE INDEX uk_scm_tms_dispatch_order
    ON scm_tms_dispatch_line (tenant_id, active_order_key);

CREATE TABLE scm_tms_route (
    id                     VARCHAR(40)   PRIMARY KEY,
    tenant_id              VARCHAR(32)   NOT NULL,
    dispatch_id            VARCHAR(40)   NOT NULL,
    route_mode             VARCHAR(16)   NOT NULL,
    total_distance_km      DECIMAL(12, 2) NOT NULL,
    total_duration_min     INT           NOT NULL,
    optimize_strategy      VARCHAR(24)   NOT NULL,
    optimize_score         DECIMAL(6, 2),
    optimized_at           TIMESTAMP,
    threshold_deviation_km DECIMAL(8, 2)  NOT NULL,
    created_at             TIMESTAMP     NOT NULL,
    updated_at             TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_route ON scm_tms_route (tenant_id, dispatch_id);

CREATE TABLE scm_tms_route_stop (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    route_id         VARCHAR(40)   NOT NULL,
    seq              INT           NOT NULL,
    stop_type        VARCHAR(16)   NOT NULL,
    order_id         VARCHAR(40),
    address          VARCHAR(256)  NOT NULL,
    city             VARCHAR(64)   NOT NULL,
    lat              DECIMAL(10, 6) NOT NULL,
    lng              DECIMAL(10, 6) NOT NULL,
    planned_arrive_at TIMESTAMP,
    planned_leave_at TIMESTAMP,
    actual_arrive_at TIMESTAMP,
    actual_leave_at  TIMESTAMP,
    geofence_id      VARCHAR(40),
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_route_stop ON scm_tms_route_stop (tenant_id, route_id, seq);

CREATE TABLE scm_tms_segment (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    dispatch_id    VARCHAR(40)   NOT NULL,
    seq            INT           NOT NULL,
    segment_type   VARCHAR(16)   NOT NULL,
    transport_mode VARCHAR(16)   NOT NULL,
    carrier_id     VARCHAR(40),
    vehicle_id     VARCHAR(40),
    driver_id      VARCHAR(40),
    from_stop_seq  INT           NOT NULL,
    to_stop_seq    INT           NOT NULL,
    distance_km    DECIMAL(12, 2) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_segment ON scm_tms_segment (tenant_id, dispatch_id, seq);

-- ---------------------------------------------------------------- SCM-V02 轨迹、围栏、温控

CREATE TABLE scm_tms_position (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    shipment_id     VARCHAR(40),
    dispatch_id     VARCHAR(40),
    vehicle_id      VARCHAR(40),
    vehicle_no      VARCHAR(32),
    device_id       VARCHAR(64),
    seq_no          BIGINT,
    source          VARCHAR(16)   NOT NULL,
    event_time      TIMESTAMP     NOT NULL,
    received_at     TIMESTAMP     NOT NULL,
    lat             DECIMAL(10, 6) NOT NULL,
    lng             DECIMAL(10, 6) NOT NULL,
    speed_kph       DECIMAL(6, 2),
    direction       INT,
    mileage_km      DECIMAL(12, 2),
    acc_on          BOOLEAN,
    is_backfill     BOOLEAN       NOT NULL,
    is_post_delivery BOOLEAN      NOT NULL,
    idempotency_key VARCHAR(160)  NOT NULL,
    raw             VARCHAR(4000),
    created_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_position_key ON scm_tms_position (tenant_id, idempotency_key);
CREATE INDEX idx_scm_tms_position_shipment
    ON scm_tms_position (tenant_id, shipment_id, event_time);
CREATE INDEX idx_scm_tms_position_device ON scm_tms_position (tenant_id, device_id, seq_no);

CREATE TABLE scm_tms_geofence (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    code            VARCHAR(32)   NOT NULL,
    name            VARCHAR(64)   NOT NULL,
    site_id         VARCHAR(40)   NOT NULL,
    fence_type      VARCHAR(16)   NOT NULL,
    purpose         VARCHAR(16)   NOT NULL,
    center_lat      DECIMAL(10, 6),
    center_lng      DECIMAL(10, 6),
    radius_m        INT,
    polygon         VARCHAR(4000),
    priority        INT           NOT NULL,
    alert_on_enter  BOOLEAN       NOT NULL,
    alert_on_exit   BOOLEAN       NOT NULL,
    debounce_minutes INT          NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    version         INT           NOT NULL,
    created_at      TIMESTAMP     NOT NULL,
    created_by      VARCHAR(40)   NOT NULL,
    updated_at      TIMESTAMP     NOT NULL,
    updated_by      VARCHAR(40)   NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_geofence_code ON scm_tms_geofence (tenant_id, code);
CREATE INDEX idx_scm_tms_geofence_site ON scm_tms_geofence (tenant_id, site_id, status);

CREATE TABLE scm_tms_alert (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    shipment_id     VARCHAR(40)   NOT NULL,
    dispatch_id     VARCHAR(40),
    vehicle_id      VARCHAR(40),
    driver_id       VARCHAR(40),
    alert_type      VARCHAR(24)   NOT NULL,
    severity        VARCHAR(16)   NOT NULL,
    geofence_id     VARCHAR(40),
    occurred_at     TIMESTAMP     NOT NULL,
    lat             DECIMAL(10, 6),
    lng             DECIMAL(10, 6),
    threshold_value DECIMAL(12, 4),
    actual_value    DECIMAL(12, 4),
    status          VARCHAR(16)   NOT NULL,
    acked_by        VARCHAR(40),
    acked_at        TIMESTAMP,
    exception_id    VARCHAR(40),
    closed_at       TIMESTAMP,
    dedup_key       VARCHAR(160)  NOT NULL,
    remark          VARCHAR(300),
    version         INT           NOT NULL,
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_alert_dedup ON scm_tms_alert (tenant_id, dedup_key);
CREATE INDEX idx_scm_tms_alert_shipment ON scm_tms_alert (tenant_id, shipment_id, status);

CREATE TABLE scm_tms_temperature (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    shipment_id     VARCHAR(40)   NOT NULL,
    device_id       VARCHAR(64),
    position_id     VARCHAR(40),
    event_time      TIMESTAMP     NOT NULL,
    temperature_c   DECIMAL(6, 2) NOT NULL,
    humidity_pct    DECIMAL(5, 2),
    temp_min_c      DECIMAL(6, 2) NOT NULL,
    temp_max_c      DECIMAL(6, 2) NOT NULL,
    is_excursion    BOOLEAN       NOT NULL,
    is_sampled      BOOLEAN       NOT NULL,
    created_at      TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_tms_temperature
    ON scm_tms_temperature (tenant_id, shipment_id, event_time);
CREATE INDEX idx_scm_tms_temperature_shipment
    ON scm_tms_temperature (tenant_id, shipment_id, event_time);

-- ---------------------------------------------------------------- SCM-V03 计费与对账

CREATE TABLE scm_freight_rule (
    id                  VARCHAR(40)   PRIMARY KEY,
    tenant_id           VARCHAR(32)   NOT NULL,
    rule_code           VARCHAR(40)   NOT NULL,
    rule_name           VARCHAR(128)  NOT NULL,
    rule_version        INT           NOT NULL,
    direction           VARCHAR(16)   NOT NULL,
    party_id            VARCHAR(40)   NOT NULL,
    party_name          VARCHAR(128)  NOT NULL,
    contract_id         VARCHAR(40),
    legal_entity_id     VARCHAR(40)   NOT NULL,
    lane_id             VARCHAR(40),
    transport_mode      VARCHAR(16)   NOT NULL,
    vehicle_type        VARCHAR(24),
    goods_category      VARCHAR(24),
    freight_mode        VARCHAR(24)   NOT NULL,
    stair_mode          VARCHAR(16),
    volume_weight_ratio DECIMAL(10, 2) NOT NULL,
    min_charge          DECIMAL(20, 4) NOT NULL,
    currency            VARCHAR(8)    NOT NULL,
    tax_code            VARCHAR(32)   NOT NULL,
    tax_rate            DECIMAL(8, 6) NOT NULL,
    effective_from      DATE          NOT NULL,
    effective_to        DATE,
    priority            INT           NOT NULL,
    status              VARCHAR(16)   NOT NULL,
    published_at        TIMESTAMP,
    published_by        VARCHAR(40),
    replaced_by_rule_id VARCHAR(40),
    diff_summary        VARCHAR(4000),
    version             INT           NOT NULL,
    created_at          TIMESTAMP     NOT NULL,
    created_by          VARCHAR(40)   NOT NULL,
    updated_at          TIMESTAMP     NOT NULL,
    updated_by          VARCHAR(40)   NOT NULL
);

CREATE UNIQUE INDEX uk_scm_freight_rule_code
    ON scm_freight_rule (tenant_id, rule_code, rule_version);
CREATE INDEX idx_scm_freight_rule_hit
    ON scm_freight_rule (tenant_id, direction, party_id, freight_mode, status, effective_from);

CREATE TABLE scm_freight_rate (
    id          VARCHAR(40)   PRIMARY KEY,
    tenant_id   VARCHAR(32)   NOT NULL,
    rule_id     VARCHAR(40)   NOT NULL,
    seq         INT           NOT NULL,
    lower_bound DECIMAL(20, 4) NOT NULL,
    upper_bound DECIMAL(20, 4),
    unit_price  DECIMAL(20, 6) NOT NULL,
    base_charge DECIMAL(20, 4) NOT NULL,
    rate_unit   VARCHAR(16)   NOT NULL,
    created_at  TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_freight_rate ON scm_freight_rate (tenant_id, rule_id, seq);

CREATE TABLE scm_freight_surcharge (
    id           VARCHAR(40)   PRIMARY KEY,
    tenant_id    VARCHAR(32)   NOT NULL,
    rule_id      VARCHAR(40)   NOT NULL,
    seq          INT           NOT NULL,
    surcharge_type VARCHAR(24) NOT NULL,
    calc_method  VARCHAR(24)   NOT NULL,
    rate         DECIMAL(20, 6) NOT NULL,
    free_minutes INT,
    free_stops   INT,
    min_amount   DECIMAL(20, 4),
    max_amount   DECIMAL(20, 4),
    is_taxable   BOOLEAN       NOT NULL,
    created_at   TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_freight_surcharge
    ON scm_freight_surcharge (tenant_id, rule_id, seq);

CREATE TABLE scm_freight_calc (
    id                    VARCHAR(40)   PRIMARY KEY,
    tenant_id             VARCHAR(32)   NOT NULL,
    calc_no               VARCHAR(40)   NOT NULL,
    calc_unique_key       VARCHAR(120),
    direction             VARCHAR(16)   NOT NULL,
    order_id              VARCHAR(40),
    shipment_id           VARCHAR(40)   NOT NULL,
    dispatch_id           VARCHAR(40),
    party_id              VARCHAR(40)   NOT NULL,
    party_name            VARCHAR(128)  NOT NULL,
    contract_id           VARCHAR(40),
    legal_entity_id       VARCHAR(40)   NOT NULL,
    rule_id               VARCHAR(40)   NOT NULL,
    rule_version          INT           NOT NULL,
    rate_snapshot         VARCHAR(4000) NOT NULL,
    input_snapshot        VARCHAR(4000) NOT NULL,
    bill_date             DATE          NOT NULL,
    actual_weight_kg      DECIMAL(20, 4) NOT NULL,
    volume_m3             DECIMAL(20, 4) NOT NULL,
    chargeable_weight_kg  DECIMAL(20, 4) NOT NULL,
    distance_km           DECIMAL(12, 2),
    base_amount           DECIMAL(20, 4) NOT NULL,
    min_charge_adjust     DECIMAL(20, 4) NOT NULL,
    surcharge_amount      DECIMAL(20, 4) NOT NULL,
    discount_amount       DECIMAL(20, 4) NOT NULL,
    untaxed_amount        DECIMAL(20, 4) NOT NULL,
    tax_rate              DECIMAL(8, 6) NOT NULL,
    tax_amount            DECIMAL(20, 4) NOT NULL,
    total_amount          DECIMAL(20, 4) NOT NULL,
    currency              VARCHAR(8)    NOT NULL,
    status                VARCHAR(16)   NOT NULL,
    calc_source           VARCHAR(24)   NOT NULL,
    confirmed_at          TIMESTAMP,
    confirmed_by          VARCHAR(40),
    void_reason           VARCHAR(200),
    version               INT           NOT NULL,
    created_at            TIMESTAMP     NOT NULL,
    created_by            VARCHAR(40)   NOT NULL,
    updated_at            TIMESTAMP     NOT NULL,
    updated_by            VARCHAR(40)   NOT NULL
);

CREATE UNIQUE INDEX uk_scm_freight_calc_no ON scm_freight_calc (tenant_id, calc_no);
CREATE UNIQUE INDEX uk_scm_freight_calc_shipment
    ON scm_freight_calc (tenant_id, calc_unique_key);
CREATE INDEX idx_scm_freight_calc_bill ON scm_freight_calc (tenant_id, bill_date, status);

CREATE TABLE scm_freight_calc_line (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    calc_id        VARCHAR(40)   NOT NULL,
    seq            INT           NOT NULL,
    line_type      VARCHAR(32)   NOT NULL,
    surcharge_id   VARCHAR(40),
    description    VARCHAR(200)  NOT NULL,
    quantity       DECIMAL(20, 4),
    unit           VARCHAR(16),
    unit_price     DECIMAL(20, 6),
    rate           DECIMAL(20, 6),
    amount         DECIMAL(20, 4) NOT NULL,
    formula        VARCHAR(300)  NOT NULL,
    is_taxable     BOOLEAN       NOT NULL,
    created_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_freight_calc_line ON scm_freight_calc_line (tenant_id, calc_id, seq);

CREATE TABLE scm_freight_recon (
    id               VARCHAR(40)   PRIMARY KEY,
    tenant_id        VARCHAR(32)   NOT NULL,
    recon_no         VARCHAR(40)   NOT NULL,
    direction        VARCHAR(16)   NOT NULL,
    party_id         VARCHAR(40)   NOT NULL,
    party_name       VARCHAR(128)  NOT NULL,
    legal_entity_id  VARCHAR(40)   NOT NULL,
    period_start     DATE          NOT NULL,
    period_end       DATE          NOT NULL,
    currency         VARCHAR(8)    NOT NULL,
    line_count       INT           NOT NULL,
    matched_count    INT           NOT NULL,
    diff_count       INT           NOT NULL,
    our_amount       DECIMAL(20, 4) NOT NULL,
    party_amount     DECIMAL(20, 4) NOT NULL,
    variance_amount  DECIMAL(20, 4) NOT NULL,
    variance_rate    DECIMAL(8, 6) NOT NULL,
    write_off_amount DECIMAL(20, 4) NOT NULL,
    status           VARCHAR(16)   NOT NULL,
    post_status      VARCHAR(24)   NOT NULL,
    ar_ref           VARCHAR(64),
    ap_ref           VARCHAR(64),
    settlement_id    VARCHAR(40),
    import_batch_id  VARCHAR(64),
    confirmed_at     TIMESTAMP,
    confirmed_by     VARCHAR(40),
    dispute_reason   VARCHAR(500),
    version          INT           NOT NULL,
    created_at       TIMESTAMP     NOT NULL,
    created_by       VARCHAR(40)   NOT NULL,
    updated_at       TIMESTAMP     NOT NULL,
    updated_by       VARCHAR(40)   NOT NULL
);

CREATE UNIQUE INDEX uk_scm_freight_recon_no ON scm_freight_recon (tenant_id, recon_no);
CREATE INDEX idx_scm_freight_recon_party
    ON scm_freight_recon (tenant_id, direction, party_id, status);

CREATE TABLE scm_freight_recon_line (
    id                 VARCHAR(40)   PRIMARY KEY,
    tenant_id          VARCHAR(32)   NOT NULL,
    recon_id           VARCHAR(40)   NOT NULL,
    line_key           VARCHAR(120)  NOT NULL,
    calc_id            VARCHAR(40),
    shipment_id        VARCHAR(40),
    shipment_no        VARCHAR(40),
    external_waybill_no VARCHAR(64),
    ship_date          DATE,
    our_amount         DECIMAL(20, 4) NOT NULL,
    party_amount       DECIMAL(20, 4),
    diff_amount        DECIMAL(20, 4) NOT NULL,
    diff_type          VARCHAR(24)   NOT NULL,
    resolution         VARCHAR(24)   NOT NULL,
    resolution_note    VARCHAR(300),
    attachment_refs    VARCHAR(2000),
    resolved_by        VARCHAR(40),
    resolved_at        TIMESTAMP,
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_scm_freight_recon_line
    ON scm_freight_recon_line (tenant_id, recon_id, line_key);
CREATE INDEX idx_scm_freight_recon_line_res
    ON scm_freight_recon_line (tenant_id, recon_id, resolution);
