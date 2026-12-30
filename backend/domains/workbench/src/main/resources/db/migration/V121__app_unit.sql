-- 工作台应用与订阅单元关联（设计 02 §1.3 / 01 §3.1）：应用中心只展示订阅覆盖的单元。
-- 编号说明：unit_code 列已由 P5 的 V120__app_unit_source.sql 建好（同时建 suite_code/source），
-- 本迁移只补齐历史应用数据的单元归属与查询索引，避免重复列；已由套件回填的单元不覆盖。
ALTER TABLE wb_app ADD COLUMN IF NOT EXISTS unit_code VARCHAR(32);

UPDATE wb_app SET unit_code = 'P0-1' WHERE app_id = 'fl-exp' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P0-2' WHERE app_id = 'fl-hcm' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P0-3' WHERE app_id = 'fl-fin' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P1-9' WHERE app_id = 'fl-scm' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P2-11' WHERE app_id = 'fl-crm' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P2-12' WHERE app_id = 'fl-prj' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P0-8' WHERE app_id = 'fl-oa' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P1-7' WHERE app_id = 'fl-ctr' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P2-13' WHERE app_id = 'fl-bi' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P1-1' WHERE app_id = 'fl-asset' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P2-14' WHERE app_id = 'fl-mkt' AND unit_code IS NULL;
UPDATE wb_app SET unit_code = 'P2-03' WHERE app_id = 'fl-qms' AND unit_code IS NULL;

-- 子应用（同一单元下的页签应用）按前缀归并，避免遗漏。
UPDATE wb_app SET unit_code = 'P0-2' WHERE unit_code IS NULL AND app_id LIKE 'fl-hcm%';
UPDATE wb_app SET unit_code = 'P0-3' WHERE unit_code IS NULL AND app_id LIKE 'fl-fin%';
UPDATE wb_app SET unit_code = 'P1-9' WHERE unit_code IS NULL AND app_id LIKE 'fl-scm%';
UPDATE wb_app SET unit_code = 'P2-11' WHERE unit_code IS NULL AND app_id LIKE 'fl-crm%';
UPDATE wb_app SET unit_code = 'P2-12' WHERE unit_code IS NULL AND app_id LIKE 'fl-prj%';
UPDATE wb_app SET unit_code = 'P0-8' WHERE unit_code IS NULL AND app_id LIKE 'fl-oa%';
UPDATE wb_app SET unit_code = 'P2-13' WHERE unit_code IS NULL AND app_id LIKE 'fl-bi%';
UPDATE wb_app SET unit_code = 'P1-1' WHERE unit_code IS NULL AND (app_id LIKE 'fl-asset%' OR app_id LIKE 'fl-eam%');
UPDATE wb_app SET unit_code = 'P2-14' WHERE unit_code IS NULL AND app_id LIKE 'fl-mkt%';
UPDATE wb_app SET unit_code = 'P2-03' WHERE unit_code IS NULL AND app_id LIKE 'fl-qms%';
UPDATE wb_app SET unit_code = 'P1-7' WHERE unit_code IS NULL AND app_id LIKE 'fl-ctr%';

CREATE INDEX idx_wb_app_unit ON wb_app (tenant_id, unit_code);
