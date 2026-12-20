-- 零售 P0 演示种子数据：门店、收银台、班次、门店库存、促销、全渠道渠道与订单、库存对账。
-- 两个演示租户（tnt_demo / tnt_second）数据独立，用于跨租户隔离验证。
-- 促销仅绑定演示门店 store_demo_001 / store_second_001，避免影响其他门店的自动化测试。

-- ---------------------------------------------------------------- 门店与收银台

INSERT INTO crm_retail_store (id, tenant_id, store_no, name, region, address, contact_name,
    contact_phone, status, remark, created_by, created_at, updated_at) VALUES
 ('store_demo_001', 'tnt_demo', 'ST-2026-0001', '上海南京东路旗舰店', '华东',
  '上海市黄浦区南京东路 288 号', '陈店长', '021-63001001', 'ACTIVE', '旗舰店含 4 台收银机',
  'u_demo_retail', TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('store_demo_002', 'tnt_demo', 'ST-2026-0002', '杭州湖滨银泰店', '华东',
  '浙江省杭州市上城区延安路 98 号', '周店长', '0571-87001002', 'ACTIVE', '社区店，支持自提',
  'u_demo_retail', TIMESTAMP '2026-02-10 09:00:00', TIMESTAMP '2026-12-18 09:00:00'),
 ('store_second_001', 'tnt_second', 'ST-2026-0001', '苏州工业园店', '华东',
  '江苏省苏州市工业园区星湖街 66 号', '吴店长', '0512-67001001', 'ACTIVE', '制造基地员工店',
  'u_second_retail', TIMESTAMP '2026-03-01 09:00:00', TIMESTAMP '2026-12-18 09:00:00');

INSERT INTO crm_retail_register (id, tenant_id, store_id, register_no, name, status, remark,
    created_by, created_at, updated_at) VALUES
 ('pos_demo_001', 'tnt_demo', 'store_demo_001', 'POS-01', '1 号收银台', 'ACTIVE', '人工收银',
  'u_demo_retail', TIMESTAMP '2026-01-05 09:10:00', TIMESTAMP '2026-01-05 09:10:00'),
 ('pos_demo_002', 'tnt_demo', 'store_demo_001', 'POS-02', '2 号收银台', 'ACTIVE', '人工收银',
  'u_demo_retail', TIMESTAMP '2026-01-05 09:10:00', TIMESTAMP '2026-01-05 09:10:00'),
 ('pos_demo_003', 'tnt_demo', 'store_demo_002', 'POS-01', '湖滨店 1 号收银台', 'ACTIVE', '人工收银',
  'u_demo_retail', TIMESTAMP '2026-02-10 09:10:00', TIMESTAMP '2026-02-10 09:10:00'),
 ('pos_second_001', 'tnt_second', 'store_second_001', 'POS-01', '园区店 1 号收银台', 'ACTIVE',
  '人工收银', 'u_second_retail', TIMESTAMP '2026-03-01 09:10:00', TIMESTAMP '2026-03-01 09:10:00');

-- ---------------------------------------------------------------- 班次

INSERT INTO crm_pos_shift (id, tenant_id, shift_no, store_id, store_name, register_id,
    register_no, cashier_id, cashier_name, status, opening_cash, cash_sales, cash_refunds,
    expected_cash, counted_cash, difference_amount, order_count, opened_at, closed_at, closed_by,
    remark, created_by, created_at, updated_at) VALUES
 ('shift_demo_001', 'tnt_demo', 'SH-2026-0001', 'store_demo_001', '上海南京东路旗舰店',
  'pos_demo_002', 'POS-02', 'u_demo_cashier', '王收银', 'OPEN', 500.00, 0.00, 0.00,
  500.00, NULL, NULL, 1, TIMESTAMP '2026-12-20 08:30:00', NULL, NULL, '早班进行中',
  'u_demo_cashier', TIMESTAMP '2026-12-20 08:30:00', TIMESTAMP '2026-12-20 08:30:00'),
 ('shift_second_001', 'tnt_second', 'SH-2026-0001', 'store_second_001', '苏州工业园店',
  'pos_second_001', 'POS-01', 'u_second_cashier', '李收银', 'OPEN', 300.00, 0.00, 0.00,
  300.00, NULL, NULL, 0, TIMESTAMP '2026-12-20 08:30:00', NULL, NULL, '早班进行中',
  'u_second_cashier', TIMESTAMP '2026-12-20 08:30:00', TIMESTAMP '2026-12-20 08:30:00');

-- ---------------------------------------------------------------- 门店库存

INSERT INTO crm_retail_inventory (id, tenant_id, store_id, store_name, sku_code, sku_name,
    on_hand_quantity, reserved_quantity, available_quantity, sold_quantity, unit_cost, created_at,
    updated_at) VALUES
 ('inv_demo_001', 'tnt_demo', 'store_demo_001', '上海南京东路旗舰店', 'SKU-RETAIL-001',
  '丰麟智能咖啡机 Pro', 20.0000, 0.0000, 20.0000, 1.0000, 820.0000,
  TIMESTAMP '2026-01-05 09:20:00', TIMESTAMP '2026-12-20 09:30:00'),
 ('inv_demo_002', 'tnt_demo', 'store_demo_001', '上海南京东路旗舰店', 'SKU-RETAIL-002',
  '丰麟胶囊咖啡 60 粒装', 120.0000, 0.0000, 120.0000, 0.0000, 45.0000,
  TIMESTAMP '2026-01-05 09:20:00', TIMESTAMP '2026-12-20 09:00:00'),
 ('inv_demo_003', 'tnt_demo', 'store_demo_001', '上海南京东路旗舰店', 'SKU-RETAIL-003',
  '丰麟保温随行杯 500ml', 60.0000, 0.0000, 60.0000, 0.0000, 68.0000,
  TIMESTAMP '2026-01-05 09:20:00', TIMESTAMP '2026-12-20 09:00:00'),
 ('inv_demo_004', 'tnt_demo', 'store_demo_002', '杭州湖滨银泰店', 'SKU-RETAIL-001',
  '丰麟智能咖啡机 Pro', 8.0000, 0.0000, 8.0000, 0.0000, 820.0000,
  TIMESTAMP '2026-02-10 09:20:00', TIMESTAMP '2026-12-20 09:00:00'),
 ('inv_demo_005', 'tnt_demo', 'store_demo_002', '杭州湖滨银泰店', 'SKU-RETAIL-002',
  '丰麟胶囊咖啡 60 粒装', 40.0000, 0.0000, 40.0000, 0.0000, 45.0000,
  TIMESTAMP '2026-02-10 09:20:00', TIMESTAMP '2026-12-20 09:00:00'),
 ('inv_second_001', 'tnt_second', 'store_second_001', '苏州工业园店', 'SKU-RETAIL-001',
  '丰麟智能咖啡机 Pro', 15.0000, 0.0000, 15.0000, 0.0000, 820.0000,
  TIMESTAMP '2026-03-01 09:20:00', TIMESTAMP '2026-12-20 09:00:00'),
 ('inv_second_002', 'tnt_second', 'store_second_001', '苏州工业园店', 'SKU-RETAIL-002',
  '丰麟胶囊咖啡 60 粒装', 50.0000, 0.0000, 50.0000, 0.0000, 45.0000,
  TIMESTAMP '2026-03-01 09:20:00', TIMESTAMP '2026-12-20 09:00:00');

-- ---------------------------------------------------------------- 促销

INSERT INTO crm_promo_campaign (id, tenant_id, campaign_no, name, type, status, priority,
    stackable, store_id, start_at, end_at, min_amount, discount_rate, reduce_amount, description,
    created_by, created_at, updated_at) VALUES
 ('promo_demo_001', 'tnt_demo', 'PR-2026-0001', '满 1000 减 100', 'FULL_REDUCTION', 'ACTIVE',
  100, FALSE, 'store_demo_001', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-31 23:59:59', 1000.00, NULL, 100.00, '旗舰店年末满减',
  'u_demo_retail', TIMESTAMP '2026-11-25 10:00:00', TIMESTAMP '2026-12-01 00:00:00'),
 ('promo_demo_002', 'tnt_demo', 'PR-2026-0002', '全场 9 折（待发布）', 'PERCENT_DISCOUNT',
  'DRAFT', 50, TRUE, 'store_demo_001', TIMESTAMP '2026-12-25 00:00:00',
  TIMESTAMP '2027-01-05 23:59:59', 0.00, 0.1000, NULL, '元旦活动待发布',
  'u_demo_retail', TIMESTAMP '2026-12-18 10:00:00', TIMESTAMP '2026-12-18 10:00:00'),
 ('promo_second_001', 'tnt_second', 'PR-2026-0001', '满 500 减 50', 'FULL_REDUCTION', 'ACTIVE',
  100, FALSE, 'store_second_001', TIMESTAMP '2026-12-01 00:00:00',
  TIMESTAMP '2026-12-31 23:59:59', 500.00, NULL, 50.00, '园区店员工内购',
  'u_second_retail', TIMESTAMP '2026-11-25 10:00:00', TIMESTAMP '2026-12-01 00:00:00');

INSERT INTO crm_promo_rule (id, tenant_id, campaign_id, sku_code, min_quantity, min_amount,
    discount_rate, reduce_amount, created_at) VALUES
 ('promo_rule_demo_001', 'tnt_demo', 'promo_demo_001', NULL, 0.0000, 1000.00, NULL, 100.00,
  TIMESTAMP '2026-11-25 10:00:00'),
 ('promo_rule_demo_002', 'tnt_demo', 'promo_demo_002', NULL, 0.0000, 0.00, 0.1000, NULL,
  TIMESTAMP '2026-12-18 10:00:00'),
 ('promo_rule_second_001', 'tnt_second', 'promo_second_001', NULL, 0.0000, 500.00, NULL, 50.00,
  TIMESTAMP '2026-11-25 10:00:00');

-- ---------------------------------------------------------------- POS 订单（离线补传示例）

INSERT INTO crm_pos_order (id, tenant_id, order_no, client_order_no, store_id, store_name,
    register_id, shift_id, member_id, member_name, status, sales_channel, offline_flag,
    subtotal_amount, discount_amount, promotion_discount_amount, total_amount, paid_amount,
    refunded_amount, currency, occurred_at, paid_at, synced_at, cancel_reason, remark, created_by,
    created_at, updated_at) VALUES
 ('pos_order_demo_001', 'tnt_demo', 'POS-2026-0001', 'OFFLINE-2026-0001', 'store_demo_001',
  '上海南京东路旗舰店', 'pos_demo_002', 'shift_demo_001', 'member_demo_001', '林会员',
  'PAID', 'STORE', TRUE, 1299.00, 0.00, 100.00, 1199.00, 1199.00, 0.00, 'CNY',
  TIMESTAMP '2026-12-20 09:25:00', TIMESTAMP '2026-12-20 09:30:00',
  TIMESTAMP '2026-12-20 09:31:00', NULL, '离线收银补传示例', 'u_demo_cashier',
  TIMESTAMP '2026-12-20 09:31:00', TIMESTAMP '2026-12-20 09:31:00');

INSERT INTO crm_pos_order_line (id, tenant_id, order_id, line_no, sku_code, sku_name, unit,
    quantity, list_price, unit_price, line_amount, discount_amount, promotion_discount_amount,
    net_amount, refunded_quantity, refunded_amount, remark, created_at) VALUES
 ('pos_line_demo_001', 'tnt_demo', 'pos_order_demo_001', 1, 'SKU-RETAIL-001',
  '丰麟智能咖啡机 Pro', '台', 1.0000, 1299.0000, 1299.0000, 1299.00, 0.00, 100.00, 1199.00,
  0.0000, 0.00, '满减优惠 100 元', TIMESTAMP '2026-12-20 09:31:00');

INSERT INTO crm_promo_allocation (id, tenant_id, order_id, order_line_id, campaign_id,
    campaign_name, rule_id, discount_amount, created_at) VALUES
 ('promo_alloc_demo_001', 'tnt_demo', 'pos_order_demo_001', 'pos_line_demo_001',
  'promo_demo_001', '满 1000 减 100', 'promo_rule_demo_001', 100.00,
  TIMESTAMP '2026-12-20 09:31:00');

INSERT INTO crm_pos_payment (id, tenant_id, order_id, payment_no, method, amount, status,
    transaction_no, paid_at, refunded_amount, remark, created_by, created_at, updated_at) VALUES
 ('pos_pay_demo_001', 'tnt_demo', 'pos_order_demo_001', 'PAY-2026-0001', 'WECHAT', 1199.00,
  'SUCCESS', 'WX2026122009300001', TIMESTAMP '2026-12-20 09:30:00', 0.00, '微信支付',
  'u_demo_cashier', TIMESTAMP '2026-12-20 09:31:00', TIMESTAMP '2026-12-20 09:31:00');

-- ---------------------------------------------------------------- 全渠道渠道与订单

INSERT INTO crm_omni_channel (id, tenant_id, channel_code, channel_name, channel_type, status,
    remark, created_at, updated_at) VALUES
 ('ch_demo_wechat', 'tnt_demo', 'WECHAT_MALL', '微信小程序商城', 'ONLINE', 'ACTIVE',
  '自营线上商城', TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ch_demo_douyin', 'tnt_demo', 'DOUYIN_SHOP', '抖音小店', 'THIRD_PARTY', 'ACTIVE',
  '第三方平台', TIMESTAMP '2026-02-01 09:00:00', TIMESTAMP '2026-02-01 09:00:00'),
 ('ch_demo_pickup', 'tnt_demo', 'STORE_PICKUP', '门店自提', 'PICKUP', 'ACTIVE',
  '线上下单门店自提', TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ch_second_wechat', 'tnt_second', 'WECHAT_MALL', '微信小程序商城', 'ONLINE', 'ACTIVE',
  '园区自营商城', TIMESTAMP '2026-03-01 09:00:00', TIMESTAMP '2026-03-01 09:00:00');

INSERT INTO crm_omni_order (id, tenant_id, omni_no, external_order_no, channel_id, channel_code,
    channel_type, store_id, status, member_id, member_name, receiver_name, receiver_phone,
    receiver_address, subtotal_amount, discount_amount, total_amount, currency, pickup_required,
    pickup_code, remark, created_by, created_at, updated_at) VALUES
 ('omni_demo_001', 'tnt_demo', 'OM-2026-0001', 'WX202612200001', 'ch_demo_wechat',
  'WECHAT_MALL', 'ONLINE', 'store_demo_001', 'ACCEPTED', 'member_demo_001', '林会员', '林先生',
  '13800002001', '上海市黄浦区南京东路 288 号自提点', 2598.00, 0.00, 2598.00, 'CNY', TRUE,
  'PK202612200001', '线上下单门店自提', 'u_demo_omni', TIMESTAMP '2026-12-20 10:00:00',
  TIMESTAMP '2026-12-20 10:00:00'),
 ('omni_second_001', 'tnt_second', 'OM-2026-0001', 'WX202612200002', 'ch_second_wechat',
  'WECHAT_MALL', 'ONLINE', NULL, 'ACCEPTED', NULL, NULL, '赵先生', '13900002002',
  '江苏省苏州市工业园区星湖街 66 号', 1299.00, 0.00, 1299.00, 'CNY', FALSE, NULL,
  '园区线上订单', 'u_second_omni', TIMESTAMP '2026-12-20 10:05:00',
  TIMESTAMP '2026-12-20 10:05:00');

INSERT INTO crm_omni_order_line (id, tenant_id, omni_order_id, line_no, sku_code, sku_name,
    quantity, unit_price, amount, fulfilled_quantity, remark, created_at) VALUES
 ('omni_line_demo_001', 'tnt_demo', 'omni_demo_001', 1, 'SKU-RETAIL-001',
  '丰麟智能咖啡机 Pro', 2.0000, 1299.0000, 2598.00, 0.0000, '自提 2 台',
  TIMESTAMP '2026-12-20 10:00:00'),
 ('omni_line_second_001', 'tnt_second', 'omni_second_001', 1, 'SKU-RETAIL-001',
  '丰麟智能咖啡机 Pro', 1.0000, 1299.0000, 1299.00, 0.0000, '园区订单',
  TIMESTAMP '2026-12-20 10:05:00');

INSERT INTO crm_omni_pickup (id, tenant_id, order_id, pickup_code, status, verified_at,
    verified_by, remark, created_at, updated_at) VALUES
 ('pickup_demo_001', 'tnt_demo', 'omni_demo_001', 'PK202612200001', 'PENDING', NULL, NULL,
  '待门店备货', TIMESTAMP '2026-12-20 10:00:00', TIMESTAMP '2026-12-20 10:00:00');

-- ---------------------------------------------------------------- 渠道库存对账

INSERT INTO crm_retail_inventory_recon (id, tenant_id, recon_no, store_id, store_name,
    business_date, status, line_count, system_quantity, channel_quantity, diff_quantity,
    diff_amount, remark, created_by, created_at, updated_at, confirmed_at, confirmed_by) VALUES
 ('recon_demo_001', 'tnt_demo', 'RC-2026-0001', 'store_demo_001', '上海南京东路旗舰店',
  DATE '2026-12-19', 'DRAFT', 2, 24.0000, 23.0000, -1.0000, -820.00,
  '渠道上报与门店台账差异待确认', 'u_demo_retail', TIMESTAMP '2026-12-20 08:00:00',
  TIMESTAMP '2026-12-20 08:00:00', NULL, NULL);

INSERT INTO crm_retail_inventory_recon_line (id, tenant_id, recon_id, sku_code, sku_name,
    system_quantity, channel_quantity, diff_quantity, unit_cost, diff_amount, reason, created_at)
VALUES
 ('recon_line_demo_001', 'tnt_demo', 'recon_demo_001', 'SKU-RETAIL-001',
  '丰麟智能咖啡机 Pro', 20.0000, 19.0000, -1.0000, 820.0000, -820.00, '样机未回库',
  TIMESTAMP '2026-12-20 08:00:00'),
 ('recon_line_demo_002', 'tnt_demo', 'recon_demo_001', 'SKU-RETAIL-002',
  '丰麟胶囊咖啡 60 粒装', 4.0000, 4.0000, 0.0000, 45.0000, 0.00, '无差异',
  TIMESTAMP '2026-12-20 08:00:00');
