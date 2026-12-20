-- 存量待办回填（设计 03 §9.2 V200）：source_key / assignee / version / SLA，幂等可重复执行。
-- 注意：不改变历史状态值（APPROVED/REJECTED 保留），新状态机在读取时映射为 DONE，避免破坏既有审批视图。

-- 历史一条单据可能对应多条待办，用主键回填保证 (tenant, source_app_id, source_key) 唯一
UPDATE wb_todo SET source_key = id
 WHERE source_key IS NULL;

UPDATE wb_todo SET assignee_type = 'USER'
 WHERE assignee_type IS NULL;

UPDATE wb_todo SET assignee_id = approver_id
 WHERE assignee_id IS NULL AND approver_id IS NOT NULL;

UPDATE wb_todo SET version = 1
 WHERE version IS NULL;

UPDATE wb_todo SET sla_due_at = due_at
 WHERE sla_due_at IS NULL AND due_at IS NOT NULL;

UPDATE wb_todo SET source_event_id = CONCAT('backfill:', id)
 WHERE source_event_id IS NULL;
