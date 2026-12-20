-- 数据域演示数据：分析数据集为跨域业务快照，由 ETL/同步任务（fl-biz-etl / 数据同步作业）
-- 从订单、收入、成本、人数、库存等来源域只读抽取写入；BI 服务只读，不向来源域回写。
-- 演示租户：tnt_demo（总部）、tnt_second（制造基地）；两租户数据不同，用于跨租户隔离验证。

-- ---------------------------------------------------------------- 数据集

INSERT INTO bi_dataset (id, tenant_id, code, name, source_domain, description, sync_mode,
                        sync_owner, last_synced_at, row_count, status, owner_id, owner_name,
                        created_by, created_at, updated_at)
SELECT 'ds_ord_' || t.tenant_id, t.tenant_id, 'ds_order_revenue', '订单收入成本分析数据集',
       'CRM/FIN', '按月、区域、渠道、品类聚合的订单量、收入、成本与毛利快照；由跨域同步任务写入',
       'ETL', 'etl-order-revenue', TIMESTAMP '2026-12-18 02:00:00', 4, 'ACTIVE',
       'u_bi_owner', '数据运营组', 'etl-order-revenue',
       TIMESTAMP '2026-12-01 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_dataset (id, tenant_id, code, name, source_domain, description, sync_mode,
                        sync_owner, last_synced_at, row_count, status, owner_id, owner_name,
                        created_by, created_at, updated_at)
SELECT 'ds_hr_' || t.tenant_id, t.tenant_id, 'ds_headcount_cost', '人力人数与人力成本分析数据集',
       'HCM', '按期间、部门、区域汇总的期末人数、入职、离职与工资成本快照；由 HCM 同步任务写入',
       'SYNC', 'sync-hcm-headcount', TIMESTAMP '2026-12-18 03:00:00', 3, 'ACTIVE',
       'u_bi_owner', '数据运营组', 'sync-hcm-headcount',
       TIMESTAMP '2026-12-01 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_dataset (id, tenant_id, code, name, source_domain, description, sync_mode,
                        sync_owner, last_synced_at, row_count, status, owner_id, owner_name,
                        created_by, created_at, updated_at)
SELECT 'ds_inv_' || t.tenant_id, t.tenant_id, 'ds_inventory_cost', '库存与成本分析数据集',
       'SCM', '按期间、仓库、品类汇总的库存数量、库存金额、呆滞数量与成本快照；由 SCM 同步任务写入',
       'SYNC', 'sync-scm-inventory', TIMESTAMP '2026-12-18 04:00:00', 2, 'ACTIVE',
       'u_bi_owner', '数据运营组', 'sync-scm-inventory',
       TIMESTAMP '2026-12-01 04:00:00', TIMESTAMP '2026-12-18 04:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

-- ---------------------------------------------------------------- 字段（维度/度量）

INSERT INTO bi_dataset_field (id, tenant_id, dataset_id, field_code, name, role, data_type,
                              semantic_type, unit, sort_order, description, created_at)
SELECT 'fld_ord_' || d.tenant_id || '_' || f.field_code, d.tenant_id, d.id, f.field_code,
       f.name, f.role, f.data_type, f.semantic_type, f.unit, f.sort_order, f.description,
       TIMESTAMP '2026-12-01 02:00:00'
FROM bi_dataset d
CROSS JOIN (
    SELECT 'period' AS field_code, '期间' AS name, 'DIMENSION' AS role, 'STRING' AS data_type,
           'TIME' AS semantic_type, NULL AS unit, 10 AS sort_order, '业务发生月份，格式 yyyy-MM' AS description
    UNION ALL SELECT 'region', '区域', 'DIMENSION', 'STRING', 'GEO', NULL, 20, '客户所属销售区域'
    UNION ALL SELECT 'channel', '渠道', 'DIMENSION', 'STRING', 'CATEGORY', NULL, 30, '直销或渠道伙伴'
    UNION ALL SELECT 'product_category', '产品品类', 'DIMENSION', 'STRING', 'CATEGORY', NULL, 40, '软件或服务'
    UNION ALL SELECT 'order_count', '订单量', 'MEASURE', 'NUMBER', 'QUANTITY', '单', 50, '订单数量'
    UNION ALL SELECT 'revenue_amount', '收入金额', 'MEASURE', 'DECIMAL', 'AMOUNT', 'CNY', 60, '含税收入金额'
    UNION ALL SELECT 'cost_amount', '成本金额', 'MEASURE', 'DECIMAL', 'AMOUNT', 'CNY', 70, '交付成本金额'
    UNION ALL SELECT 'gross_profit_amount', '毛利额', 'MEASURE', 'DECIMAL', 'AMOUNT', 'CNY', 80, '收入减成本'
    UNION ALL SELECT 'customer_count', '客户数', 'MEASURE', 'NUMBER', 'QUANTITY', '家', 90, '成交客户去重数'
) f
WHERE d.code = 'ds_order_revenue';

INSERT INTO bi_dataset_field (id, tenant_id, dataset_id, field_code, name, role, data_type,
                              semantic_type, unit, sort_order, description, created_at)
SELECT 'fld_hr_' || d.tenant_id || '_' || f.field_code, d.tenant_id, d.id, f.field_code,
       f.name, f.role, f.data_type, f.semantic_type, f.unit, f.sort_order, f.description,
       TIMESTAMP '2026-12-01 03:00:00'
FROM bi_dataset d
CROSS JOIN (
    SELECT 'period' AS field_code, '期间' AS name, 'DIMENSION' AS role, 'STRING' AS data_type,
           'TIME' AS semantic_type, NULL AS unit, 10 AS sort_order, '统计月份' AS description
    UNION ALL SELECT 'department', '部门', 'DIMENSION', 'STRING', 'ORG', NULL, 20, '组织部门'
    UNION ALL SELECT 'region', '区域', 'DIMENSION', 'STRING', 'GEO', NULL, 30, '工作地所属区域'
    UNION ALL SELECT 'headcount', '期末人数', 'MEASURE', 'NUMBER', 'QUANTITY', '人', 40, '期末在册人数'
    UNION ALL SELECT 'new_hires', '入职人数', 'MEASURE', 'NUMBER', 'QUANTITY', '人', 50, '当期入职人数'
    UNION ALL SELECT 'turnover_count', '离职人数', 'MEASURE', 'NUMBER', 'QUANTITY', '人', 60, '当期离职人数'
    UNION ALL SELECT 'payroll_amount', '工资成本', 'MEASURE', 'DECIMAL', 'AMOUNT', 'CNY', 70, '当期工资与社保成本'
) f
WHERE d.code = 'ds_headcount_cost';

INSERT INTO bi_dataset_field (id, tenant_id, dataset_id, field_code, name, role, data_type,
                              semantic_type, unit, sort_order, description, created_at)
SELECT 'fld_inv_' || d.tenant_id || '_' || f.field_code, d.tenant_id, d.id, f.field_code,
       f.name, f.role, f.data_type, f.semantic_type, f.unit, f.sort_order, f.description,
       TIMESTAMP '2026-12-01 04:00:00'
FROM bi_dataset d
CROSS JOIN (
    SELECT 'period' AS field_code, '期间' AS name, 'DIMENSION' AS role, 'STRING' AS data_type,
           'TIME' AS semantic_type, NULL AS unit, 10 AS sort_order, '统计月份' AS description
    UNION ALL SELECT 'warehouse', '仓库', 'DIMENSION', 'STRING', 'ORG', NULL, 20, '库存所在仓库'
    UNION ALL SELECT 'product_category', '产品品类', 'DIMENSION', 'STRING', 'CATEGORY', NULL, 30, '软件或服务'
    UNION ALL SELECT 'inventory_qty', '库存数量', 'MEASURE', 'NUMBER', 'QUANTITY', '件', 40, '期末库存数量'
    UNION ALL SELECT 'inventory_value', '库存金额', 'MEASURE', 'DECIMAL', 'AMOUNT', 'CNY', 50, '期末库存金额'
    UNION ALL SELECT 'slow_moving_qty', '呆滞数量', 'MEASURE', 'NUMBER', 'QUANTITY', '件', 60, '超过 90 天未动销数量'
    UNION ALL SELECT 'cost_amount', '库存成本', 'MEASURE', 'DECIMAL', 'AMOUNT', 'CNY', 70, '库存对应成本'
) f
WHERE d.code = 'ds_inventory_cost';

-- ---------------------------------------------------------------- 分析快照行（ETL 写入）

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_ord_01', 'tnt_demo', id, 1,
       '{"period":"2026-11","region":"华东","channel":"直销","product_category":"软件","order_count":120,"revenue_amount":1200000.00,"cost_amount":720000.00,"gross_profit_amount":480000.00,"customer_count":40}',
       'etl-2026-12-18', TIMESTAMP '2026-12-18 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_order_revenue';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_ord_02', 'tnt_demo', id, 2,
       '{"period":"2026-11","region":"华东","channel":"渠道","product_category":"服务","order_count":80,"revenue_amount":800000.00,"cost_amount":520000.00,"gross_profit_amount":280000.00,"customer_count":35}',
       'etl-2026-12-18', TIMESTAMP '2026-12-18 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_order_revenue';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_ord_03', 'tnt_demo', id, 3,
       '{"period":"2026-11","region":"华南","channel":"直销","product_category":"软件","order_count":60,"revenue_amount":600000.00,"cost_amount":360000.00,"gross_profit_amount":240000.00,"customer_count":22}',
       'etl-2026-12-18', TIMESTAMP '2026-12-18 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_order_revenue';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_ord_04', 'tnt_demo', id, 4,
       '{"period":"2026-12","region":"华东","channel":"直销","product_category":"软件","order_count":150,"revenue_amount":1500000.00,"cost_amount":900000.00,"gross_profit_amount":600000.00,"customer_count":48}',
       'etl-2026-12-18', TIMESTAMP '2026-12-18 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_order_revenue';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_second_ord_01', 'tnt_second', id, 1,
       '{"period":"2026-11","region":"华北","channel":"直销","product_category":"软件","order_count":40,"revenue_amount":400000.00,"cost_amount":240000.00,"gross_profit_amount":160000.00,"customer_count":12}',
       'etl-2026-12-18', TIMESTAMP '2026-12-18 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_second' AND code = 'ds_order_revenue';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_second_ord_02', 'tnt_second', id, 2,
       '{"period":"2026-11","region":"华北","channel":"渠道","product_category":"服务","order_count":20,"revenue_amount":200000.00,"cost_amount":140000.00,"gross_profit_amount":60000.00,"customer_count":8}',
       'etl-2026-12-18', TIMESTAMP '2026-12-18 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_second' AND code = 'ds_order_revenue';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_second_ord_03', 'tnt_second', id, 3,
       '{"period":"2026-12","region":"华北","channel":"直销","product_category":"软件","order_count":50,"revenue_amount":500000.00,"cost_amount":300000.00,"gross_profit_amount":200000.00,"customer_count":15}',
       'etl-2026-12-18', TIMESTAMP '2026-12-18 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_second' AND code = 'ds_order_revenue';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_hr_01', 'tnt_demo', id, 1,
       '{"period":"2026-11","department":"研发部","region":"华东","headcount":120,"new_hires":6,"turnover_count":2,"payroll_amount":3600000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_headcount_cost';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_hr_02', 'tnt_demo', id, 2,
       '{"period":"2026-12","department":"研发部","region":"华东","headcount":126,"new_hires":8,"turnover_count":2,"payroll_amount":3850000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_headcount_cost';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_hr_03', 'tnt_demo', id, 3,
       '{"period":"2026-12","department":"销售部","region":"华东","headcount":84,"new_hires":5,"turnover_count":1,"payroll_amount":2600000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_headcount_cost';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_second_hr_01', 'tnt_second', id, 1,
       '{"period":"2026-12","department":"制造部","region":"华北","headcount":60,"new_hires":3,"turnover_count":1,"payroll_amount":1500000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_second' AND code = 'ds_headcount_cost';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_second_hr_02', 'tnt_second', id, 2,
       '{"period":"2026-12","department":"质量部","region":"华北","headcount":20,"new_hires":1,"turnover_count":0,"payroll_amount":500000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_second' AND code = 'ds_headcount_cost';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_inv_01', 'tnt_demo', id, 1,
       '{"period":"2026-12","warehouse":"上海仓","product_category":"软件","inventory_qty":300,"inventory_value":900000.00,"slow_moving_qty":20,"cost_amount":450000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 04:00:00', TIMESTAMP '2026-12-18 04:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_inventory_cost';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_demo_inv_02', 'tnt_demo', id, 2,
       '{"period":"2026-12","warehouse":"深圳仓","product_category":"服务","inventory_qty":120,"inventory_value":360000.00,"slow_moving_qty":10,"cost_amount":180000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 04:00:00', TIMESTAMP '2026-12-18 04:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_demo' AND code = 'ds_inventory_cost';

INSERT INTO bi_dataset_row (id, tenant_id, dataset_id, row_no, row_json, sync_batch, synced_at,
                            created_at)
SELECT 'bir_second_inv_01', 'tnt_second', id, 1,
       '{"period":"2026-12","warehouse":"天津仓","product_category":"软件","inventory_qty":80,"inventory_value":240000.00,"slow_moving_qty":5,"cost_amount":120000.00}',
       'sync-2026-12-18', TIMESTAMP '2026-12-18 04:00:00', TIMESTAMP '2026-12-18 04:00:00'
FROM bi_dataset WHERE tenant_id = 'tnt_second' AND code = 'ds_inventory_cost';

-- ---------------------------------------------------------------- 语义层

INSERT INTO bi_semantic_model (id, tenant_id, dataset_id, name, description, status,
                               dimensions_json, measures_json, relationships_json, version,
                               updated_by, created_at, updated_at)
SELECT 'sem_ord_' || d.tenant_id, d.tenant_id, d.id, '订单收入语义模型',
       '维度：期间/区域/渠道/品类；度量：订单量、收入、成本、毛利、客户数',
       'ACTIVE',
       '["period","region","channel","product_category"]',
       '["order_count","revenue_amount","cost_amount","gross_profit_amount","customer_count"]',
       '[]', 1, 'sync-etl', TIMESTAMP '2026-12-01 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM bi_dataset d WHERE d.code = 'ds_order_revenue';

INSERT INTO bi_semantic_model (id, tenant_id, dataset_id, name, description, status,
                               dimensions_json, measures_json, relationships_json, version,
                               updated_by, created_at, updated_at)
SELECT 'sem_hr_' || d.tenant_id, d.tenant_id, d.id, '人力人数语义模型',
       '维度：期间/部门/区域；度量：期末人数、入职、离职、工资成本',
       'ACTIVE', '["period","department","region"]',
       '["headcount","new_hires","turnover_count","payroll_amount"]',
       '[]', 1, 'sync-hcm', TIMESTAMP '2026-12-01 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM bi_dataset d WHERE d.code = 'ds_headcount_cost';

INSERT INTO bi_semantic_model (id, tenant_id, dataset_id, name, description, status,
                               dimensions_json, measures_json, relationships_json, version,
                               updated_by, created_at, updated_at)
SELECT 'sem_inv_' || d.tenant_id, d.tenant_id, d.id, '库存成本语义模型',
       '维度：期间/仓库/品类；度量：库存数量、库存金额、呆滞数量、成本',
       'ACTIVE', '["period","warehouse","product_category"]',
       '["inventory_qty","inventory_value","slow_moving_qty","cost_amount"]',
       '[]', 1, 'sync-scm', TIMESTAMP '2026-12-01 04:00:00', TIMESTAMP '2026-12-18 04:00:00'
FROM bi_dataset d WHERE d.code = 'ds_inventory_cost';

-- ---------------------------------------------------------------- 保存报表

INSERT INTO bi_report (id, tenant_id, code, name, dataset_id, semantic_model_id, description,
                       definition_json, status, tags, version, owner_id, owner_name, created_by,
                       created_at, updated_at)
SELECT 'rpt_region_' || d.tenant_id, d.tenant_id, 'rpt_region_revenue', '区域渠道收入分析',
       d.id, 'sem_ord_' || d.tenant_id, '按区域与渠道汇总收入、成本与订单量，默认按收入降序',
       '{"dimensions":["region","channel"],"measures":[{"field":"revenue_amount","aggregation":"SUM","alias":"revenue_sum","label":"收入"},{"field":"cost_amount","aggregation":"SUM","alias":"cost_sum","label":"成本"},{"field":"order_count","aggregation":"SUM","alias":"order_sum","label":"订单量"}],"filters":[],"sorts":[{"field":"revenue_sum","direction":"DESC"}],"limit":100}',
       'SAVED', '经营分析,收入', 1, 'u_bi_owner', '数据运营组', 'u_bi_owner',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_dataset d WHERE d.code = 'ds_order_revenue';

-- ---------------------------------------------------------------- 驾驶舱

INSERT INTO bi_dashboard (id, tenant_id, code, name, description, status, layout_json,
                          filters_json, refresh_interval_sec, version, owner_id, owner_name,
                          last_refreshed_at, published_at, published_by, created_by, created_at,
                          updated_at)
SELECT 'dsh_cockpit_' || t.tenant_id, t.tenant_id, 'cockpit_main', '经营分析驾驶舱',
       '经营总览：收入、订单、人数、库存 KPI 卡片与区域收入分布，支持钻取到自助分析',
       'PUBLISHED', '{"columns":12,"rowHeight":80}',
       '[{"field":"period","operator":"EQ","values":["2026-12"]}]', 300, 1,
       'u_bi_owner', '数据运营组', TIMESTAMP '2026-12-18 08:00:00',
       TIMESTAMP '2026-12-18 08:00:00', 'u_bi_owner', 'u_bi_owner',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 08:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_dashboard_widget (id, tenant_id, dashboard_id, widget_code, title, widget_type,
                                 dataset_id, dimension_code, measure_code, aggregation, unit,
                                 layout_x, layout_y, layout_w, layout_h, config_json, drill_json,
                                 sort_order, created_at, updated_at)
SELECT 'wdg_rev_' || db.tenant_id, db.tenant_id, db.id, 'kpi_revenue', '营业收入', 'KPI', d.id,
       NULL, 'revenue_amount', 'SUM', 'CNY', 0, 0, 3, 1, '{"compare":"MoM"}',
       '{"type":"DRILL","target":"/apps/bi?tab=analysis","dataset":"ds_order_revenue","field":"region"}',
       10, TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 08:00:00'
FROM bi_dashboard db
JOIN bi_dataset d ON d.tenant_id = db.tenant_id AND d.code = 'ds_order_revenue'
WHERE db.code = 'cockpit_main';

INSERT INTO bi_dashboard_widget (id, tenant_id, dashboard_id, widget_code, title, widget_type,
                                 dataset_id, dimension_code, measure_code, aggregation, unit,
                                 layout_x, layout_y, layout_w, layout_h, config_json, drill_json,
                                 sort_order, created_at, updated_at)
SELECT 'wdg_ord_' || db.tenant_id, db.tenant_id, db.id, 'kpi_order', '订单量', 'KPI', d.id,
       NULL, 'order_count', 'SUM', '单', 3, 0, 3, 1, NULL,
       '{"type":"DRILL","target":"/apps/bi?tab=analysis","dataset":"ds_order_revenue","field":"channel"}',
       20, TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 08:00:00'
FROM bi_dashboard db
JOIN bi_dataset d ON d.tenant_id = db.tenant_id AND d.code = 'ds_order_revenue'
WHERE db.code = 'cockpit_main';

INSERT INTO bi_dashboard_widget (id, tenant_id, dashboard_id, widget_code, title, widget_type,
                                 dataset_id, dimension_code, measure_code, aggregation, unit,
                                 layout_x, layout_y, layout_w, layout_h, config_json, drill_json,
                                 sort_order, created_at, updated_at)
SELECT 'wdg_hc_' || db.tenant_id, db.tenant_id, db.id, 'kpi_headcount', '期末人数', 'KPI', d.id,
       NULL, 'headcount', 'SUM', '人', 6, 0, 3, 1, NULL,
       '{"type":"DRILL","target":"/apps/bi?tab=analysis","dataset":"ds_headcount_cost","field":"department"}',
       30, TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 08:00:00'
FROM bi_dashboard db
JOIN bi_dataset d ON d.tenant_id = db.tenant_id AND d.code = 'ds_headcount_cost'
WHERE db.code = 'cockpit_main';

INSERT INTO bi_dashboard_widget (id, tenant_id, dashboard_id, widget_code, title, widget_type,
                                 dataset_id, dimension_code, measure_code, aggregation, unit,
                                 layout_x, layout_y, layout_w, layout_h, config_json, drill_json,
                                 sort_order, created_at, updated_at)
SELECT 'wdg_inv_' || db.tenant_id, db.tenant_id, db.id, 'kpi_inventory', '库存金额', 'KPI', d.id,
       NULL, 'inventory_value', 'SUM', 'CNY', 9, 0, 3, 1, NULL,
       '{"type":"DRILL","target":"/apps/bi?tab=analysis","dataset":"ds_inventory_cost","field":"warehouse"}',
       40, TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 08:00:00'
FROM bi_dashboard db
JOIN bi_dataset d ON d.tenant_id = db.tenant_id AND d.code = 'ds_inventory_cost'
WHERE db.code = 'cockpit_main';

INSERT INTO bi_dashboard_widget (id, tenant_id, dashboard_id, widget_code, title, widget_type,
                                 dataset_id, dimension_code, measure_code, aggregation, unit,
                                 layout_x, layout_y, layout_w, layout_h, config_json, drill_json,
                                 sort_order, created_at, updated_at)
SELECT 'wdg_region_' || db.tenant_id, db.tenant_id, db.id, 'bar_region_revenue', '区域收入分布',
       'BAR', d.id, 'region', 'revenue_amount', 'SUM', 'CNY', 0, 1, 12, 2,
       '{"series":"revenue_amount"}', NULL, 50,
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 08:00:00'
FROM bi_dashboard db
JOIN bi_dataset d ON d.tenant_id = db.tenant_id AND d.code = 'ds_order_revenue'
WHERE db.code = 'cockpit_main';

INSERT INTO bi_dashboard_version (id, tenant_id, dashboard_id, version_no, snapshot_json,
                                  change_note, published_by, published_at)
SELECT 'dshv_cockpit_' || db.tenant_id, db.tenant_id, db.id, 1,
       '{"code":"cockpit_main","name":"经营分析驾驶舱","widgetCount":5}',
       '初始发布', 'u_bi_owner', TIMESTAMP '2026-12-18 08:00:00'
FROM bi_dashboard db WHERE db.code = 'cockpit_main';

-- ---------------------------------------------------------------- 指标目录

INSERT INTO bi_metric (id, tenant_id, code, name, domain, metric_type, formula, caliber, unit,
                       source_dataset_id, dimensions_json, status, version, owner_id, owner_name,
                       description, created_by, created_at, updated_at)
SELECT 'mtc_revenue_' || d.tenant_id, d.tenant_id, 'metric_revenue', '营业收入', 'FIN',
       'ATOMIC', 'SUM(order_revenue.revenue_amount)', '按订单确认收入口径，含税金额，按自然月结算',
       'CNY', d.id, '["period","region","channel"]', 'ACTIVE', 1, 'u_bi_owner', '数据运营组',
       '营业收入指标，来源订单收入数据集', 'u_bi_owner',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_dataset d WHERE d.code = 'ds_order_revenue';

INSERT INTO bi_metric (id, tenant_id, code, name, domain, metric_type, formula, caliber, unit,
                       source_dataset_id, dimensions_json, status, version, owner_id, owner_name,
                       description, created_by, created_at, updated_at)
SELECT 'mtc_gm_' || d.tenant_id, d.tenant_id, 'metric_gross_margin', '毛利率', 'FIN',
       'DERIVED', '(SUM(revenue_amount) - SUM(cost_amount)) / SUM(revenue_amount)',
       '毛利额除以营业收入，收入为 0 时记 0，保留四位小数', '%', d.id,
       '["period","region"]', 'ACTIVE', 1, 'u_bi_owner', '数据运营组',
       '毛利率派生指标，依赖营业收入与成本', 'u_bi_owner',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_dataset d WHERE d.code = 'ds_order_revenue';

INSERT INTO bi_metric (id, tenant_id, code, name, domain, metric_type, formula, caliber, unit,
                       source_dataset_id, dimensions_json, status, version, owner_id, owner_name,
                       description, created_by, created_at, updated_at)
SELECT 'mtc_hc_' || d.tenant_id, d.tenant_id, 'metric_headcount', '期末人数', 'HCM', 'ATOMIC',
       'SUM(headcount)', '按期末在册人数统计，含试用期员工', '人', d.id,
       '["period","department"]', 'ACTIVE', 1, 'u_bi_owner', '数据运营组',
       '期末在册人数指标', 'u_bi_owner',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_dataset d WHERE d.code = 'ds_headcount_cost';

INSERT INTO bi_metric (id, tenant_id, code, name, domain, metric_type, formula, caliber, unit,
                       source_dataset_id, dimensions_json, status, version, owner_id, owner_name,
                       description, created_by, created_at, updated_at)
SELECT 'mtc_inv_' || d.tenant_id, d.tenant_id, 'metric_inventory_value', '库存金额', 'SCM',
       'ATOMIC', 'SUM(inventory_value)', '按期末库存金额统计，不含在途库存', 'CNY', d.id,
       '["period","warehouse"]', 'ACTIVE', 1, 'u_bi_owner', '数据运营组',
       '期末库存金额指标', 'u_bi_owner',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_dataset d WHERE d.code = 'ds_inventory_cost';

INSERT INTO bi_metric_version (id, tenant_id, metric_id, version_no, formula, caliber,
                               change_note, changed_by, changed_at)
SELECT 'mtcv_rev_' || m.tenant_id, m.tenant_id, m.id, 1, m.formula, m.caliber, '初始版本',
       'u_bi_owner', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m WHERE m.code = 'metric_revenue';

INSERT INTO bi_metric_version (id, tenant_id, metric_id, version_no, formula, caliber,
                               change_note, changed_by, changed_at)
SELECT 'mtcv_gm_' || m.tenant_id, m.tenant_id, m.id, 1, m.formula, m.caliber, '初始版本',
       'u_bi_owner', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m WHERE m.code = 'metric_gross_margin';

INSERT INTO bi_metric_version (id, tenant_id, metric_id, version_no, formula, caliber,
                               change_note, changed_by, changed_at)
SELECT 'mtcv_hc_' || m.tenant_id, m.tenant_id, m.id, 1, m.formula, m.caliber, '初始版本',
       'u_bi_owner', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m WHERE m.code = 'metric_headcount';

INSERT INTO bi_metric_version (id, tenant_id, metric_id, version_no, formula, caliber,
                               change_note, changed_by, changed_at)
SELECT 'mtcv_inv_' || m.tenant_id, m.tenant_id, m.id, 1, m.formula, m.caliber, '初始版本',
       'u_bi_owner', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m WHERE m.code = 'metric_inventory_value';

-- ---------------------------------------------------------------- 指标血缘

INSERT INTO bi_metric_lineage (id, tenant_id, metric_id, upstream_type, upstream_id,
                               upstream_name, relation_type, created_at)
SELECT 'lin_rev_ds_' || m.tenant_id, m.tenant_id, m.id, 'DATASET', d.id,
       '订单收入成本分析数据集', 'DERIVES_FROM', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m JOIN bi_dataset d ON d.tenant_id = m.tenant_id AND d.code = 'ds_order_revenue'
WHERE m.code = 'metric_revenue';

INSERT INTO bi_metric_lineage (id, tenant_id, metric_id, upstream_type, upstream_id,
                               upstream_name, relation_type, created_at)
SELECT 'lin_gm_mtc_' || m.tenant_id, m.tenant_id, m.id, 'METRIC', up.id, up.name,
       'DERIVES_FROM', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m JOIN bi_metric up ON up.tenant_id = m.tenant_id AND up.code = 'metric_revenue'
WHERE m.code = 'metric_gross_margin';

INSERT INTO bi_metric_lineage (id, tenant_id, metric_id, upstream_type, upstream_id,
                               upstream_name, relation_type, created_at)
SELECT 'lin_hc_ds_' || m.tenant_id, m.tenant_id, m.id, 'DATASET', d.id,
       '人力人数与人力成本分析数据集', 'DERIVES_FROM', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m JOIN bi_dataset d ON d.tenant_id = m.tenant_id AND d.code = 'ds_headcount_cost'
WHERE m.code = 'metric_headcount';

INSERT INTO bi_metric_lineage (id, tenant_id, metric_id, upstream_type, upstream_id,
                               upstream_name, relation_type, created_at)
SELECT 'lin_inv_ds_' || m.tenant_id, m.tenant_id, m.id, 'DATASET', d.id,
       '库存与成本分析数据集', 'DERIVES_FROM', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m JOIN bi_dataset d ON d.tenant_id = m.tenant_id AND d.code = 'ds_inventory_cost'
WHERE m.code = 'metric_inventory_value';

-- ---------------------------------------------------------------- 数据资产

INSERT INTO bi_data_asset (id, tenant_id, code, name, asset_type, domain, source_system,
                           table_name, field_name, data_type, description, owner_id, owner_name,
                           sensitivity, status, row_count, last_synced_at, created_at, updated_at)
SELECT 'ast_ord_' || t.tenant_id, t.tenant_id, 'asset_order_snapshot', 'CRM 销售订单快照表',
       'TABLE', 'CRM', 'fl-biz-crm', 'crm_sales_order', NULL, NULL,
       '销售订单跨域只读快照，由 ETL 从客户域抽取', 'u_bi_owner', '数据运营组', 'INTERNAL',
       'ACTIVE', 12800, TIMESTAMP '2026-12-18 02:00:00',
       TIMESTAMP '2026-12-01 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_data_asset (id, tenant_id, code, name, asset_type, domain, source_system,
                           table_name, field_name, data_type, description, owner_id, owner_name,
                           sensitivity, status, row_count, last_synced_at, created_at, updated_at)
SELECT 'ast_rev_' || t.tenant_id, t.tenant_id, 'asset_fin_revenue_snapshot',
       'FIN 收入成本快照表', 'TABLE', 'FIN', 'fl-biz-fin', 'fin_revenue_snapshot', NULL, NULL,
       '收入与成本跨域只读快照，按订单确认口径', 'u_bi_owner', '数据运营组', 'SENSITIVE',
       'ACTIVE', 9600, TIMESTAMP '2026-12-18 02:00:00',
       TIMESTAMP '2026-12-01 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_data_asset (id, tenant_id, code, name, asset_type, domain, source_system,
                           table_name, field_name, data_type, description, owner_id, owner_name,
                           sensitivity, status, row_count, last_synced_at, created_at, updated_at)
SELECT 'ast_hc_' || t.tenant_id, t.tenant_id, 'asset_hcm_headcount_snapshot',
       'HCM 人数快照表', 'TABLE', 'HCM', 'fl-biz-hcm', 'hcm_headcount_snapshot', NULL, NULL,
       '期末人数跨域只读快照', 'u_bi_owner', '数据运营组', 'INTERNAL',
       'ACTIVE', 3200, TIMESTAMP '2026-12-18 03:00:00',
       TIMESTAMP '2026-12-01 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_data_asset (id, tenant_id, code, name, asset_type, domain, source_system,
                           table_name, field_name, data_type, description, owner_id, owner_name,
                           sensitivity, status, row_count, last_synced_at, created_at, updated_at)
SELECT 'ast_inv_' || t.tenant_id, t.tenant_id, 'asset_scm_inventory_snapshot',
       'SCM 库存快照表', 'TABLE', 'SCM', 'fl-biz-scm', 'scm_inventory_snapshot', NULL, NULL,
       '库存数量与金额跨域只读快照', 'u_bi_owner', '数据运营组', 'INTERNAL',
       'ACTIVE', 5400, TIMESTAMP '2026-12-18 04:00:00',
       TIMESTAMP '2026-12-01 04:00:00', TIMESTAMP '2026-12-18 04:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_data_asset (id, tenant_id, code, name, asset_type, domain, source_system,
                           table_name, field_name, data_type, description, owner_id, owner_name,
                           sensitivity, status, row_count, last_synced_at, created_at, updated_at)
SELECT 'ast_rev_amt_' || t.tenant_id, t.tenant_id, 'asset_order_revenue_field',
       '订单快照·收入金额字段', 'FIELD', 'CRM', 'fl-biz-crm', 'crm_sales_order',
       'revenue_amount', 'DECIMAL', '收入金额字段，指标口径直接引用', 'u_bi_owner', '数据运营组',
       'SENSITIVE', 'ACTIVE', 12800, TIMESTAMP '2026-12-18 02:00:00',
       TIMESTAMP '2026-12-01 02:00:00', TIMESTAMP '2026-12-18 02:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_data_asset (id, tenant_id, code, name, asset_type, domain, source_system,
                           table_name, field_name, data_type, description, owner_id, owner_name,
                           sensitivity, status, row_count, last_synced_at, created_at, updated_at)
SELECT 'ast_hc_cnt_' || t.tenant_id, t.tenant_id, 'asset_headcount_field',
       '人数快照·期末人数字段', 'FIELD', 'HCM', 'fl-biz-hcm', 'hcm_headcount_snapshot',
       'headcount', 'NUMBER', '期末人数字段，指标口径直接引用', 'u_bi_owner', '数据运营组',
       'INTERNAL', 'ACTIVE', 3200, TIMESTAMP '2026-12-18 03:00:00',
       TIMESTAMP '2026-12-01 03:00:00', TIMESTAMP '2026-12-18 03:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_metric_lineage (id, tenant_id, metric_id, upstream_type, upstream_id,
                               upstream_name, relation_type, created_at)
SELECT 'lin_rev_ast_' || m.tenant_id, m.tenant_id, m.id, 'ASSET', a.id,
       'CRM 销售订单快照表', 'DERIVES_FROM', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_metric m JOIN bi_data_asset a ON a.tenant_id = m.tenant_id
    AND a.code = 'asset_order_snapshot'
WHERE m.code = 'metric_revenue';

-- ---------------------------------------------------------------- 质量规则与校验记录

INSERT INTO bi_quality_rule (id, tenant_id, asset_id, dataset_id, code, name, rule_type,
                             field_code, expression, threshold, severity, status, last_result,
                             last_checked_at, fail_count, created_by, created_at, updated_at)
SELECT 'qr_rev_' || a.tenant_id, a.tenant_id, a.id,
       (SELECT d.id FROM bi_dataset d WHERE d.tenant_id = a.tenant_id
        AND d.code = 'ds_order_revenue'),
       'qr_revenue_non_negative', '收入金额非负', 'RANGE', 'revenue_amount',
       '{"min":0}', '0', 'HIGH', 'ENABLED', 'PASS', TIMESTAMP '2026-12-18 06:00:00', 0,
       'u_bi_owner', TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 06:00:00'
FROM bi_data_asset a WHERE a.code = 'asset_order_snapshot';

INSERT INTO bi_quality_rule (id, tenant_id, asset_id, dataset_id, code, name, rule_type,
                             field_code, expression, threshold, severity, status, last_result,
                             last_checked_at, fail_count, created_by, created_at, updated_at)
SELECT 'qr_region_' || a.tenant_id, a.tenant_id, a.id,
       (SELECT d.id FROM bi_dataset d WHERE d.tenant_id = a.tenant_id
        AND d.code = 'ds_order_revenue'),
       'qr_order_region_unique', '订单快照区域唯一', 'UNIQUE', 'region',
       NULL, '0', 'MEDIUM', 'ENABLED', NULL, NULL, 0,
       'u_bi_owner', TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM bi_data_asset a WHERE a.code = 'asset_order_snapshot';

INSERT INTO bi_quality_rule (id, tenant_id, asset_id, dataset_id, code, name, rule_type,
                             field_code, expression, threshold, severity, status, last_result,
                             last_checked_at, fail_count, created_by, created_at, updated_at)
SELECT 'qr_hc_' || a.tenant_id, a.tenant_id, a.id,
       (SELECT d.id FROM bi_dataset d WHERE d.tenant_id = a.tenant_id
        AND d.code = 'ds_headcount_cost'),
       'qr_headcount_not_null', '期末人数非空', 'NOT_NULL', 'headcount',
       NULL, '0', 'HIGH', 'ENABLED', 'PASS', TIMESTAMP '2026-12-18 06:00:00', 0,
       'u_bi_owner', TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-18 06:00:00'
FROM bi_data_asset a WHERE a.code = 'asset_hcm_headcount_snapshot';

INSERT INTO bi_quality_check (id, tenant_id, rule_id, result, total_rows, failed_rows, message,
                              checked_at, created_at)
SELECT 'qck_rev_' || r.tenant_id, r.tenant_id, r.id, 'PASS', 4, 0,
       '收入金额均大于等于 0', TIMESTAMP '2026-12-18 06:00:00', TIMESTAMP '2026-12-18 06:00:00'
FROM bi_quality_rule r WHERE r.code = 'qr_revenue_non_negative';

-- ---------------------------------------------------------------- 业务术语表

INSERT INTO bi_glossary_term (id, tenant_id, code, term, definition, domain, synonyms,
                              related_metric_code, owner_name, status, created_at, updated_at)
SELECT 'glo_rev_' || t.tenant_id, t.tenant_id, 'term_revenue', '营业收入',
       '企业在一定期间内通过销售商品或提供服务取得的收入总额，按订单确认口径统计',
       'FIN', '收入,营收', 'metric_revenue', '数据运营组', 'ACTIVE',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_glossary_term (id, tenant_id, code, term, definition, domain, synonyms,
                              related_metric_code, owner_name, status, created_at, updated_at)
SELECT 'glo_gm_' || t.tenant_id, t.tenant_id, 'term_gross_margin', '毛利率',
       '毛利额占营业收入的比例，反映主营业务的盈利能力', 'FIN', '毛利率,毛利占比',
       'metric_gross_margin', '数据运营组', 'ACTIVE',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;

INSERT INTO bi_glossary_term (id, tenant_id, code, term, definition, domain, synonyms,
                              related_metric_code, owner_name, status, created_at, updated_at)
SELECT 'glo_turn_' || t.tenant_id, t.tenant_id, 'term_inventory_turnover', '库存周转率',
       '营业成本与平均库存余额的比值，衡量库存运营效率', 'SCM', '周转率,库存效率',
       'metric_inventory_value', '数据运营组', 'ACTIVE',
       TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t;
