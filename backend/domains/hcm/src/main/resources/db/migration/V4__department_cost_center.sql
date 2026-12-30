-- P5 组织人事 × 费用报销联动：部门增加成本中心编码，作为费用域员工投影的组织字段。
-- 成本中心由组织维护（hcm:org:write），业务域只读引用，不允许在报销单上手工修改。

ALTER TABLE hcm_department ADD COLUMN cost_center VARCHAR(32);

UPDATE hcm_department SET cost_center = 'CC-HQ-001'  WHERE id = 'dept_demo_hq';
UPDATE hcm_department SET cost_center = 'CC-RD-001'  WHERE id = 'dept_demo_rd';
UPDATE hcm_department SET cost_center = 'CC-HR-001'  WHERE id = 'dept_demo_hr';
UPDATE hcm_department SET cost_center = 'CC-FIN-001' WHERE id = 'dept_demo_fin';
UPDATE hcm_department SET cost_center = 'CC-MFG-001' WHERE id = 'dept_second_hq';
UPDATE hcm_department SET cost_center = 'CC-PROD-001' WHERE id = 'dept_second_prod';

CREATE INDEX idx_hcm_department_cost_center ON hcm_department (tenant_id, cost_center);
