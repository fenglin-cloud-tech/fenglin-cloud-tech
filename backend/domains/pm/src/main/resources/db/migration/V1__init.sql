-- 丰麟云项目（FL-PM-01）P1：立项与计划、执行与工时、成本与收入。
-- 所有业务表均带 tenant_id；PostgreSQL 环境由 V100__pm_rls.sql 启用并强制行级安全。
-- 金额 DECIMAL(20,2)，工时 DECIMAL(10,2)，费率 DECIMAL(12,2)，比例 DECIMAL(8,4)（小数口径，0.10 = 10%）。

-- ---------------------------------------------------------------- 立项与计划

CREATE TABLE pm_project (
    id                  VARCHAR(40)    PRIMARY KEY,
    tenant_id           VARCHAR(32)    NOT NULL,
    project_no          VARCHAR(40)    NOT NULL,
    name                VARCHAR(160)   NOT NULL,
    project_type        VARCHAR(24)    NOT NULL,
    customer_id         VARCHAR(40),
    customer_name       VARCHAR(160),
    manager_id          VARCHAR(64),
    manager_name        VARCHAR(64),
    department          VARCHAR(64),
    status              VARCHAR(16)    NOT NULL,
    priority            VARCHAR(16)    NOT NULL,
    planned_start       DATE,
    planned_end         DATE,
    contract_amount     DECIMAL(20, 2) NOT NULL,
    budget_amount       DECIMAL(20, 2) NOT NULL,
    default_hourly_rate DECIMAL(12, 2) NOT NULL,
    revenue_method      VARCHAR(16)    NOT NULL,
    currency            VARCHAR(8)     NOT NULL,
    description         VARCHAR(1000),
    approval_note       VARCHAR(500),
    approved_by         VARCHAR(64),
    approved_at         TIMESTAMP,
    reject_reason       VARCHAR(500),
    created_by          VARCHAR(64),
    created_at          TIMESTAMP      NOT NULL,
    updated_at          TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_project_no ON pm_project (tenant_id, project_no);
CREATE INDEX idx_pm_project_status ON pm_project (tenant_id, status);
CREATE INDEX idx_pm_project_manager ON pm_project (tenant_id, manager_id);

CREATE TABLE pm_project_charter (
    id               VARCHAR(40)    PRIMARY KEY,
    tenant_id        VARCHAR(32)    NOT NULL,
    project_id       VARCHAR(40)    NOT NULL,
    version          INT            NOT NULL,
    background       VARCHAR(1000),
    objectives       VARCHAR(1000),
    scope_text       VARCHAR(1000),
    deliverables     VARCHAR(1000),
    success_criteria VARCHAR(1000),
    assumptions      VARCHAR(1000),
    constraint_notes VARCHAR(1000),
    status           VARCHAR(16)    NOT NULL,
    confirmed_by     VARCHAR(64),
    confirmed_at     TIMESTAMP,
    created_by       VARCHAR(64),
    created_at       TIMESTAMP      NOT NULL,
    updated_at       TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_charter_project ON pm_project_charter (tenant_id, project_id);

CREATE TABLE pm_wbs_node (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    project_id  VARCHAR(40)    NOT NULL,
    parent_id   VARCHAR(40),
    code        VARCHAR(40)    NOT NULL,
    name        VARCHAR(160)   NOT NULL,
    wbs_level   INT            NOT NULL,
    sort_order  INT            NOT NULL,
    weight      DECIMAL(8, 4)  NOT NULL,
    description VARCHAR(500),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_wbs_code ON pm_wbs_node (tenant_id, project_id, code);
CREATE INDEX idx_pm_wbs_project ON pm_wbs_node (tenant_id, project_id);

CREATE TABLE pm_task (
    id              VARCHAR(40)    PRIMARY KEY,
    tenant_id       VARCHAR(32)    NOT NULL,
    project_id      VARCHAR(40)    NOT NULL,
    wbs_id          VARCHAR(40),
    task_no         VARCHAR(40)    NOT NULL,
    name            VARCHAR(160)   NOT NULL,
    assignee_id     VARCHAR(64),
    assignee_name   VARCHAR(64),
    status          VARCHAR(16)    NOT NULL,
    priority        VARCHAR(16)    NOT NULL,
    progress        INT            NOT NULL,
    planned_start   DATE,
    planned_end     DATE,
    actual_start    DATE,
    actual_end      DATE,
    estimated_hours DECIMAL(10, 2) NOT NULL,
    actual_hours    DECIMAL(10, 2) NOT NULL,
    description     VARCHAR(500),
    created_by      VARCHAR(64),
    created_at      TIMESTAMP      NOT NULL,
    updated_at      TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_task_no ON pm_task (tenant_id, project_id, task_no);
CREATE INDEX idx_pm_task_status ON pm_task (tenant_id, project_id, status);
CREATE INDEX idx_pm_task_assignee ON pm_task (tenant_id, assignee_id);

CREATE TABLE pm_milestone (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    project_id     VARCHAR(40)    NOT NULL,
    name           VARCHAR(160)   NOT NULL,
    planned_date   DATE,
    actual_date    DATE,
    status         VARCHAR(16)    NOT NULL,
    weight         DECIMAL(8, 4)  NOT NULL,
    revenue_amount DECIMAL(20, 2) NOT NULL,
    description    VARCHAR(500),
    reached_by     VARCHAR(64),
    reached_at     TIMESTAMP,
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE INDEX idx_pm_milestone_project ON pm_milestone (tenant_id, project_id, planned_date);

CREATE TABLE pm_dependency (
    id               VARCHAR(40)  PRIMARY KEY,
    tenant_id        VARCHAR(32)  NOT NULL,
    project_id       VARCHAR(40)  NOT NULL,
    predecessor_type VARCHAR(16)  NOT NULL,
    predecessor_id   VARCHAR(40)  NOT NULL,
    successor_type   VARCHAR(16)  NOT NULL,
    successor_id     VARCHAR(40)  NOT NULL,
    dependency_type  VARCHAR(4)   NOT NULL,
    lag_days         INT          NOT NULL,
    created_at       TIMESTAMP    NOT NULL
);

CREATE UNIQUE INDEX uk_pm_dependency ON pm_dependency (tenant_id, project_id,
    predecessor_type, predecessor_id, successor_type, successor_id);

CREATE TABLE pm_baseline (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    project_id   VARCHAR(40)    NOT NULL,
    version      INT            NOT NULL,
    name         VARCHAR(160)   NOT NULL,
    baseline_date DATE,
    status       VARCHAR(16)    NOT NULL,
    total_hours  DECIMAL(12, 2) NOT NULL,
    total_cost   DECIMAL(20, 2) NOT NULL,
    description  VARCHAR(500),
    approved_by  VARCHAR(64),
    approved_at  TIMESTAMP,
    created_by   VARCHAR(64),
    created_at   TIMESTAMP      NOT NULL,
    updated_at   TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_baseline_version ON pm_baseline (tenant_id, project_id, version);

CREATE TABLE pm_baseline_item (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    baseline_id   VARCHAR(40)    NOT NULL,
    item_type     VARCHAR(16)    NOT NULL,
    item_id       VARCHAR(40)    NOT NULL,
    item_name     VARCHAR(160)   NOT NULL,
    planned_start DATE,
    planned_end   DATE,
    planned_hours DECIMAL(10, 2) NOT NULL,
    planned_cost  DECIMAL(20, 2) NOT NULL,
    created_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_pm_baseline_item ON pm_baseline_item (tenant_id, baseline_id);

CREATE TABLE pm_resource_plan (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    project_id    VARCHAR(40)    NOT NULL,
    role_name     VARCHAR(64)    NOT NULL,
    user_id       VARCHAR(64),
    user_name     VARCHAR(64),
    planned_hours DECIMAL(10, 2) NOT NULL,
    hourly_rate   DECIMAL(12, 2) NOT NULL,
    planned_cost  DECIMAL(20, 2) NOT NULL,
    start_date    DATE,
    end_date      DATE,
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE INDEX idx_pm_resource_project ON pm_resource_plan (tenant_id, project_id, user_id);

CREATE TABLE pm_project_budget (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    project_id    VARCHAR(40)    NOT NULL,
    category      VARCHAR(16)    NOT NULL,
    budget_amount DECIMAL(20, 2) NOT NULL,
    remark        VARCHAR(500),
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_budget_category ON pm_project_budget (tenant_id, project_id, category);

-- ---------------------------------------------------------------- 执行与工时

CREATE TABLE pm_timesheet (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    project_id    VARCHAR(40)    NOT NULL,
    timesheet_no  VARCHAR(40)    NOT NULL,
    user_id       VARCHAR(64)    NOT NULL,
    user_name     VARCHAR(64)    NOT NULL,
    week_start    DATE           NOT NULL,
    week_end      DATE           NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    total_hours   DECIMAL(10, 2) NOT NULL,
    labor_cost    DECIMAL(20, 2) NOT NULL,
    approver      VARCHAR(64),
    submitted_at  TIMESTAMP,
    approved_at   TIMESTAMP,
    reject_reason VARCHAR(500),
    remark        VARCHAR(500),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_timesheet_no ON pm_timesheet (tenant_id, timesheet_no);
CREATE INDEX idx_pm_timesheet_project ON pm_timesheet (tenant_id, project_id, status);
CREATE INDEX idx_pm_timesheet_user ON pm_timesheet (tenant_id, user_id);

CREATE TABLE pm_timesheet_entry (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    timesheet_id VARCHAR(40)    NOT NULL,
    project_id   VARCHAR(40)    NOT NULL,
    task_id      VARCHAR(40),
    task_name    VARCHAR(160),
    work_date    DATE           NOT NULL,
    hours        DECIMAL(10, 2) NOT NULL,
    hourly_rate  DECIMAL(12, 2) NOT NULL,
    amount       DECIMAL(20, 2) NOT NULL,
    work_content VARCHAR(500),
    billable     BOOLEAN        NOT NULL,
    created_at   TIMESTAMP      NOT NULL
);

CREATE INDEX idx_pm_timesheet_entry ON pm_timesheet_entry (tenant_id, timesheet_id);

CREATE TABLE pm_issue (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    project_id  VARCHAR(40)    NOT NULL,
    task_id     VARCHAR(40),
    issue_no    VARCHAR(40)    NOT NULL,
    item_type   VARCHAR(16)    NOT NULL,
    title       VARCHAR(200)   NOT NULL,
    description VARCHAR(1000),
    severity    VARCHAR(16)    NOT NULL,
    status      VARCHAR(16)    NOT NULL,
    owner_id    VARCHAR(64),
    owner_name  VARCHAR(64),
    due_date    DATE,
    raised_on   DATE           NOT NULL,
    resolved_on DATE,
    resolution  VARCHAR(500),
    created_by  VARCHAR(64),
    created_at  TIMESTAMP      NOT NULL,
    updated_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_issue_no ON pm_issue (tenant_id, issue_no);
CREATE INDEX idx_pm_issue_project ON pm_issue (tenant_id, project_id, status);

CREATE TABLE pm_change_request (
    id             VARCHAR(40)    PRIMARY KEY,
    tenant_id      VARCHAR(32)    NOT NULL,
    project_id     VARCHAR(40)    NOT NULL,
    cr_no          VARCHAR(40)    NOT NULL,
    title          VARCHAR(200)   NOT NULL,
    description    VARCHAR(1000),
    impact_scope   VARCHAR(500),
    impact_cost    DECIMAL(20, 2) NOT NULL,
    impact_days    INT            NOT NULL,
    status         VARCHAR(16)    NOT NULL,
    requester_id   VARCHAR(64),
    requester_name VARCHAR(64),
    approver       VARCHAR(64),
    decided_at     TIMESTAMP,
    decision_note  VARCHAR(500),
    created_at     TIMESTAMP      NOT NULL,
    updated_at     TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_cr_no ON pm_change_request (tenant_id, cr_no);
CREATE INDEX idx_pm_cr_project ON pm_change_request (tenant_id, project_id, status);

-- ---------------------------------------------------------------- 成本与收入

CREATE TABLE pm_cost_entry (
    id          VARCHAR(40)    PRIMARY KEY,
    tenant_id   VARCHAR(32)    NOT NULL,
    project_id  VARCHAR(40)    NOT NULL,
    cost_no     VARCHAR(40)    NOT NULL,
    cost_type   VARCHAR(16)    NOT NULL,
    source_type VARCHAR(16)    NOT NULL,
    source_id   VARCHAR(40),
    amount      DECIMAL(20, 2) NOT NULL,
    hours       DECIMAL(10, 2) NOT NULL,
    incurred_on DATE           NOT NULL,
    vendor      VARCHAR(160),
    description VARCHAR(500),
    created_by  VARCHAR(64),
    created_at  TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_cost_no ON pm_cost_entry (tenant_id, cost_no);
CREATE UNIQUE INDEX uk_pm_cost_source ON pm_cost_entry (tenant_id, project_id, source_type,
    source_id, cost_type);
CREATE INDEX idx_pm_cost_project ON pm_cost_entry (tenant_id, project_id, cost_type);

CREATE TABLE pm_revenue (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    project_id    VARCHAR(40)    NOT NULL,
    revenue_no    VARCHAR(40)    NOT NULL,
    method        VARCHAR(16)    NOT NULL,
    milestone_id  VARCHAR(40),
    percent_value DECIMAL(8, 4)  NOT NULL,
    amount        DECIMAL(20, 2) NOT NULL,
    recognized_on DATE           NOT NULL,
    remark        VARCHAR(500),
    created_by    VARCHAR(64),
    created_at    TIMESTAMP      NOT NULL
);

CREATE UNIQUE INDEX uk_pm_revenue_no ON pm_revenue (tenant_id, revenue_no);
CREATE INDEX idx_pm_revenue_project ON pm_revenue (tenant_id, project_id, milestone_id);

CREATE TABLE pm_invoice_plan (
    id           VARCHAR(40)    PRIMARY KEY,
    tenant_id    VARCHAR(32)    NOT NULL,
    project_id   VARCHAR(40)    NOT NULL,
    milestone_id VARCHAR(40),
    seq_no       INT            NOT NULL,
    name         VARCHAR(160)   NOT NULL,
    amount       DECIMAL(20, 2) NOT NULL,
    plan_date    DATE,
    status       VARCHAR(16)    NOT NULL,
    invoice_no   VARCHAR(40),
    invoiced_at  TIMESTAMP,
    remark       VARCHAR(500),
    created_at   TIMESTAMP      NOT NULL,
    updated_at   TIMESTAMP      NOT NULL
);

CREATE INDEX idx_pm_invoice_project ON pm_invoice_plan (tenant_id, project_id, seq_no);
