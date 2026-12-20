-- 演示套件：制造离散与通用办公。真实套件清单由产品侧发布，本种子用于开通/安装回归。
INSERT INTO suite_package (suite_code, suite_name, industry_code, vendor, status, latest_version,
    description, min_platform_version, created_by, created_at, updated_by, updated_at) VALUES
 ('MFG_DISCRETE', '离散制造行业套件', 'MANUFACTURING_DISCRETE', '丰麟云创', 'PUBLISHED', '1.0.0',
  'BOM/计划/执行/库存/费用', '5.0.0', 'system', TIMESTAMP '2026-01-01 00:00:00', 'system', TIMESTAMP '2026-01-01 00:00:00'),
 ('GENERAL_OFFICE', '通用办公套件', 'GENERAL', '丰麟云创', 'PUBLISHED', '1.0.0',
  '费用/组织人事/协同办公', '5.0.0', 'system', TIMESTAMP '2026-01-01 00:00:00', 'system', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO suite_package_version (suite_code, version, manifest_json, checksum, status,
    compatibility_json, published_at, published_by) VALUES
 ('MFG_DISCRETE', '1.0.0', '{"schemaVersion":1,"suiteCode":"MFG_DISCRETE","version":"1.0.0"}',
  'seed-mfg-1.0.0', 'PUBLISHED', '{"minPlatformVersion":"5.0.0"}', TIMESTAMP '2026-01-01 00:00:00', 'system'),
 ('GENERAL_OFFICE', '1.0.0', '{"schemaVersion":1,"suiteCode":"GENERAL_OFFICE","version":"1.0.0"}',
  'seed-office-1.0.0', 'PUBLISHED', '{"minPlatformVersion":"5.0.0"}', TIMESTAMP '2026-01-01 00:00:00', 'system');

INSERT INTO suite_unit (suite_code, version, unit_code, app_ids, required, default_enabled, config_json, sort_order) VALUES
 ('MFG_DISCRETE', '1.0.0', 'P0-1', '["fl-exp"]', TRUE, TRUE, '{}', 10),
 ('MFG_DISCRETE', '1.0.0', 'P0-2', '["fl-hcm"]', TRUE, TRUE, '{}', 20),
 ('MFG_DISCRETE', '1.0.0', 'P1-9', '["fl-scm-inventory"]', TRUE, TRUE, '{"reservation.enabled":true}', 30),
 ('MFG_DISCRETE', '1.0.0', 'P2-01', '["fl-mom-bom"]', TRUE, TRUE, '{}', 40),
 ('MFG_DISCRETE', '1.0.0', 'P2-02', '["fl-mom-planning"]', FALSE, TRUE, '{}', 50),
 ('GENERAL_OFFICE', '1.0.0', 'P0-1', '["fl-exp"]', TRUE, TRUE, '{}', 10),
 ('GENERAL_OFFICE', '1.0.0', 'P0-2', '["fl-hcm"]', TRUE, TRUE, '{}', 20),
 ('GENERAL_OFFICE', '1.0.0', 'P0-8', '["fl-oa"]', TRUE, TRUE, '{}', 30);

INSERT INTO suite_feature_flag (suite_code, version, flag_key, default_value, value_type, unit_code, description) VALUES
 ('MFG_DISCRETE', '1.0.0', 'mom.mrp.enabled', 'true', 'BOOLEAN', 'P2-02', 'MRP 运算开关'),
 ('MFG_DISCRETE', '1.0.0', 'scm.reservation.enabled', 'true', 'BOOLEAN', 'P1-9', '库存预留开关'),
 ('GENERAL_OFFICE', '1.0.0', 'expense.ocr.enabled', 'false', 'BOOLEAN', 'P0-1', '票据 OCR');

INSERT INTO suite_menu (suite_code, version, menu_id, parent_id, name, app_id, entry_path, permission_code, feature_flag, sort_order) VALUES
 ('MFG_DISCRETE', '1.0.0', 'mfg.home', NULL, '制造运营', 'fl-mom-bom', '/apps/mom?tab=bom', 'mom:bom:read', NULL, 10),
 ('GENERAL_OFFICE', '1.0.0', 'office.home', NULL, '协同办公', 'fl-oa', '/apps/oac', 'oac:read', NULL, 10);

INSERT INTO suite_role_template (suite_code, version, role_code, role_name, role_type, permissions_json, data_scope_json, description) VALUES
 ('MFG_DISCRETE', '1.0.0', 'MFG_SHOP_MANAGER', '车间主任', 'TENANT',
  '["mom:plan:read","mom:quality:read"]', '{"type":"TENANT"}', '制造车间管理'),
 ('GENERAL_OFFICE', '1.0.0', 'OFFICE_ADMIN', '行政管理员', 'TENANT',
  '["oac:admin:read"]', '{"type":"TENANT"}', '行政服务管理');
