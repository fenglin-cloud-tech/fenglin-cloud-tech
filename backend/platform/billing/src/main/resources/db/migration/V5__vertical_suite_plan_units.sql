-- 行业垂直单元纳入套餐单元矩阵（backend/platform/billing V5，接 V3 套餐基线）。
-- 14 个垂直单元：医疗 CLN-V01/V02a/V02b/V03、FIN-V01a/V01b；教育 EDU-ADM/STU/ACA/FEE；
-- 物流 SCM-TMS-01~04。编码口径见 backend/platform/tenant SuiteUnits（61 个原子单元）。
-- 口径（设计 02 §4）：included=true 为套餐默认包含；included=false 且 addon_price>0 为可加购。
-- 旗舰版默认包含医疗、教育、物流全部 14 个单元；专业版不默认包含，按安装套件加购；
-- 基础版不提供垂直单元（套件必选单元未覆盖时开通返回 FL110601，越界加购返回 FL120602）。
-- 加购价为种子占位价，正式价格由产品定价会确认后随套餐新版本发布。

INSERT INTO plan_unit (plan_code, version, unit_code, included, addon_price, default_seats) VALUES
 ('PRO', 1, 'CLN-V01', FALSE, 20000.0000, 500),
 ('PRO', 1, 'CLN-V02a', FALSE, 16000.0000, 500),
 ('PRO', 1, 'CLN-V02b', FALSE, 16000.0000, 500),
 ('PRO', 1, 'CLN-V03', FALSE, 24000.0000, 500),
 ('PRO', 1, 'FIN-V01a', FALSE, 18000.0000, 500),
 ('PRO', 1, 'FIN-V01b', FALSE, 18000.0000, 500),
 ('PRO', 1, 'EDU-ADM', FALSE, 12000.0000, 500),
 ('PRO', 1, 'EDU-STU', FALSE, 12000.0000, 500),
 ('PRO', 1, 'EDU-ACA', FALSE, 18000.0000, 500),
 ('PRO', 1, 'EDU-FEE', FALSE, 12000.0000, 500),
 ('PRO', 1, 'SCM-TMS-01', FALSE, 16000.0000, 500),
 ('PRO', 1, 'SCM-TMS-02', FALSE, 16000.0000, 500),
 ('PRO', 1, 'SCM-TMS-03', FALSE, 12000.0000, 500),
 ('PRO', 1, 'SCM-TMS-04', FALSE, 18000.0000, 500),
 ('ULTIMATE', 1, 'CLN-V01', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'CLN-V02a', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'CLN-V02b', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'CLN-V03', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'FIN-V01a', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'FIN-V01b', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'EDU-ADM', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'EDU-STU', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'EDU-ACA', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'EDU-FEE', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'SCM-TMS-01', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'SCM-TMS-02', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'SCM-TMS-03', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'SCM-TMS-04', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'CLN-V01', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'CLN-V02a', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'CLN-V02b', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'CLN-V03', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'FIN-V01a', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'FIN-V01b', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'EDU-ADM', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'EDU-STU', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'EDU-ACA', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'EDU-FEE', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'SCM-TMS-01', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'SCM-TMS-02', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'SCM-TMS-03', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'SCM-TMS-04', TRUE, 0.0000, 0);

-- 单元计量上限随套餐单元数同步：PRO 38+14=52，ULTIMATE/INTERNAL 47+14=61。
UPDATE plan_meter SET included_qty = 52
 WHERE plan_code = 'PRO' AND version = 1 AND meter_code = 'unit_subscribed';
UPDATE plan_meter SET included_qty = 61
 WHERE plan_code = 'ULTIMATE' AND version = 1 AND meter_code = 'unit_subscribed';

-- 套餐描述与单元口径保持一致（旗舰版 61 个原子单元）。
UPDATE plan SET description = '大型企业：61 个单元（47 通用 + 14 垂直，含 AI）',
                  updated_at = CURRENT_TIMESTAMP
 WHERE plan_code = 'ULTIMATE';
