-- 丰麟云资产（FL-EAM-01）P2 批次三扩展：EAM-02 设施与空间。
-- 楼宇/楼层/房间/工位/会议室台账与平面层级、工位分配与占用率、会议室预约规则与冲突校验、
-- 门禁权限与通行记录、访客预约与登记放行、能耗抄表与分摊、物业工单（报修/保洁/安保）。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V101__eam_facility_rls.sql 启用行级安全。
-- 资产折旧仍由 V1 的 eam_asset / eam_depreciation_* 承载，本迁移不重复登记折旧。

-- ---------------------------------------------------------------- 楼宇 / 楼层 / 房间

CREATE TABLE eam_building (
    id         VARCHAR(40)    PRIMARY KEY,
    tenant_id  VARCHAR(32)    NOT NULL,
    code       VARCHAR(32)    NOT NULL,
    name       VARCHAR(128)   NOT NULL,
    address    VARCHAR(200),
    manager    VARCHAR(64),
    area_sqm   DECIMAL(14, 2) NOT NULL,
    status     VARCHAR(16)    NOT NULL,
    remark     VARCHAR(500),
    created_at TIMESTAMP      NOT NULL,
    updated_at TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_eam_building_code ON eam_building (tenant_id, code);
CREATE INDEX idx_eam_building_status ON eam_building (tenant_id, status);

CREATE TABLE eam_floor (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    building_id VARCHAR(40)    NOT NULL,
    code        VARCHAR(32)    NOT NULL,
    name        VARCHAR(128)   NOT NULL,
    floor_no    INT            NOT NULL,
    area_sqm    DECIMAL(14, 2) NOT NULL,
    status      VARCHAR(16)    NOT NULL,
    remark      VARCHAR(500),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_eam_floor_code ON eam_floor (tenant_id, building_id, code);
CREATE INDEX idx_eam_floor_building ON eam_floor (tenant_id, building_id, floor_no);

CREATE TABLE eam_room (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    building_id VARCHAR(40)    NOT NULL,
    floor_id    VARCHAR(40)    NOT NULL,
    code        VARCHAR(32)    NOT NULL,
    name        VARCHAR(128)   NOT NULL,
    room_type   VARCHAR(16)    NOT NULL,
    area_sqm    DECIMAL(14, 2) NOT NULL,
    capacity    INT            NOT NULL,
    status      VARCHAR(16)    NOT NULL,
    remark      VARCHAR(500),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_eam_room_code ON eam_room (tenant_id, code);
CREATE INDEX idx_eam_room_floor ON eam_room (tenant_id, floor_id, room_type);

-- ---------------------------------------------------------------- 工位

CREATE TABLE eam_workstation (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    building_id     VARCHAR(40)  NOT NULL,
    floor_id        VARCHAR(40)  NOT NULL,
    room_id         VARCHAR(40),
    code            VARCHAR(32)  NOT NULL,
    zone_name       VARCHAR(64),
    seat_type       VARCHAR(16)  NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    occupant_id     VARCHAR(64),
    occupant_name   VARCHAR(64),
    department_id   VARCHAR(32),
    department_name VARCHAR(64),
    assigned_at     TIMESTAMP,
    remark          VARCHAR(500),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_eam_workstation_code ON eam_workstation (tenant_id, code);
CREATE INDEX idx_eam_workstation_floor ON eam_workstation (tenant_id, floor_id, status);
CREATE INDEX idx_eam_workstation_occupant ON eam_workstation (tenant_id, occupant_id);

-- ---------------------------------------------------------------- 会议室与预约

CREATE TABLE eam_meeting_room (
    id                    VARCHAR(40)  PRIMARY KEY,
    tenant_id             VARCHAR(32)  NOT NULL,
    building_id           VARCHAR(40)  NOT NULL,
    floor_id              VARCHAR(40)  NOT NULL,
    room_id               VARCHAR(40),
    code                  VARCHAR(32)  NOT NULL,
    name                  VARCHAR(128) NOT NULL,
    capacity              INT          NOT NULL,
    equipment             VARCHAR(200),
    open_time             TIME         NOT NULL,
    close_time            TIME         NOT NULL,
    min_duration_minutes  INT          NOT NULL,
    max_duration_minutes  INT          NOT NULL,
    advance_days          INT          NOT NULL,
    allow_weekend         BOOLEAN      NOT NULL,
    status                VARCHAR(16)  NOT NULL,
    remark                VARCHAR(500),
    created_at            TIMESTAMP    NOT NULL,
    updated_at            TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_eam_meeting_room_code ON eam_meeting_room (tenant_id, code);
CREATE INDEX idx_eam_meeting_room_building ON eam_meeting_room (tenant_id, building_id, status);

CREATE TABLE eam_room_booking (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    meeting_room_id  VARCHAR(40)  NOT NULL,
    room_code        VARCHAR(32)  NOT NULL,
    room_name        VARCHAR(128) NOT NULL,
    building_id      VARCHAR(40)  NOT NULL,
    floor_id         VARCHAR(40),
    title            VARCHAR(160) NOT NULL,
    organizer_id     VARCHAR(64),
    organizer_name   VARCHAR(64),
    department_name  VARCHAR(64),
    booking_date     DATE         NOT NULL,
    start_time       TIME         NOT NULL,
    end_time         TIME         NOT NULL,
    attendee_count   INT          NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    event_id         VARCHAR(40),
    cancel_reason    VARCHAR(200),
    remark           VARCHAR(500),
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE INDEX idx_eam_booking_room_date
    ON eam_room_booking (tenant_id, meeting_room_id, booking_date, status);
CREATE INDEX idx_eam_booking_date ON eam_room_booking (tenant_id, booking_date, status);

-- ---------------------------------------------------------------- 门禁权限与通行记录

CREATE TABLE eam_access_rule (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    subject_type VARCHAR(16)  NOT NULL,
    subject_id   VARCHAR(64)  NOT NULL,
    subject_name VARCHAR(128),
    building_id  VARCHAR(40),
    floor_id     VARCHAR(40),
    zone_name    VARCHAR(64),
    valid_from   DATE,
    valid_to     DATE,
    time_start   TIME,
    time_end     TIME,
    status       VARCHAR(16)  NOT NULL,
    remark       VARCHAR(500),
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE INDEX idx_eam_access_rule_subject ON eam_access_rule (tenant_id, subject_type, subject_id);

CREATE TABLE eam_access_record (
    id           VARCHAR(40)  PRIMARY KEY,
    tenant_id    VARCHAR(32)  NOT NULL,
    subject_type VARCHAR(16)  NOT NULL,
    subject_id   VARCHAR(64)  NOT NULL,
    subject_name VARCHAR(128),
    building_id  VARCHAR(40),
    floor_id     VARCHAR(40),
    device_id    VARCHAR(64)  NOT NULL,
    device_name  VARCHAR(64)  NOT NULL,
    pass_direction VARCHAR(8) NOT NULL,
    result       VARCHAR(16)  NOT NULL,
    reason       VARCHAR(200),
    occurred_at  TIMESTAMP    NOT NULL,
    created_at   TIMESTAMP    NOT NULL
);

CREATE INDEX idx_eam_access_record_time ON eam_access_record (tenant_id, occurred_at);
CREATE INDEX idx_eam_access_record_subject ON eam_access_record (tenant_id, subject_id);

-- ---------------------------------------------------------------- 访客

CREATE TABLE eam_visitor (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    visit_no         VARCHAR(40)  NOT NULL,
    visitor_name     VARCHAR(64)  NOT NULL,
    visitor_phone    VARCHAR(32),
    visitor_company  VARCHAR(128),
    host_id          VARCHAR(64),
    host_name        VARCHAR(64),
    host_department  VARCHAR(64),
    purpose          VARCHAR(200),
    building_id      VARCHAR(40),
    floor_id         VARCHAR(40),
    room_id          VARCHAR(40),
    scheduled_start  TIMESTAMP    NOT NULL,
    scheduled_end    TIMESTAMP    NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    badge_no         VARCHAR(32),
    checked_in_at    TIMESTAMP,
    checked_out_at   TIMESTAMP,
    event_id         VARCHAR(40),
    remark           VARCHAR(500),
    created_at       TIMESTAMP    NOT NULL,
    updated_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_eam_visitor_no ON eam_visitor (tenant_id, visit_no);
CREATE INDEX idx_eam_visitor_status ON eam_visitor (tenant_id, status, scheduled_start);

-- ---------------------------------------------------------------- 能耗抄表与分摊

CREATE TABLE eam_energy_meter (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    meter_no    VARCHAR(40)    NOT NULL,
    name        VARCHAR(128)   NOT NULL,
    meter_type  VARCHAR(16)    NOT NULL,
    building_id VARCHAR(40)    NOT NULL,
    floor_id    VARCHAR(40),
    unit        VARCHAR(16)    NOT NULL,
    unit_price  DECIMAL(10, 4) NOT NULL,
    status      VARCHAR(16)    NOT NULL,
    remark      VARCHAR(500),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_eam_energy_meter_no ON eam_energy_meter (tenant_id, meter_no);
CREATE INDEX idx_eam_energy_meter_building ON eam_energy_meter (tenant_id, building_id, meter_type);

CREATE TABLE eam_energy_reading (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    meter_id         VARCHAR(40)    NOT NULL,
    meter_no         VARCHAR(40)    NOT NULL,
    period_no        VARCHAR(7)     NOT NULL,
    reading_date     DATE           NOT NULL,
    previous_reading DECIMAL(16, 2) NOT NULL,
    current_reading  DECIMAL(16, 2) NOT NULL,
    usage_amount     DECIMAL(16, 2) NOT NULL,
    unit             VARCHAR(16)    NOT NULL,
    reader           VARCHAR(64),
    remark           VARCHAR(500),
    created_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_eam_energy_reading_period
    ON eam_energy_reading (tenant_id, meter_id, period_no);
CREATE INDEX idx_eam_energy_reading_period ON eam_energy_reading (tenant_id, period_no);

CREATE TABLE eam_energy_allocation (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    period_no        VARCHAR(7)     NOT NULL,
    building_id      VARCHAR(40)    NOT NULL,
    building_name    VARCHAR(128)   NOT NULL,
    floor_id         VARCHAR(40),
    floor_name       VARCHAR(128),
    meter_type       VARCHAR(16)    NOT NULL,
    basis            VARCHAR(16)    NOT NULL,
    share_ratio      DECIMAL(8, 6)  NOT NULL,
    usage_amount     DECIMAL(16, 2) NOT NULL,
    allocated_amount DECIMAL(20, 2) NOT NULL,
    created_at       TIMESTAMP      NOT NULL
);

CREATE INDEX idx_eam_energy_allocation_period ON eam_energy_allocation (tenant_id, period_no);

-- ---------------------------------------------------------------- 物业工单

CREATE TABLE eam_facility_work_order (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    order_no      VARCHAR(40)    NOT NULL,
    order_type    VARCHAR(16)    NOT NULL,
    title         VARCHAR(160)   NOT NULL,
    description   VARCHAR(1000)  NOT NULL,
    building_id   VARCHAR(40),
    floor_id      VARCHAR(40),
    room_id       VARCHAR(40),
    location_text VARCHAR(200),
    priority      VARCHAR(16)    NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    reporter_id   VARCHAR(64),
    reporter_name VARCHAR(64),
    assignee_id   VARCHAR(64),
    assignee_name VARCHAR(64),
    vendor        VARCHAR(128),
    submitted_at  TIMESTAMP      NOT NULL,
    accepted_at   TIMESTAMP,
    started_at    TIMESTAMP,
    completed_at  TIMESTAMP,
    closed_at     TIMESTAMP,
    cost          DECIMAL(20, 2),
    rating        INT,
    resolution    VARCHAR(500),
    cancel_reason VARCHAR(200),
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_eam_work_order_no ON eam_facility_work_order (tenant_id, order_no);
CREATE INDEX idx_eam_work_order_status ON eam_facility_work_order (tenant_id, status, priority);
CREATE INDEX idx_eam_work_order_building ON eam_facility_work_order (tenant_id, building_id);
