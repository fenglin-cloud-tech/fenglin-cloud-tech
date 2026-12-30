-- P5 组织人事 × 费用报销联动：待办展示申请人部门与审批人，审批动作按路由结果约束。
-- 演示数据补全部门与审批人，便于本地联调与浏览器验证。

ALTER TABLE wb_todo ADD COLUMN department VARCHAR(128);
ALTER TABLE wb_todo ADD COLUMN approver_id VARCHAR(32);
ALTER TABLE wb_todo ADD COLUMN approver_name VARCHAR(64);
ALTER TABLE wb_todo ADD COLUMN approver_source VARCHAR(16);

UPDATE wb_todo
SET department = '研发中心'
WHERE id = 'td_exp_exp_demo_001';

UPDATE wb_todo
SET department = '制造基地'
WHERE id = 'td_exp_exp_second_001';
