-- 协同办公（FL-OAC-03）行政服务：用车申请与派车（车辆/司机/里程）、
-- 门禁与访客（只引用 EAM-02 访客/门禁 id，不复制设施台账）、
-- 办公用品领用与出库（只引用 SCM 库存与物料，不写 SCM 表）、
-- 食堂订餐与餐补、宿舍分配、行政费用申请与报销归集、行政服务台（服务目录与工单）。
-- 所有业务表均带 tenant_id，PostgreSQL 环境由 V102__oac_admin_rls.sql 启用行级安全。

CREATE TABLE oac_admin_vehicle (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    plate_no   VARCHAR(32)  NOT NULL,
    model      VARCHAR(64),
    seats      INT          NOT NULL,
    status     VARCHAR(16)  NOT NULL,
    remark     VARCHAR(500),
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_vehicle_plate
    ON oac_admin_vehicle (tenant_id, plate_no);

CREATE TABLE oac_admin_driver (
    id           VARCHAR(40) PRIMARY KEY,
    tenant_id    VARCHAR(32) NOT NULL,
    name         VARCHAR(64) NOT NULL,
    phone        VARCHAR(32),
    license_no   VARCHAR(64) NOT NULL,
    license_type VARCHAR(16),
    status       VARCHAR(16) NOT NULL,
    created_at   TIMESTAMP   NOT NULL,
    updated_at   TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_driver_license
    ON oac_admin_driver (tenant_id, license_no);

CREATE TABLE oac_admin_vehicle_request (
    id              VARCHAR(40)  PRIMARY KEY,
    tenant_id       VARCHAR(32)  NOT NULL,
    request_no      VARCHAR(40)  NOT NULL,
    applicant_id    VARCHAR(32)  NOT NULL,
    applicant_name  VARCHAR(64),
    department_id   VARCHAR(32),
    purpose         VARCHAR(500) NOT NULL,
    origin          VARCHAR(200),
    destination     VARCHAR(200) NOT NULL,
    passenger_count INT          NOT NULL,
    start_time      TIMESTAMP    NOT NULL,
    end_time        TIMESTAMP    NOT NULL,
    status          VARCHAR(16)  NOT NULL,
    approver_id     VARCHAR(32),
    approver_name   VARCHAR(64),
    approved_at     TIMESTAMP,
    reject_reason   VARCHAR(500),
    vehicle_id      VARCHAR(40),
    vehicle_plate   VARCHAR(32),
    driver_id       VARCHAR(40),
    driver_name     VARCHAR(64),
    start_mileage   DECIMAL(12, 1),
    end_mileage     DECIMAL(12, 1),
    distance        DECIMAL(12, 1),
    dispatched_at   TIMESTAMP,
    returned_at     TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_vehicle_request_no
    ON oac_admin_vehicle_request (tenant_id, request_no);
CREATE INDEX idx_oac_admin_vehicle_request_status
    ON oac_admin_vehicle_request (tenant_id, status, start_time);
CREATE INDEX idx_oac_admin_vehicle_request_applicant
    ON oac_admin_vehicle_request (tenant_id, applicant_id, status);

CREATE TABLE oac_admin_visitor (
    id             VARCHAR(40)  PRIMARY KEY,
    tenant_id      VARCHAR(32)  NOT NULL,
    visit_no       VARCHAR(40)  NOT NULL,
    visitor_name   VARCHAR(64)  NOT NULL,
    company        VARCHAR(128),
    phone          VARCHAR(32),
    host_id        VARCHAR(32)  NOT NULL,
    host_name      VARCHAR(64),
    purpose        VARCHAR(500),
    visit_start    TIMESTAMP    NOT NULL,
    visit_end      TIMESTAMP    NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    eam_visit_id   VARCHAR(64),
    approver_id    VARCHAR(32),
    approver_name  VARCHAR(64),
    approved_at    TIMESTAMP,
    reject_reason  VARCHAR(500),
    checked_in_at  TIMESTAMP,
    checked_out_at TIMESTAMP,
    remark         VARCHAR(500),
    created_at     TIMESTAMP    NOT NULL,
    updated_at     TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_visitor_no
    ON oac_admin_visitor (tenant_id, visit_no);
CREATE INDEX idx_oac_admin_visitor_status
    ON oac_admin_visitor (tenant_id, status, visit_start);

CREATE TABLE oac_admin_access_pass (
    id             VARCHAR(40) PRIMARY KEY,
    tenant_id      VARCHAR(32) NOT NULL,
    visitor_id     VARCHAR(40) NOT NULL,
    pass_no        VARCHAR(40) NOT NULL,
    gate_id        VARCHAR(64) NOT NULL,
    area           VARCHAR(128),
    valid_from     TIMESTAMP   NOT NULL,
    valid_to       TIMESTAMP   NOT NULL,
    status         VARCHAR(16) NOT NULL,
    eam_access_id  VARCHAR(64),
    issued_by      VARCHAR(32),
    issued_by_name VARCHAR(64),
    issued_at      TIMESTAMP   NOT NULL,
    revoked_by     VARCHAR(32),
    revoked_at     TIMESTAMP,
    remark         VARCHAR(500),
    created_at     TIMESTAMP   NOT NULL,
    updated_at     TIMESTAMP   NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_access_pass_no
    ON oac_admin_access_pass (tenant_id, pass_no);
CREATE INDEX idx_oac_admin_access_pass_visitor
    ON oac_admin_access_pass (tenant_id, visitor_id, status);

CREATE TABLE oac_admin_supply_item (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    code              VARCHAR(32)   NOT NULL,
    name              VARCHAR(128)  NOT NULL,
    category          VARCHAR(32),
    unit              VARCHAR(16)   NOT NULL,
    unit_price        DECIMAL(14, 2) NOT NULL,
    scm_material_code VARCHAR(64),
    safety_stock      INT           NOT NULL,
    status            VARCHAR(16)   NOT NULL,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_supply_item_code
    ON oac_admin_supply_item (tenant_id, code);

CREATE TABLE oac_admin_supply_request (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    request_no     VARCHAR(40)   NOT NULL,
    requester_id   VARCHAR(32)   NOT NULL,
    requester_name VARCHAR(64),
    department_id  VARCHAR(32),
    purpose        VARCHAR(500),
    status         VARCHAR(16)   NOT NULL,
    total_quantity INT           NOT NULL,
    total_amount   DECIMAL(14, 2) NOT NULL,
    approver_id    VARCHAR(32),
    approver_name  VARCHAR(64),
    approved_at    TIMESTAMP,
    reject_reason  VARCHAR(500),
    issued_at      TIMESTAMP,
    warehouse_id   VARCHAR(64),
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_supply_request_no
    ON oac_admin_supply_request (tenant_id, request_no);
CREATE INDEX idx_oac_admin_supply_request_status
    ON oac_admin_supply_request (tenant_id, status, created_at);

CREATE TABLE oac_admin_supply_request_line (
    id              VARCHAR(40)   PRIMARY KEY,
    tenant_id       VARCHAR(32)   NOT NULL,
    request_id      VARCHAR(40)   NOT NULL,
    item_id         VARCHAR(40)   NOT NULL,
    item_code       VARCHAR(32)   NOT NULL,
    item_name       VARCHAR(128)  NOT NULL,
    unit            VARCHAR(16)   NOT NULL,
    quantity        INT           NOT NULL,
    issued_quantity INT           NOT NULL,
    unit_price      DECIMAL(14, 2) NOT NULL,
    amount          DECIMAL(14, 2) NOT NULL,
    warehouse_id    VARCHAR(64),
    scm_stock_ref   VARCHAR(64)
);

CREATE INDEX idx_oac_admin_supply_line_request
    ON oac_admin_supply_request_line (tenant_id, request_id);

CREATE TABLE oac_admin_supply_issue (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    issue_no       VARCHAR(40)   NOT NULL,
    request_id     VARCHAR(40)   NOT NULL,
    request_no     VARCHAR(40)   NOT NULL,
    warehouse_id   VARCHAR(64),
    total_quantity INT           NOT NULL,
    amount         DECIMAL(14, 2) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    issued_by      VARCHAR(32),
    issued_by_name VARCHAR(64),
    issued_at      TIMESTAMP     NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_supply_issue_no
    ON oac_admin_supply_issue (tenant_id, issue_no);
CREATE UNIQUE INDEX uk_oac_admin_supply_issue_request
    ON oac_admin_supply_issue (tenant_id, request_id);

CREATE TABLE oac_admin_meal_menu (
    id         VARCHAR(40)   PRIMARY KEY,
    tenant_id  VARCHAR(32)   NOT NULL,
    menu_date  DATE          NOT NULL,
    meal_type  VARCHAR(16)   NOT NULL,
    items      VARCHAR(500)  NOT NULL,
    price      DECIMAL(10, 2) NOT NULL,
    cutoff_time VARCHAR(5)   NOT NULL,
    status     VARCHAR(16)   NOT NULL,
    created_at TIMESTAMP     NOT NULL,
    updated_at TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_meal_menu_slot
    ON oac_admin_meal_menu (tenant_id, menu_date, meal_type);

CREATE TABLE oac_admin_meal_order (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    order_no       VARCHAR(40)   NOT NULL,
    menu_id        VARCHAR(40)   NOT NULL,
    menu_date      DATE          NOT NULL,
    meal_type      VARCHAR(16)   NOT NULL,
    user_id        VARCHAR(32)   NOT NULL,
    user_name      VARCHAR(64),
    department_id  VARCHAR(32),
    quantity       INT           NOT NULL,
    unit_price     DECIMAL(10, 2) NOT NULL,
    amount         DECIMAL(10, 2) NOT NULL,
    subsidy_amount DECIMAL(10, 2) NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_meal_order_no
    ON oac_admin_meal_order (tenant_id, order_no);
CREATE INDEX idx_oac_admin_meal_order_date
    ON oac_admin_meal_order (tenant_id, menu_date, meal_type, status);
CREATE INDEX idx_oac_admin_meal_order_user
    ON oac_admin_meal_order (tenant_id, user_id, menu_date);

CREATE TABLE oac_admin_meal_subsidy (
    id            VARCHAR(40)   PRIMARY KEY,
    tenant_id     VARCHAR(32)   NOT NULL,
    period        VARCHAR(7)    NOT NULL,
    user_id       VARCHAR(32)   NOT NULL,
    user_name     VARCHAR(64),
    department_id VARCHAR(32),
    order_count   INT           NOT NULL,
    meal_count    INT           NOT NULL,
    amount        DECIMAL(12, 2) NOT NULL,
    status        VARCHAR(16)   NOT NULL,
    generated_at  TIMESTAMP     NOT NULL,
    issued_at     TIMESTAMP,
    created_at    TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_meal_subsidy_slot
    ON oac_admin_meal_subsidy (tenant_id, period, user_id);

CREATE TABLE oac_admin_dorm_room (
    id         VARCHAR(40)  PRIMARY KEY,
    tenant_id  VARCHAR(32)  NOT NULL,
    building   VARCHAR(64)  NOT NULL,
    room_no    VARCHAR(32)  NOT NULL,
    capacity   INT          NOT NULL,
    occupied   INT          NOT NULL,
    gender     VARCHAR(16)  NOT NULL,
    status     VARCHAR(16)  NOT NULL,
    remark     VARCHAR(500),
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_dorm_room_no
    ON oac_admin_dorm_room (tenant_id, building, room_no);

CREATE TABLE oac_admin_dorm_assignment (
    id             VARCHAR(40) PRIMARY KEY,
    tenant_id      VARCHAR(32) NOT NULL,
    room_id        VARCHAR(40) NOT NULL,
    building       VARCHAR(64) NOT NULL,
    room_no        VARCHAR(32) NOT NULL,
    bed_no         VARCHAR(16),
    employee_id    VARCHAR(32) NOT NULL,
    employee_name  VARCHAR(64),
    department_id  VARCHAR(32),
    check_in_date  DATE        NOT NULL,
    check_out_date DATE,
    status         VARCHAR(16) NOT NULL,
    remark         VARCHAR(500),
    created_at     TIMESTAMP   NOT NULL,
    updated_at     TIMESTAMP   NOT NULL
);

CREATE INDEX idx_oac_admin_dorm_assignment_room
    ON oac_admin_dorm_assignment (tenant_id, room_id, status);
CREATE INDEX idx_oac_admin_dorm_assignment_employee
    ON oac_admin_dorm_assignment (tenant_id, employee_id, status);

CREATE TABLE oac_admin_expense (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    expense_no     VARCHAR(40)   NOT NULL,
    category       VARCHAR(24)   NOT NULL,
    title          VARCHAR(200)  NOT NULL,
    amount         DECIMAL(14, 2) NOT NULL,
    occurred_on    DATE          NOT NULL,
    department_id  VARCHAR(32),
    applicant_id   VARCHAR(32)   NOT NULL,
    applicant_name VARCHAR(64),
    status         VARCHAR(16)   NOT NULL,
    description    VARCHAR(1000),
    approver_id    VARCHAR(32),
    approver_name  VARCHAR(64),
    approved_at    TIMESTAMP,
    reject_reason  VARCHAR(500),
    claim_id       VARCHAR(40),
    submitted_at   TIMESTAMP,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_expense_no
    ON oac_admin_expense (tenant_id, expense_no);
CREATE INDEX idx_oac_admin_expense_status
    ON oac_admin_expense (tenant_id, status, category);
CREATE INDEX idx_oac_admin_expense_claim
    ON oac_admin_expense (tenant_id, claim_id);

CREATE TABLE oac_admin_expense_claim (
    id                VARCHAR(40)   PRIMARY KEY,
    tenant_id         VARCHAR(32)   NOT NULL,
    claim_no          VARCHAR(40)   NOT NULL,
    period            VARCHAR(7)    NOT NULL,
    expense_count     INT           NOT NULL,
    total_amount      DECIMAL(16, 2) NOT NULL,
    status            VARCHAR(16)   NOT NULL,
    expense_report_id VARCHAR(64),
    submitted_at      TIMESTAMP,
    reimbursed_at     TIMESTAMP,
    remark            VARCHAR(500),
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_expense_claim_no
    ON oac_admin_expense_claim (tenant_id, claim_no);

CREATE TABLE oac_admin_service_catalog (
    id          VARCHAR(40)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    category    VARCHAR(32)  NOT NULL,
    sla_hours   INT          NOT NULL,
    description VARCHAR(500),
    status      VARCHAR(16)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_catalog_code
    ON oac_admin_service_catalog (tenant_id, code);

CREATE TABLE oac_admin_ticket (
    id             VARCHAR(40)   PRIMARY KEY,
    tenant_id      VARCHAR(32)   NOT NULL,
    ticket_no      VARCHAR(40)   NOT NULL,
    catalog_id     VARCHAR(40)   NOT NULL,
    catalog_name   VARCHAR(128)  NOT NULL,
    title          VARCHAR(200)  NOT NULL,
    description    VARCHAR(2000),
    priority       VARCHAR(16)   NOT NULL,
    requester_id   VARCHAR(32)   NOT NULL,
    requester_name VARCHAR(64),
    department_id  VARCHAR(32),
    location       VARCHAR(200),
    assignee_id    VARCHAR(32),
    assignee_name  VARCHAR(64),
    status         VARCHAR(16)   NOT NULL,
    submitted_at   TIMESTAMP     NOT NULL,
    accepted_at    TIMESTAMP,
    completed_at   TIMESTAMP,
    closed_at      TIMESTAMP,
    solution       VARCHAR(1000),
    rating         INT,
    remark         VARCHAR(500),
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL
);

CREATE UNIQUE INDEX uk_oac_admin_ticket_no
    ON oac_admin_ticket (tenant_id, ticket_no);
CREATE INDEX idx_oac_admin_ticket_status
    ON oac_admin_ticket (tenant_id, status, priority, submitted_at);
CREATE INDEX idx_oac_admin_ticket_assignee
    ON oac_admin_ticket (tenant_id, assignee_id, status);

CREATE TABLE oac_admin_ticket_log (
    id            VARCHAR(40)  PRIMARY KEY,
    tenant_id     VARCHAR(32)  NOT NULL,
    ticket_id     VARCHAR(40)  NOT NULL,
    action        VARCHAR(24)  NOT NULL,
    operator_id   VARCHAR(32),
    operator_name VARCHAR(64),
    detail        VARCHAR(500),
    occurred_at   TIMESTAMP    NOT NULL
);

CREATE INDEX idx_oac_admin_ticket_log_ticket
    ON oac_admin_ticket_log (tenant_id, ticket_id, occurred_at);
