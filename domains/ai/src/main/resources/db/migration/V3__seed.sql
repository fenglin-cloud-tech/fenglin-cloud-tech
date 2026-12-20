-- 智能应用域演示种子：预测序列与样本预测、客户流失分层、经营异常点、
-- 审单规则与建议、受限问答口径目录与问答样例。
-- 演示租户：tnt_demo（总部）、tnt_second（制造基地）；两租户数据不同，用于跨租户隔离验证。
-- 历史序列（ai_observation）为来源域只读同步快照，由 CRM/SCM/FIN 同步作业写入。

-- ---------------------------------------------------------------- 预测模型配置

INSERT INTO ai_model_profile (id, tenant_id, code, name, target_type, algorithm, window_size,
                              alpha, confidence_level, min_history_points, status, description,
                              model_version, updated_by, created_at, updated_at)
SELECT 'mdl_' || a.code || '_' || t.tenant_id, t.tenant_id, a.code, a.name, a.target_type,
       a.algorithm, a.window_size, a.alpha, a.confidence_level, a.min_history_points, 'ACTIVE',
       a.description, 1, 'u_dai_owner', TIMESTAMP '2026-12-01 09:00:00',
       TIMESTAMP '2026-12-18 09:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'fcst_sales_ma' AS code, '销售预测·移动平均基线' AS name, 'SALES' AS target_type,
           'MOVING_AVERAGE' AS algorithm, 3 AS window_size, 0.4000 AS alpha,
           0.9500 AS confidence_level, 6 AS min_history_points,
           '滑动窗口均值，适合平稳且季节性不强的销售序列' AS description
    UNION ALL SELECT 'fcst_sales_lr', '销售预测·线性回归基线', 'SALES', 'LINEAR_REGRESSION',
           3, 0.4000, 0.9500, 6, '最小二乘趋势外推，适合稳定增长序列'
    UNION ALL SELECT 'fcst_cashflow_es', '现金流预测·指数平滑基线', 'CASHFLOW',
           'EXPONENTIAL_SMOOTHING', 3, 0.4000, 0.9500, 6, '一次指数平滑，对近期现金流变化更敏感'
) a;

-- ---------------------------------------------------------------- 历史经营序列（tnt_demo）

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_sales_east_' || v.period, 'tnt_demo', 'SALES', 'REGION', 'rg_east', '华东',
       v.period, v.actual_value, 'CNY', 'CRM', TIMESTAMP '2026-12-18 02:00:00',
       TIMESTAMP '2026-12-18 02:00:00'
FROM (
    SELECT '2026-01' AS period, 1000000.00 AS actual_value
    UNION ALL SELECT '2026-02', 1040000.00
    UNION ALL SELECT '2026-03', 1075000.00
    UNION ALL SELECT '2026-04', 1060000.00
    UNION ALL SELECT '2026-05', 1095000.00
    UNION ALL SELECT '2026-06', 1135000.00
    UNION ALL SELECT '2026-07', 1165000.00
    UNION ALL SELECT '2026-08', 1195000.00
    UNION ALL SELECT '2026-09', 1210000.00
    UNION ALL SELECT '2026-10', 1250000.00
    UNION ALL SELECT '2026-11', 1280000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_sales_cus_' || v.period, 'tnt_demo', 'SALES', 'CUSTOMER', 'cus_demo_001',
       '华辰制造', v.period, v.actual_value, 'CNY', 'CRM', TIMESTAMP '2026-12-18 02:05:00',
       TIMESTAMP '2026-12-18 02:05:00'
FROM (
    SELECT '2026-01' AS period, 320000.00 AS actual_value
    UNION ALL SELECT '2026-02', 335000.00
    UNION ALL SELECT '2026-03', 340000.00
    UNION ALL SELECT '2026-04', 330000.00
    UNION ALL SELECT '2026-05', 350000.00
    UNION ALL SELECT '2026-06', 365000.00
    UNION ALL SELECT '2026-07', 370000.00
    UNION ALL SELECT '2026-08', 380000.00
    UNION ALL SELECT '2026-09', 390000.00
    UNION ALL SELECT '2026-10', 400000.00
    UNION ALL SELECT '2026-11', 410000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_sales_mat_' || v.period, 'tnt_demo', 'SALES', 'MATERIAL', 'mat_demo_001',
       '智能终端 X1', v.period, v.actual_value, 'CNY', 'CRM', TIMESTAMP '2026-12-18 02:10:00',
       TIMESTAMP '2026-12-18 02:10:00'
FROM (
    SELECT '2026-01' AS period, 210000.00 AS actual_value
    UNION ALL SELECT '2026-02', 218000.00
    UNION ALL SELECT '2026-03', 225000.00
    UNION ALL SELECT '2026-04', 220000.00
    UNION ALL SELECT '2026-05', 232000.00
    UNION ALL SELECT '2026-06', 240000.00
    UNION ALL SELECT '2026-07', 246000.00
    UNION ALL SELECT '2026-08', 250000.00
    UNION ALL SELECT '2026-09', 258000.00
    UNION ALL SELECT '2026-10', 265000.00
    UNION ALL SELECT '2026-11', 272000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_cash_' || v.period, 'tnt_demo', 'CASHFLOW', 'TOTAL', 'all', '全公司',
       v.period, v.actual_value, 'CNY', 'FIN', TIMESTAMP '2026-12-18 02:20:00',
       TIMESTAMP '2026-12-18 02:20:00'
FROM (
    SELECT '2026-01' AS period, 320000.00 AS actual_value
    UNION ALL SELECT '2026-02', 350000.00
    UNION ALL SELECT '2026-03', 310000.00
    UNION ALL SELECT '2026-04', 380000.00
    UNION ALL SELECT '2026-05', 360000.00
    UNION ALL SELECT '2026-06', 400000.00
    UNION ALL SELECT '2026-07', 390000.00
    UNION ALL SELECT '2026-08', 420000.00
    UNION ALL SELECT '2026-09', 410000.00
    UNION ALL SELECT '2026-10', 450000.00
    UNION ALL SELECT '2026-11', 470000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_revenue_' || v.period, 'tnt_demo', 'REVENUE', 'TOTAL', 'all', '全公司',
       v.period, v.actual_value, 'CNY', 'FIN', TIMESTAMP '2026-12-18 02:25:00',
       TIMESTAMP '2026-12-18 02:25:00'
FROM (
    SELECT '2026-01' AS period, 1000000.00 AS actual_value
    UNION ALL SELECT '2026-02', 1050000.00
    UNION ALL SELECT '2026-03', 1100000.00
    UNION ALL SELECT '2026-04', 1080000.00
    UNION ALL SELECT '2026-05', 1120000.00
    UNION ALL SELECT '2026-06', 1150000.00
    UNION ALL SELECT '2026-07', 1180000.00
    UNION ALL SELECT '2026-08', 1200000.00
    UNION ALL SELECT '2026-09', 620000.00
    UNION ALL SELECT '2026-10', 1160000.00
    UNION ALL SELECT '2026-11', 1190000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_cost_' || v.period, 'tnt_demo', 'COST', 'TOTAL', 'all', '全公司',
       v.period, v.actual_value, 'CNY', 'FIN', TIMESTAMP '2026-12-18 02:30:00',
       TIMESTAMP '2026-12-18 02:30:00'
FROM (
    SELECT '2026-01' AS period, 700000.00 AS actual_value
    UNION ALL SELECT '2026-02', 710000.00
    UNION ALL SELECT '2026-03', 705000.00
    UNION ALL SELECT '2026-04', 715000.00
    UNION ALL SELECT '2026-05', 720000.00
    UNION ALL SELECT '2026-06', 718000.00
    UNION ALL SELECT '2026-07', 722000.00
    UNION ALL SELECT '2026-08', 725000.00
    UNION ALL SELECT '2026-09', 730000.00
    UNION ALL SELECT '2026-10', 860000.00
    UNION ALL SELECT '2026-11', 735000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_inventory_' || v.period, 'tnt_demo', 'INVENTORY', 'WAREHOUSE', 'wh_east',
       '华东成品仓', v.period, v.actual_value, 'CNY', 'SCM', TIMESTAMP '2026-12-18 02:35:00',
       TIMESTAMP '2026-12-18 02:35:00'
FROM (
    SELECT '2026-01' AS period, 800000.00 AS actual_value
    UNION ALL SELECT '2026-02', 820000.00
    UNION ALL SELECT '2026-03', 790000.00
    UNION ALL SELECT '2026-04', 810000.00
    UNION ALL SELECT '2026-05', 830000.00
    UNION ALL SELECT '2026-06', 815000.00
    UNION ALL SELECT '2026-07', 825000.00
    UNION ALL SELECT '2026-08', 840000.00
    UNION ALL SELECT '2026-09', 835000.00
    UNION ALL SELECT '2026-10', 1500000.00
    UNION ALL SELECT '2026-11', 845000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_demo_collection_' || v.period, 'tnt_demo', 'COLLECTION', 'TOTAL', 'all', '全公司',
       v.period, v.actual_value, 'CNY', 'FIN', TIMESTAMP '2026-12-18 02:40:00',
       TIMESTAMP '2026-12-18 02:40:00'
FROM (
    SELECT '2026-01' AS period, 900000.00 AS actual_value
    UNION ALL SELECT '2026-02', 910000.00
    UNION ALL SELECT '2026-03', 880000.00
    UNION ALL SELECT '2026-04', 920000.00
    UNION ALL SELECT '2026-05', 930000.00
    UNION ALL SELECT '2026-06', 900000.00
    UNION ALL SELECT '2026-07', 940000.00
    UNION ALL SELECT '2026-08', 950000.00
    UNION ALL SELECT '2026-09', 920000.00
    UNION ALL SELECT '2026-10', 930000.00
    UNION ALL SELECT '2026-11', 560000.00
) v;

-- ---------------------------------------------------------------- 历史经营序列（tnt_second）

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_second_sales_east_' || v.period, 'tnt_second', 'SALES', 'REGION', 'rg_east', '华东',
       v.period, v.actual_value, 'CNY', 'CRM', TIMESTAMP '2026-12-18 03:00:00',
       TIMESTAMP '2026-12-18 03:00:00'
FROM (
    SELECT '2026-01' AS period, 600000.00 AS actual_value
    UNION ALL SELECT '2026-02', 610000.00
    UNION ALL SELECT '2026-03', 605000.00
    UNION ALL SELECT '2026-04', 620000.00
    UNION ALL SELECT '2026-05', 630000.00
    UNION ALL SELECT '2026-06', 628000.00
    UNION ALL SELECT '2026-07', 640000.00
    UNION ALL SELECT '2026-08', 650000.00
    UNION ALL SELECT '2026-09', 645000.00
    UNION ALL SELECT '2026-10', 660000.00
    UNION ALL SELECT '2026-11', 668000.00
) v;

INSERT INTO ai_observation (id, tenant_id, series_type, subject_type, subject_id, subject_name,
                            period, actual_value, currency, source_domain, synced_at, created_at)
SELECT 'obs_second_revenue_' || v.period, 'tnt_second', 'REVENUE', 'TOTAL', 'all', '全公司',
       v.period, v.actual_value, 'CNY', 'FIN', TIMESTAMP '2026-12-18 03:10:00',
       TIMESTAMP '2026-12-18 03:10:00'
FROM (
    SELECT '2026-01' AS period, 620000.00 AS actual_value
    UNION ALL SELECT '2026-02', 630000.00
    UNION ALL SELECT '2026-03', 625000.00
    UNION ALL SELECT '2026-04', 640000.00
    UNION ALL SELECT '2026-05', 645000.00
    UNION ALL SELECT '2026-06', 650000.00
    UNION ALL SELECT '2026-07', 660000.00
    UNION ALL SELECT '2026-08', 665000.00
    UNION ALL SELECT '2026-09', 410000.00
    UNION ALL SELECT '2026-10', 670000.00
    UNION ALL SELECT '2026-11', 680000.00
) v;

-- ---------------------------------------------------------------- 预测样本（已完成的预测批次）

INSERT INTO ai_forecast_run (id, tenant_id, run_no, target_type, subject_type, subject_id,
                             subject_name, algorithm, model_code, horizon, period_from, period_to,
                             history_points, backtest_points, confidence_level, mape, bias_rate,
                             accuracy_rate, backtest_json, parameters_json, status, triggered_by,
                             source_run_id, operator_id, operator_name, created_at, completed_at)
VALUES ('fcst_demo_run_001', 'tnt_demo', 'FC202612180001', 'SALES', 'REGION', 'rg_east', '华东',
        'LINEAR_REGRESSION', 'fcst_sales_lr', 3, '2026-12', '2027-02', 11, 3, 0.9500,
        1.8500, -1.7200, 98.1500,
        '[{"period":"2026-09","actual":1210000.00,"predicted":1198900.00,"errorRate":0.92},{"period":"2026-10","actual":1250000.00,"predicted":1226900.00,"errorRate":1.85},{"period":"2026-11","actual":1280000.00,"predicted":1254900.00,"errorRate":1.96}]',
        '{"windowSize":3,"alpha":0.4,"backtestPoints":3}', 'SUCCEEDED', 'MANUAL', NULL,
        'u_dai_analyst', '数据运营组', TIMESTAMP '2026-12-18 09:00:00',
        TIMESTAMP '2026-12-18 09:00:01');

INSERT INTO ai_forecast_point (id, tenant_id, run_id, period, forecast_value, lower_bound,
                               upper_bound, actual_value, created_at)
VALUES ('fcst_demo_pt_001', 'tnt_demo', 'fcst_demo_run_001', '2026-12', 1308900.00, 1268900.00,
        1348900.00, NULL, TIMESTAMP '2026-12-18 09:00:01'),
       ('fcst_demo_pt_002', 'tnt_demo', 'fcst_demo_run_001', '2027-01', 1336900.00, 1296900.00,
        1376900.00, NULL, TIMESTAMP '2026-12-18 09:00:01'),
       ('fcst_demo_pt_003', 'tnt_demo', 'fcst_demo_run_001', '2027-02', 1364900.00, 1324900.00,
        1404900.00, NULL, TIMESTAMP '2026-12-18 09:00:01');

-- ---------------------------------------------------------------- 风险模型配置

INSERT INTO ai_risk_model (id, tenant_id, code, name, risk_type, weights_json, thresholds_json,
                           status, description, model_version, updated_by, created_at, updated_at)
SELECT 'rmdl_' || a.code || '_' || t.tenant_id, t.tenant_id, a.code, a.name, a.risk_type,
       a.weights_json, a.thresholds_json, 'ACTIVE', a.description, 1, 'u_dai_owner',
       TIMESTAMP '2026-12-01 09:30:00', TIMESTAMP '2026-12-18 09:30:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'risk_churn_v1' AS code, '客户流失评分基线' AS name, 'CHURN' AS risk_type,
           '{"activity":0.25,"frequency":0.20,"decline":0.30,"complaint":0.25}' AS weights_json,
           '{"high":70,"medium":35,"activityByMonths":[0,0,30,55,75,95],"complaintWeight":25,"ticketWeight":10}' AS thresholds_json,
           '活跃度/订单频次/金额下滑/投诉工单四类特征加权，阈值可配置' AS description
    UNION ALL SELECT 'risk_anomaly_v1', '经营异常检测基线', 'BUSINESS_ANOMALY', NULL,
           '{"zscore":2.5,"window":6,"minPoints":4,"highDeviation":0.30,"mediumDeviation":0.15}',
           '滚动窗口 Z 分数离群点检测，覆盖收入/成本/库存/回款序列'
) a;

-- ---------------------------------------------------------------- 客户流失分层

INSERT INTO ai_churn_score (id, tenant_id, customer_id, customer_name, region, level, score,
                            activity_score, frequency_score, decline_score, complaint_score,
                            order_count_recent, order_count_previous, amount_recent,
                            amount_previous, complaint_count, ticket_count, last_order_period,
                            features_json, model_code, evaluated_at, created_at, updated_at)
VALUES
 ('churn_demo_001', 'tnt_demo', 'cus_demo_001', '华辰制造', '华东', 'HIGH', 71.69,
  75.00, 66.67, 65.38, 80.00, 2, 6, 180000.00, 520000.00, 2, 3, '2026-07',
  '[{"code":"activity","label":"活跃度","weight":0.25,"dimensionScore":75.00,"contribution":18.75,"value":"距最近成交 4 个月"},{"code":"frequency","label":"订单频次","weight":0.20,"dimensionScore":66.67,"contribution":13.33,"value":"近 3 月 2 单 / 前 3 月 6 单"},{"code":"decline","label":"金额下滑","weight":0.30,"dimensionScore":65.38,"contribution":19.61,"value":"近期 18.00 万 / 前期 52.00 万"},{"code":"complaint","label":"投诉工单","weight":0.25,"dimensionScore":80.00,"contribution":20.00,"value":"投诉 2 次 / 工单 3 单"}]',
  'risk_churn_v1', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-01 08:00:00',
  TIMESTAMP '2026-12-18 08:00:00'),
 ('churn_demo_002', 'tnt_demo', 'cus_demo_002', '恒远软件', '华南', 'LOW', 2.50,
  0.00, 0.00, 0.00, 10.00, 5, 5, 480000.00, 460000.00, 0, 1, '2026-10',
  '[{"code":"activity","label":"活跃度","weight":0.25,"dimensionScore":0.00,"contribution":0.00,"value":"距最近成交 1 个月"},{"code":"frequency","label":"订单频次","weight":0.20,"dimensionScore":0.00,"contribution":0.00,"value":"近 3 月 5 单 / 前 3 月 5 单"},{"code":"decline","label":"金额下滑","weight":0.30,"dimensionScore":0.00,"contribution":0.00,"value":"近期 48.00 万 / 前期 46.00 万"},{"code":"complaint","label":"投诉工单","weight":0.25,"dimensionScore":10.00,"contribution":2.50,"value":"投诉 0 次 / 工单 1 单"}]',
  'risk_churn_v1', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-01 08:00:00',
  TIMESTAMP '2026-12-18 08:00:00'),
 ('churn_demo_003', 'tnt_demo', 'cus_demo_003', '云岭科技', '华北', 'MEDIUM', 38.18,
  30.00, 40.00, 38.10, 45.00, 3, 5, 260000.00, 420000.00, 1, 2, '2026-09',
  '[{"code":"activity","label":"活跃度","weight":0.25,"dimensionScore":30.00,"contribution":7.50,"value":"距最近成交 2 个月"},{"code":"frequency","label":"订单频次","weight":0.20,"dimensionScore":40.00,"contribution":8.00,"value":"近 3 月 3 单 / 前 3 月 5 单"},{"code":"decline","label":"金额下滑","weight":0.30,"dimensionScore":38.10,"contribution":11.43,"value":"近期 26.00 万 / 前期 42.00 万"},{"code":"complaint","label":"投诉工单","weight":0.25,"dimensionScore":45.00,"contribution":11.25,"value":"投诉 1 次 / 工单 2 单"}]',
  'risk_churn_v1', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-01 08:00:00',
  TIMESTAMP '2026-12-18 08:00:00'),
 ('churn_demo_004', 'tnt_demo', 'cus_demo_004', '北岸实业', '华东', 'HIGH', 93.24,
  95.00, 85.71, 91.18, 100.00, 1, 7, 60000.00, 680000.00, 3, 5, '2026-04',
  '[{"code":"activity","label":"活跃度","weight":0.25,"dimensionScore":95.00,"contribution":23.75,"value":"距最近成交 7 个月"},{"code":"frequency","label":"订单频次","weight":0.20,"dimensionScore":85.71,"contribution":17.14,"value":"近 3 月 1 单 / 前 3 月 7 单"},{"code":"decline","label":"金额下滑","weight":0.30,"dimensionScore":91.18,"contribution":27.35,"value":"近期 6.00 万 / 前期 68.00 万"},{"code":"complaint","label":"投诉工单","weight":0.25,"dimensionScore":100.00,"contribution":25.00,"value":"投诉 3 次 / 工单 5 单"}]',
  'risk_churn_v1', TIMESTAMP '2026-12-18 08:00:00', TIMESTAMP '2026-12-01 08:00:00',
  TIMESTAMP '2026-12-18 08:00:00'),
 ('churn_second_001', 'tnt_second', 'cus_second_001', '江南精工', '华东', 'MEDIUM', 63.96,
  75.00, 66.67, 68.75, 45.00, 2, 6, 150000.00, 480000.00, 1, 2, '2026-07',
  '[{"code":"activity","label":"活跃度","weight":0.25,"dimensionScore":75.00,"contribution":18.75,"value":"距最近成交 4 个月"},{"code":"frequency","label":"订单频次","weight":0.20,"dimensionScore":66.67,"contribution":13.33,"value":"近 3 月 2 单 / 前 3 月 6 单"},{"code":"decline","label":"金额下滑","weight":0.30,"dimensionScore":68.75,"contribution":20.63,"value":"近期 15.00 万 / 前期 48.00 万"},{"code":"complaint","label":"投诉工单","weight":0.25,"dimensionScore":45.00,"contribution":11.25,"value":"投诉 1 次 / 工单 2 单"}]',
  'risk_churn_v1', TIMESTAMP '2026-12-18 08:10:00', TIMESTAMP '2026-12-01 08:10:00',
  TIMESTAMP '2026-12-18 08:10:00'),
 ('churn_second_002', 'tnt_second', 'cus_second_002', '明州部件', '华东', 'LOW', 0.00,
  0.00, 0.00, 0.00, 0.00, 4, 4, 300000.00, 290000.00, 0, 0, '2026-11',
  '[{"code":"activity","label":"活跃度","weight":0.25,"dimensionScore":0.00,"contribution":0.00,"value":"距最近成交 1 个月"},{"code":"frequency","label":"订单频次","weight":0.20,"dimensionScore":0.00,"contribution":0.00,"value":"近 3 月 4 单 / 前 3 月 4 单"},{"code":"decline","label":"金额下滑","weight":0.30,"dimensionScore":0.00,"contribution":0.00,"value":"近期 30.00 万 / 前期 29.00 万"},{"code":"complaint","label":"投诉工单","weight":0.25,"dimensionScore":0.00,"contribution":0.00,"value":"投诉 0 次 / 工单 0 单"}]',
  'risk_churn_v1', TIMESTAMP '2026-12-18 08:10:00', TIMESTAMP '2026-12-01 08:10:00',
  TIMESTAMP '2026-12-18 08:10:00');

-- ---------------------------------------------------------------- 经营异常点

INSERT INTO ai_anomaly_point (id, tenant_id, series_type, subject_id, subject_name, period,
                              actual_value, expected_value, deviation_rate, zscore, direction,
                              severity, method, detected_at, created_at)
VALUES
 ('anom_demo_rev_0901', 'tnt_demo', 'REVENUE', 'all', '全公司', '2026-09', 620000.00,
  1138333.33, -0.4553, -11.1000, 'LOW', 'HIGH', 'ZSCORE',
  TIMESTAMP '2026-12-18 08:20:00', TIMESTAMP '2026-12-18 08:20:00'),
 ('anom_demo_cost_1001', 'tnt_demo', 'COST', 'all', '全公司', '2026-10', 860000.00,
  721666.67, 0.1917, 25.6000, 'HIGH', 'MEDIUM', 'ZSCORE',
  TIMESTAMP '2026-12-18 08:20:00', TIMESTAMP '2026-12-18 08:20:00'),
 ('anom_demo_inv_1001', 'tnt_demo', 'INVENTORY', 'wh_east', '华东成品仓', '2026-10', 1500000.00,
  825833.33, 0.8163, 58.0000, 'HIGH', 'HIGH', 'ZSCORE',
  TIMESTAMP '2026-12-18 08:20:00', TIMESTAMP '2026-12-18 08:20:00'),
 ('anom_demo_col_1101', 'tnt_demo', 'COLLECTION', 'all', '全公司', '2026-11', 560000.00,
  928333.33, -0.3968, -21.4000, 'LOW', 'HIGH', 'ZSCORE',
  TIMESTAMP '2026-12-18 08:20:00', TIMESTAMP '2026-12-18 08:20:00'),
 ('anom_second_rev_0901', 'tnt_second', 'REVENUE', 'all', '全公司', '2026-09', 410000.00,
  646666.67, -0.3660, -12.3000, 'LOW', 'HIGH', 'ZSCORE',
  TIMESTAMP '2026-12-18 08:30:00', TIMESTAMP '2026-12-18 08:30:00');

-- ---------------------------------------------------------------- 风险预警

INSERT INTO ai_risk_alert (id, tenant_id, alert_no, risk_type, source_id, subject_id, subject_name,
                           level, title, detail, status, detected_at, acked_by, acked_at,
                           created_at)
VALUES
 ('alert_demo_001', 'tnt_demo', 'AL202612180001', 'CHURN', 'cus_demo_004', 'cus_demo_004',
  '北岸实业', 'HIGH', '客户流失高风险：北岸实业',
  '综合评分 93.24，距最近成交 7 个月，订单频次与金额大幅下滑，近 90 天投诉 3 次、工单 5 单',
  'OPEN', TIMESTAMP '2026-12-18 08:00:00', NULL, NULL, TIMESTAMP '2026-12-18 08:00:00'),
 ('alert_demo_002', 'tnt_demo', 'AL202612180002', 'ANOMALY', 'REVENUE:all:2026-09', 'all',
  '全公司', 'HIGH', '经营异常：2026-09 营业收入异常下跌',
  '营业收入 62.00 万，低于滚动窗口期望 113.83 万，偏离 -45.53%，Z 分数 -11.10',
  'ACKNOWLEDGED', TIMESTAMP '2026-12-18 08:20:00', 'u_dai_analyst',
  TIMESTAMP '2026-12-18 10:00:00', TIMESTAMP '2026-12-18 08:20:00'),
 ('alert_demo_003', 'tnt_demo', 'AL202612180003', 'ANOMALY', 'INVENTORY:wh_east:2026-10', 'wh_east',
  '华东成品仓', 'HIGH', '经营异常：2026-10 库存金额异常上升',
  '库存金额 150.00 万，高于滚动窗口期望 82.58 万，偏离 +81.63%，Z 分数 58.00',
  'OPEN', TIMESTAMP '2026-12-18 08:20:00', NULL, NULL, TIMESTAMP '2026-12-18 08:20:00'),
 ('alert_second_001', 'tnt_second', 'AL202612180101', 'ANOMALY', 'REVENUE:all:2026-09', 'all',
  '全公司', 'HIGH', '经营异常：2026-09 营业收入异常下跌',
  '营业收入 41.00 万，低于滚动窗口期望 64.67 万，偏离 -36.60%，Z 分数 -12.30',
  'OPEN', TIMESTAMP '2026-12-18 08:30:00', NULL, NULL, TIMESTAMP '2026-12-18 08:30:00');

-- ---------------------------------------------------------------- 审单规则

INSERT INTO ai_review_rule (id, tenant_id, code, name, doc_type, rule_type, severity,
                            threshold_value, threshold_text, suggestion, status, description,
                            updated_by, created_at, updated_at)
SELECT 'rrule_' || a.code || '_' || t.tenant_id, t.tenant_id, a.code, a.name, a.doc_type,
       a.rule_type, a.severity, a.threshold_value, a.threshold_text, a.suggestion, 'ACTIVE',
       a.description, 'u_dai_owner', TIMESTAMP '2026-12-01 10:00:00',
       TIMESTAMP '2026-12-18 10:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'rule_expense_limit' AS code, '报销单笔超标准' AS name, 'EXPENSE' AS doc_type,
           'LIMIT' AS rule_type, 'HIGH' AS severity, 5000.00 AS threshold_value,
           NULL AS threshold_text, '超标准部分需补充审批说明后再确认' AS suggestion,
           '差旅与业务招待单笔报销超过 5,000 元' AS description
    UNION ALL SELECT 'rule_expense_evidence', '报销附件缺失', 'EXPENSE', 'EVIDENCE', 'MEDIUM',
           1.00, NULL, '补充发票影像与审批附件', '报销单附件数量少于 1 个'
    UNION ALL SELECT 'rule_invoice_duplicate', '重复票据', 'INVOICE', 'DUPLICATE', 'HIGH',
           NULL, '同供应商同金额 30 天内重复', '核对是否重复报销并暂缓确认', '同供应商同金额短周期重复开票'
    UNION ALL SELECT 'rule_invoice_tax', '发票税率异常', 'INVOICE', 'COMPLIANCE', 'MEDIUM',
           NULL, '0.01,0.03,0.06,0.09,0.13', '税率不在允许范围，核对发票税率与货物类别', '增值税发票税率白名单'
    UNION ALL SELECT 'rule_contract_limit', '合同超授权额度', 'CONTRACT', 'LIMIT', 'HIGH',
           500000.00, NULL, '超授权额度需上报分管领导审批', '单份合同金额超过 500,000 元'
    UNION ALL SELECT 'rule_vendor_risk', '异常供应商', 'ALL', 'VENDOR', 'HIGH',
           NULL, 'WATCH,HIGH', '核验供应商资质与历史交易记录', '供应商风险等级为关注或高风险'
) a;

-- ---------------------------------------------------------------- 审单建议样本

INSERT INTO ai_review_case (id, tenant_id, case_no, doc_type, doc_id, doc_no, title,
                            applicant_id, applicant_name, department, amount, currency, vendor_id,
                            vendor_name, vendor_risk_level, attachment_count, tax_rate, status,
                            risk_score, risk_level, model_code, recommendation, submitted_at,
                            reviewed_at, reviewer_id, reviewer_name, decision, review_comment,
                            created_at, updated_at)
VALUES
 ('case_demo_exp_001', 'tnt_demo', 'AIC202612150001', 'EXPENSE', 'exp_demo_001',
  'EXP202612010001', '华东区域客户拜访差旅报销', 'u_emp_zhangsan', '张三', '财务共享中心',
  8600.00, 'CNY', 'vnd_demo_travel', '康辉商旅', 'NORMAL', 0, NULL, 'PENDING', 60.00, 'HIGH',
  'rule_model_v1', '建议退回补充附件并说明超标准原因',
  TIMESTAMP '2026-12-15 09:00:00', NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-15 09:00:00', TIMESTAMP '2026-12-15 09:00:00'),
 ('case_demo_inv_001', 'tnt_demo', 'AIC202612010001', 'INVOICE', 'inv_demo_001',
  'INV202612010001', '云海科技技术服务发票', 'u_emp_lisi', '李四', '采购部', 126000.00, 'CNY',
  'vnd_demo_cloud', '云海科技', 'NORMAL', 1, 0.2000, 'PENDING', 20.00, 'LOW', 'rule_model_v1',
  '建议核对发票税率后按常规流程确认', TIMESTAMP '2026-12-01 10:00:00', NULL, NULL, NULL, NULL,
  NULL, TIMESTAMP '2026-12-01 10:00:00', TIMESTAMP '2026-12-01 10:00:00'),
 ('case_demo_inv_002', 'tnt_demo', 'AIC202612050001', 'INVOICE', 'inv_demo_002',
  'INV202612050002', '云海科技技术服务发票（补录）', 'u_emp_lisi', '李四', '采购部',
  126000.00, 'CNY', 'vnd_demo_cloud', '云海科技', 'NORMAL', 2, 0.1300, 'PENDING', 40.00,
  'MEDIUM', 'rule_model_v1', '建议核对是否与 INV202612010001 重复后确认',
  TIMESTAMP '2026-12-05 10:00:00', NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-05 10:00:00', TIMESTAMP '2026-12-05 10:00:00'),
 ('case_demo_con_001', 'tnt_demo', 'AIC202612150002', 'CONTRACT', 'con_demo_001',
  'CON202612150003', '华东生产基地扩建施工合同', 'u_emp_wangwu', '王五', '工程管理部',
  780000.00, 'CNY', 'vnd_demo_construction', '恒基建设', 'HIGH', 1, NULL, 'PENDING', 80.00,
  'HIGH', 'rule_model_v1', '建议上报分管领导并核验供应商资质',
  TIMESTAMP '2026-12-15 11:00:00', NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-15 11:00:00', TIMESTAMP '2026-12-15 11:00:00'),
 ('case_second_exp_001', 'tnt_second', 'AIC202612040001', 'EXPENSE', 'exp_second_001',
  'EXP202612040005', '制造基地供应商现场审核差旅', 'u_emp_lisi2', '李四', '采购部', 2400.00,
  'CNY', 'vnd_second_travel', '江南商旅', 'NORMAL', 2, NULL, 'PENDING', 0.00, 'LOW',
  'rule_model_v1', '未发现合规风险，可按常规流程处理',
  TIMESTAMP '2026-12-04 09:00:00', NULL, NULL, NULL, NULL, NULL,
  TIMESTAMP '2026-12-04 09:00:00', TIMESTAMP '2026-12-04 09:00:00');

INSERT INTO ai_review_finding (id, tenant_id, case_id, rule_code, finding_type, severity, message,
                               suggestion, evidence_json, source, created_at)
VALUES
 ('find_demo_exp_limit', 'tnt_demo', 'case_demo_exp_001', 'rule_expense_limit', 'LIMIT', 'HIGH',
  '报销金额 8,600.00 元超过单笔标准 5,000.00 元',
  '超标准部分需补充审批说明后再确认',
  '{"amount":8600.00,"threshold":5000.00,"ratio":1.72}', 'RULE',
  TIMESTAMP '2026-12-15 09:00:00'),
 ('find_demo_exp_evidence', 'tnt_demo', 'case_demo_exp_001', 'rule_expense_evidence', 'EVIDENCE',
  'MEDIUM', '报销单未上传任何发票或审批附件', '补充发票影像与审批附件',
  '{"attachmentCount":0,"required":1}', 'RULE', TIMESTAMP '2026-12-15 09:00:00'),
 ('find_demo_inv_tax', 'tnt_demo', 'case_demo_inv_001', 'rule_invoice_tax', 'COMPLIANCE',
  'MEDIUM', '发票税率 20.00% 不在允许范围（1%/3%/6%/9%/13%）',
  '税率不在允许范围，核对发票税率与货物类别',
  '{"taxRate":0.20,"allowed":[0.01,0.03,0.06,0.09,0.13]}', 'RULE',
  TIMESTAMP '2026-12-01 10:00:00'),
 ('find_demo_inv_dup', 'tnt_demo', 'case_demo_inv_002', 'rule_invoice_duplicate', 'DUPLICATE',
  'HIGH', '与 2026-12-01 提交的 INV202612010001 同供应商同金额（126,000.00 元）',
  '核对是否重复报销并暂缓确认',
  '{"duplicateDocNo":"INV202612010001","vendorName":"云海科技","amount":126000.00}', 'RULE',
  TIMESTAMP '2026-12-05 10:00:00'),
 ('find_demo_con_limit', 'tnt_demo', 'case_demo_con_001', 'rule_contract_limit', 'LIMIT', 'HIGH',
  '合同金额 780,000.00 元超过授权额度 500,000.00 元',
  '超授权额度需上报分管领导审批',
  '{"amount":780000.00,"threshold":500000.00,"ratio":1.56}', 'RULE',
  TIMESTAMP '2026-12-15 11:00:00'),
 ('find_demo_con_vendor', 'tnt_demo', 'case_demo_con_001', 'rule_vendor_risk', 'VENDOR', 'HIGH',
  '供应商「恒基建设」风险等级为 HIGH', '核验供应商资质与历史交易记录',
  '{"vendorId":"vnd_demo_construction","vendorRiskLevel":"HIGH"}', 'RULE',
  TIMESTAMP '2026-12-15 11:00:00');

-- ---------------------------------------------------------------- 受限问答口径目录

INSERT INTO ai_assistant_catalog (id, tenant_id, code, name, category, source_type,
                                  source_domain, metric_code, caliber, unit, keywords,
                                  source_version, status, created_at, updated_at)
SELECT 'cat_' || a.code || '_' || t.tenant_id, t.tenant_id, a.code, a.name, a.category,
       a.source_type, a.source_domain, a.metric_code, a.caliber, a.unit, a.keywords,
       a.source_version, 'ACTIVE', TIMESTAMP '2026-12-01 11:00:00',
       TIMESTAMP '2026-12-18 11:00:00'
FROM (SELECT 'tnt_demo' AS tenant_id UNION ALL SELECT 'tnt_second') t
CROSS JOIN (
    SELECT 'metric_revenue' AS code, '营业收入' AS name, 'METRIC' AS category,
           'BI_METRIC' AS source_type, 'BI' AS source_domain, 'metric_revenue' AS metric_code,
           '含税收入按订单确认期间归集，退款冲减当期；口径由数据域指标中心维护，版本 v1' AS caliber,
           'CNY' AS unit, '收入,营收,销售额,revenue' AS keywords, 1 AS source_version
    UNION ALL SELECT 'metric_gross_margin', '毛利率', 'METRIC', 'BI_METRIC', 'BI',
           'metric_gross_margin', '（营业收入 - 交付成本）/ 营业收入，按期间与区域口径，版本 v1',
           '%', '毛利率,毛利,margin', 1
    UNION ALL SELECT 'metric_ar_overdue', '应收逾期金额', 'METRIC', 'BI_METRIC', 'BI',
           'metric_ar_overdue', '应收账龄超过合同账期的未回款金额，按客户与期间归集，版本 v1',
           'CNY', '应收,逾期,回款,账龄', 1
    UNION ALL SELECT 'forecast_sales', '销售预测口径', 'FORECAST', 'AI_DEFINITION', 'AI',
           NULL, '按客户/物料/区域历史序列建模，可选移动平均、指数平滑与线性回归，输出预测值与置信区间；准确率用回测 MAPE 与偏差率衡量',
           'CNY', '预测,销售预测,forecast,现金流预测', 1
    UNION ALL SELECT 'risk_churn', '客户流失预警口径', 'RISK', 'AI_DEFINITION', 'AI', NULL,
           '活跃度、订单频次、金额下滑、投诉工单四类特征加权评分，输出高/中/低分层与特征贡献，权重与阈值可配置',
           NULL, '流失,客户风险,churn,预警', 1
    UNION ALL SELECT 'risk_anomaly', '经营异常检测口径', 'RISK', 'AI_DEFINITION', 'AI', NULL,
           '收入、成本、库存、回款序列按滚动窗口计算期望值与 Z 分数，超过阈值判定离群点，按偏离幅度分层',
           NULL, '异常,离群,经营异常,库存异常,回款异常', 1
    UNION ALL SELECT 'audit_expense', '智能审单口径', 'REVIEW', 'AI_DEFINITION', 'AI', NULL,
           '规则引擎 + 模型建议输出合规风险分、重复票据、超标准与异常供应商提示，仅提供建议，不自动过账，人工确认后留痕',
           NULL, '审单,报销,发票,合同,合规', 1
) a;

-- ---------------------------------------------------------------- 问答样例

INSERT INTO ai_assistant_question (id, tenant_id, question_no, question_text, category, intent,
                                   status, asked_by, asked_by_name, asked_at, created_at)
VALUES
 ('q_demo_001', 'tnt_demo', 'QA202612180001', '华东区域下一季度销售预测是多少？', 'SALES',
  'FORECAST', 'ANSWERED', 'u_dai_analyst', '数据运营组', TIMESTAMP '2026-12-18 11:10:00',
  TIMESTAMP '2026-12-18 11:10:00'),
 ('q_demo_002', 'tnt_demo', 'QA202612180002', '昨天火星基地的收入是多少？', 'METRIC',
  'UNKNOWN', 'NO_DATA', 'u_dai_analyst', '数据运营组', TIMESTAMP '2026-12-18 11:20:00',
  TIMESTAMP '2026-12-18 11:20:00'),
 ('q_second_001', 'tnt_second', 'QA202612180101', '本区域销售预测是多少？', 'SALES',
  'FORECAST', 'ANSWERED', 'u_second_analyst', '制造基地运营组',
  TIMESTAMP '2026-12-18 11:30:00', TIMESTAMP '2026-12-18 11:30:00');

INSERT INTO ai_assistant_answer (id, tenant_id, question_id, answer_text, confidence,
                                 sources_json, calibers_json, query_json, created_at)
VALUES
 ('a_demo_001', 'tnt_demo', 'q_demo_001',
  '华东区域 2026-12 至 2027-02 销售预测（线性回归）：2026-12 约 1,308,900.00 元，2027-01 约 1,336,900.00 元，2027-02 约 1,364,900.00 元；回测 MAPE 1.85%，偏差率 -1.72%。',
  0.9200,
  '[{"type":"FORECAST_RUN","id":"fcst_demo_run_001","name":"华东区域销售预测 FC202612180001","detail":"线性回归，3 期预测，历史 11 期"},{"type":"OBSERVATION_SERIES","id":"SALES/REGION/rg_east","name":"华东区域销售序列","detail":"2026-01 至 2026-11 已确认销售"}]',
  '[{"code":"forecast_sales","name":"销售预测口径","caliber":"按客户/物料/区域历史序列建模，可选移动平均、指数平滑与线性回归，输出预测值与置信区间；准确率用回测 MAPE 与偏差率衡量","sourceDomain":"AI","version":1}]',
  '{"targetType":"SALES","subjectId":"rg_east","runId":"fcst_demo_run_001"}',
  TIMESTAMP '2026-12-18 11:10:00'),
 ('a_demo_002', 'tnt_demo', 'q_demo_002',
  '当前租户数据中没有与「火星基地」匹配的指标或业务数据，无法给出结论。请补充指标名称（如营业收入、毛利率）或统计期间。',
  0.0000, '[]', '[]', '{"intent":"UNKNOWN","reason":"未检索到匹配的口径或数据"}',
  TIMESTAMP '2026-12-18 11:20:00'),
 ('a_second_001', 'tnt_second', 'q_second_001',
  '华东区域 2026-12 销售预测（线性回归）：约 669,600.00 元（模型 fcst_sales_lr，历史 11 期，置信水平 95%）。',
  0.8600,
  '[{"type":"OBSERVATION_SERIES","id":"SALES/REGION/rg_east","name":"华东区域销售序列","detail":"2026-01 至 2026-11 已确认销售"}]',
  '[{"code":"forecast_sales","name":"销售预测口径","caliber":"按客户/物料/区域历史序列建模，可选移动平均、指数平滑与线性回归，输出预测值与置信区间；准确率用回测 MAPE 与偏差率衡量","sourceDomain":"AI","version":1}]',
  '{"targetType":"SALES","subjectId":"rg_east"}', TIMESTAMP '2026-12-18 11:30:00');
