-- 医疗门诊 MVP 主数据样例（仅演示租户 tnt_demo，BOOTSTRAP_MASTER_DATA 的本地等价物）。

INSERT INTO fin_med_item (id, tenant_id, item_code, item_name, category, spec, unit, current_price,
    insurance_category, tax_rate, status, ext, version, created_at, updated_at) VALUES
('mci_demo_reg', 'tnt_demo', 'REG-001', '普通门诊挂号费', 'REGISTRATION', NULL, '次', 10.0000, 'A', 0, 'ACTIVE', NULL, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('mci_demo_cbc', 'tnt_demo', 'LAB-001', '血常规', 'LAB', '五分类', '次', 35.0000, 'A', 0, 'ACTIVE', NULL, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('mci_demo_ct', 'tnt_demo', 'EXAM-001', '胸部 CT 平扫', 'EXAM', '64 排', '次', 260.0000, 'B', 0, 'ACTIVE', NULL, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('mci_demo_nurse', 'tnt_demo', 'TRT-001', '静脉输液', 'TREATMENT', NULL, '次', 18.0000, 'A', 0, 'ACTIVE', NULL, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('mci_demo_aml', 'tnt_demo', 'DRUG-001', '苯磺酸氨氯地平片', 'DRUG', '5mg*7片', '盒', 12.8000, 'B', 0, 'ACTIVE', NULL, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO fin_med_item_price (id, tenant_id, item_id, price, effective_from, effective_to,
    approved_by, approved_at, version, created_at) VALUES
('mcip_demo_reg', 'tnt_demo', 'mci_demo_reg', 10.0000, DATE '2026-01-01', NULL, 'u_fin_admin', CURRENT_TIMESTAMP, 1, CURRENT_TIMESTAMP),
('mcip_demo_cbc', 'tnt_demo', 'mci_demo_cbc', 35.0000, DATE '2026-01-01', NULL, 'u_fin_admin', CURRENT_TIMESTAMP, 1, CURRENT_TIMESTAMP),
('mcip_demo_ct', 'tnt_demo', 'mci_demo_ct', 260.0000, DATE '2026-01-01', NULL, 'u_fin_admin', CURRENT_TIMESTAMP, 1, CURRENT_TIMESTAMP),
('mcip_demo_nurse', 'tnt_demo', 'mci_demo_nurse', 18.0000, DATE '2026-01-01', NULL, 'u_fin_admin', CURRENT_TIMESTAMP, 1, CURRENT_TIMESTAMP),
('mcip_demo_aml', 'tnt_demo', 'mci_demo_aml', 12.8000, DATE '2026-01-01', NULL, 'u_fin_admin', CURRENT_TIMESTAMP, 1, CURRENT_TIMESTAMP);

INSERT INTO fin_med_insurance_catalog (id, tenant_id, region_code, policy_version, catalog_type,
    insurance_code, item_code, reimburse_grade, self_pay_ratio, limit_amount, effective_from,
    effective_to, status, created_at) VALUES
('mcat_demo_reg', 'tnt_demo', '110100', '2026Q4', 'TREATMENT', 'XA01', 'REG-001', 'A', 0.000000, NULL, DATE '2026-01-01', NULL, 'ACTIVE', CURRENT_TIMESTAMP),
('mcat_demo_cbc', 'tnt_demo', '110100', '2026Q4', 'TREATMENT', 'XA02', 'LAB-001', 'A', 0.000000, NULL, DATE '2026-01-01', NULL, 'ACTIVE', CURRENT_TIMESTAMP),
('mcat_demo_ct', 'tnt_demo', '110100', '2026Q4', 'TREATMENT', 'XB01', 'EXAM-001', 'B', 0.100000, 260.0000, DATE '2026-01-01', NULL, 'ACTIVE', CURRENT_TIMESTAMP),
('mcat_demo_nurse', 'tnt_demo', '110100', '2026Q4', 'TREATMENT', 'XA03', 'TRT-001', 'A', 0.000000, NULL, DATE '2026-01-01', NULL, 'ACTIVE', CURRENT_TIMESTAMP),
('mcat_demo_aml', 'tnt_demo', '110100', '2026Q4', 'DRUG', 'XB02', 'DRUG-001', 'B', 0.100000, NULL, DATE '2026-01-01', NULL, 'ACTIVE', CURRENT_TIMESTAMP);

INSERT INTO cln_emr_template (id, tenant_id, department_id, name, doc_type, schema_json, is_default,
    status, version, created_at, updated_at) VALUES
('emt_demo_default', 'tnt_demo', NULL, '门诊通用病历模板', 'OUTPATIENT',
 '{"fields":["chiefComplaint","presentIllness","pastHistory","physicalExam","diagnosis","treatmentPlan"]}',
 TRUE, 'ACTIVE', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO fin_med_drg_group (id, tenant_id, region_code, drg_code, drg_name, weight, rate,
    effective_from, effective_to) VALUES
('drg_demo_01', 'tnt_demo', '110100', 'EX13', '呼吸系统疾病不伴合并症', 0.8600, 9800.0000,
 DATE '2026-01-01', NULL);
