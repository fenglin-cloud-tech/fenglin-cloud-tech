-- P5 跨域闭环（费用）：
-- C8 报销单关联项目并回传项目成本；预算强控记录占用状态。

ALTER TABLE expense_report ADD COLUMN project_id VARCHAR(40);
ALTER TABLE expense_report ADD COLUMN project_no VARCHAR(40);
ALTER TABLE expense_report ADD COLUMN budget_status VARCHAR(16);

CREATE INDEX idx_expense_report_project ON expense_report (tenant_id, project_id);
