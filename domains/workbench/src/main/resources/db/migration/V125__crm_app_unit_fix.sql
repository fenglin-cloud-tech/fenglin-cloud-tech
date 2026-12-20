-- 客户域应用入口单元修正（缺陷 QA-OPS-01）：
-- V121 将 fl-crm* 映射到 P2-11，但行业套件清单中客户域通用单元为 P1-10（客户 360），
-- P2-11 未被任何套件声明，导致已安装客户域套件的租户在应用中心看不到客户入口。
-- 客户域主入口按 P1-10 归属，子应用沿用同一单元。

UPDATE wb_app SET unit_code = 'P1-10' WHERE unit_code = 'P2-11' AND app_id LIKE 'fl-crm%';
