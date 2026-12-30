-- 工作台应用与订阅增加套件来源（设计 01 §8、04 §4.3，backend/domains/workbench V120）。
-- 兼容既有数据：新增列默认 MANUAL，V3–V30 灌入的应用不受影响。

ALTER TABLE wb_app ADD COLUMN unit_code VARCHAR(32);
ALTER TABLE wb_app ADD COLUMN suite_code VARCHAR(32);
ALTER TABLE wb_app ADD COLUMN source VARCHAR(16) DEFAULT 'MANUAL';

ALTER TABLE wb_app_subscription ADD COLUMN source VARCHAR(16) DEFAULT 'MANUAL';
ALTER TABLE wb_app_subscription ADD COLUMN unit_code VARCHAR(32);
ALTER TABLE wb_app_subscription ADD COLUMN suite_code VARCHAR(32);

UPDATE wb_app SET source = 'MANUAL' WHERE source IS NULL;
UPDATE wb_app_subscription SET source = 'MANUAL' WHERE source IS NULL;

CREATE INDEX idx_wb_app_suite ON wb_app (tenant_id, suite_code);
CREATE INDEX idx_wb_app_subscription_suite ON wb_app_subscription (tenant_id, suite_code, status);
