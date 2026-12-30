-- P5 组织人事 × 费用报销联动：
-- 1) 费用域保存 HCM 员工组织投影（事件消费 + 启动/按需 API 同步）；
-- 2) 报销单固化提交时的组织快照与审批路由结果，费用域仍是审批状态唯一事实来源。

CREATE TABLE expense_employee_projection (
    tenant_id        VARCHAR(32)  NOT NULL,
    employee_id      VARCHAR(32)  NOT NULL,
    employee_no      VARCHAR(32),
    name             VARCHAR(64)  NOT NULL,
    iam_user_id      VARCHAR(32),
    department_id    VARCHAR(32),
    department_name  VARCHAR(128),
    cost_center      VARCHAR(32),
    manager_id       VARCHAR(32),
    manager_name     VARCHAR(64),
    status           VARCHAR(16)  NOT NULL,
    source_event_id  VARCHAR(40),
    updated_at       TIMESTAMP    NOT NULL,
    PRIMARY KEY (tenant_id, employee_id)
);

CREATE INDEX idx_expense_employee_iam ON expense_employee_projection (tenant_id, iam_user_id);
CREATE INDEX idx_expense_employee_manager ON expense_employee_projection (tenant_id, manager_id);

ALTER TABLE expense_report ADD COLUMN employee_id VARCHAR(32);
ALTER TABLE expense_report ADD COLUMN department_id VARCHAR(32);
ALTER TABLE expense_report ADD COLUMN department_name VARCHAR(128);
ALTER TABLE expense_report ADD COLUMN cost_center VARCHAR(32);
ALTER TABLE expense_report ADD COLUMN manager_id VARCHAR(32);
ALTER TABLE expense_report ADD COLUMN manager_name VARCHAR(64);
ALTER TABLE expense_report ADD COLUMN approver_id VARCHAR(32);
ALTER TABLE expense_report ADD COLUMN approver_name VARCHAR(64);
ALTER TABLE expense_report ADD COLUMN approver_source VARCHAR(16);
