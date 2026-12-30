-- 统一待办扩展（设计 03 §7.1）：来源幂等键、指派人、数据范围、SLA、可执行动作与版本。
-- 编号按 06 §2 分配（workbench 当前最大 V121）。回滚说明：可逆（DROP INDEX/COLUMN/TABLE），生产仅前滚。

ALTER TABLE wb_todo ADD COLUMN source_key VARCHAR(128);
ALTER TABLE wb_todo ADD COLUMN assignee_type VARCHAR(8);
ALTER TABLE wb_todo ADD COLUMN assignee_id VARCHAR(40);
ALTER TABLE wb_todo ADD COLUMN org_id VARCHAR(40);
ALTER TABLE wb_todo ADD COLUMN org_path VARCHAR(500);
ALTER TABLE wb_todo ADD COLUMN data_scope_json VARCHAR(1000);
ALTER TABLE wb_todo ADD COLUMN sla_due_at TIMESTAMP;
ALTER TABLE wb_todo ADD COLUMN link VARCHAR(200);
ALTER TABLE wb_todo ADD COLUMN actions_json VARCHAR(2000);
ALTER TABLE wb_todo ADD COLUMN version INT DEFAULT 1;
ALTER TABLE wb_todo ADD COLUMN source_event_id VARCHAR(40);
ALTER TABLE wb_todo ADD COLUMN claimed_by VARCHAR(64);
ALTER TABLE wb_todo ADD COLUMN claimed_at TIMESTAMP;

UPDATE wb_todo SET version = 1 WHERE version IS NULL;
ALTER TABLE wb_todo ALTER COLUMN version SET NOT NULL;

-- 业务单据可能对应多个待办（多级审批），原 (tenant_id, business_id) 唯一键降为普通索引
DROP INDEX uk_wb_todo_business;
CREATE INDEX idx_wb_todo_business ON wb_todo (tenant_id, business_id);
CREATE UNIQUE INDEX uk_wb_todo_source ON wb_todo (tenant_id, source_app_id, source_key);
CREATE INDEX idx_wb_todo_assignee ON wb_todo (tenant_id, assignee_id, status, due_at);
CREATE INDEX idx_wb_todo_status_submitted ON wb_todo (tenant_id, status, submitted_at);

CREATE TABLE wb_todo_action_log (
    id          VARCHAR(64)  PRIMARY KEY,
    tenant_id   VARCHAR(32)  NOT NULL,
    todo_id     VARCHAR(64)  NOT NULL,
    action      VARCHAR(16)  NOT NULL,
    operator    VARCHAR(64),
    from_status VARCHAR(16),
    to_status   VARCHAR(16),
    comment     VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL
);

CREATE INDEX idx_wb_todo_action_todo ON wb_todo_action_log (tenant_id, todo_id, created_at);
CREATE INDEX idx_wb_todo_action_operator ON wb_todo_action_log (tenant_id, operator, created_at);
