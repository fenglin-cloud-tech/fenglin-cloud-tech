-- 行业 P0 垂直扩展单元纳入套餐单元矩阵（接 V5 的 14 个垂直单元，本批新增 5 个）。
-- 新增单元：零售前台 CRM-V01（POS）/CRM-V02（全渠道订单）/CRM-V03（促销价格）、
-- 制造成本 MOM-V01、工程计量 PM-V01。编码口径见 backend/platform/tenant SuiteUnits（66 个原子单元）。
-- 口径与 V5 一致：ULTIMATE/INTERNAL 默认包含；PRO 不默认包含，按安装套件加购；
-- BASIC 不提供垂直单元（必选单元未覆盖时开通返回 FL110601，越界加购返回 FL120602）。
-- 加购价为种子占位价，正式价格由产品定价会确认后随套餐新版本发布。

INSERT INTO plan_unit (plan_code, version, unit_code, included, addon_price, default_seats) VALUES
 ('PRO', 1, 'CRM-V01', FALSE, 20000.0000, 500),
 ('PRO', 1, 'CRM-V02', FALSE, 22000.0000, 500),
 ('PRO', 1, 'CRM-V03', FALSE, 16000.0000, 500),
 ('PRO', 1, 'MOM-V01', FALSE, 20000.0000, 500),
 ('PRO', 1, 'PM-V01', FALSE, 22000.0000, 500),
 ('ULTIMATE', 1, 'CRM-V01', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'CRM-V02', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'CRM-V03', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'MOM-V01', TRUE, 0.0000, 0),
 ('ULTIMATE', 1, 'PM-V01', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'CRM-V01', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'CRM-V02', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'CRM-V03', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'MOM-V01', TRUE, 0.0000, 0),
 ('INTERNAL', 1, 'PM-V01', TRUE, 0.0000, 0);

-- 单元计量上限随套餐单元数同步：PRO 38+19=57，ULTIMATE/INTERNAL 47+19=66。
UPDATE plan_meter SET included_qty = 57
 WHERE plan_code = 'PRO' AND version = 1 AND meter_code = 'unit_subscribed';
UPDATE plan_meter SET included_qty = 66
 WHERE plan_code = 'ULTIMATE' AND version = 1 AND meter_code = 'unit_subscribed';

-- 套餐描述与单元口径保持一致（旗舰版 66 个原子单元）。
UPDATE plan SET description = '大型企业：66 个单元（47 通用 + 19 垂直，含 AI）',
                  updated_at = CURRENT_TIMESTAMP
 WHERE plan_code = 'ULTIMATE';
