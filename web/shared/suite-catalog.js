// 丰麟云枢 · 行业套件前端共享目录
//
// 数据基线：docs/design/01-行业套件设计.md
//   §3.1 业务单元目录（47 个）
//   §3.2 单元 × 套件矩阵（● 必选 / ○ 可选 / — 不包含）
//   §3.3 七套套件差异点（差异配置、角色模板、KPI、能力缺口）
//
// 接口字段（suiteCode / units[].unitCode / appIds / required / defaultEnabled /
// kpis[] / masterData[] / sampleDocuments[] / featureFlags[]）以
// docs/design/04-接口与错误码.md §2.1.2 为准。本文件只是前端渲染与本地 mock 使用的
// 目录快照，正式数据由 platform/tenant 的 suite_package / suite_unit / suite_kpi_template 提供，
// 前端按 GET /api/admin/suites 返回结果覆盖，不在页面里硬编码行业。

export const PLATFORM_UNIT_TOTAL = 47

// §3.1 单元目录。appIds 同时列出设计口径与工作台 wb_app 现有清单口径（后者用于入口裁剪，
// 如供应商管理在设计里是 fl-scm-supplier，工作台清单里是 fl-scm）。
export const UNITS = [
  { unitCode: 'P0-1', name: '费用报销', domain: 'EXP', appIds: ['fl-exp'], entryPath: '/apps/expense' },
  { unitCode: 'P0-2', name: '组织人事', domain: 'HCM', appIds: ['fl-hcm'], entryPath: '/apps/hcm' },
  { unitCode: 'P0-3', name: '考勤与排班', domain: 'HCM', appIds: ['fl-hcm-att'], entryPath: '/apps/hcm?tab=attendance' },
  { unitCode: 'P0-4', name: '财务会计（总账）', domain: 'FIN', appIds: ['fl-fin'], entryPath: '/apps/fin' },
  { unitCode: 'P0-5', name: '固定资产', domain: 'EAM', appIds: ['fl-asset'], entryPath: '/apps/eam' },
  { unitCode: 'P0-6', name: '合同全生命周期', domain: 'GRC', appIds: ['fl-ctr'], entryPath: '/apps/grc' },
  { unitCode: 'P0-7', name: '薪酬与个税', domain: 'PAY', appIds: ['fl-pay'], entryPath: '/apps/pay' },
  { unitCode: 'P0-8', name: '协同办公', domain: 'OAC', appIds: ['fl-oa'], entryPath: '/apps/oac' },
  { unitCode: 'P1-1', name: '招聘与人才', domain: 'HCM', appIds: ['fl-hcm-recruit'], entryPath: '/apps/hcm?tab=recruit' },
  { unitCode: 'P1-2', name: '绩效与目标', domain: 'HCM', appIds: ['fl-hcm-perf'], entryPath: '/apps/hcm?tab=performance' },
  { unitCode: 'P1-3', name: '应收与收入', domain: 'FIN', appIds: ['fl-fin-ar'], entryPath: '/apps/fin?tab=ar' },
  { unitCode: 'P1-4', name: '应付与结算', domain: 'FIN', appIds: ['fl-fin-ap'], entryPath: '/apps/fin?tab=ap' },
  { unitCode: 'P1-5', name: '全面预算', domain: 'FIN', appIds: ['fl-fin-budget'], entryPath: '/apps/fin?tab=budget' },
  { unitCode: 'P1-6', name: '税务与发票', domain: 'FIN', appIds: ['fl-fin-tax'], entryPath: '/apps/fin?tab=tax' },
  { unitCode: 'P1-7', name: '供应商管理', domain: 'SCM', appIds: ['fl-scm-supplier', 'fl-scm'], entryPath: '/apps/scm?tab=supplier' },
  { unitCode: 'P1-8', name: '采购管理', domain: 'SCM', appIds: ['fl-scm-purchase'], entryPath: '/apps/scm?tab=purchase' },
  { unitCode: 'P1-9', name: '库存与仓储', domain: 'SCM', appIds: ['fl-scm-inventory'], entryPath: '/apps/scm?tab=inventory' },
  { unitCode: 'P1-10', name: '客户 360', domain: 'CRM', appIds: ['fl-crm-account', 'fl-crm'], entryPath: '/apps/crm?tab=account' },
  { unitCode: 'P1-11', name: '线索与商机', domain: 'CRM', appIds: ['fl-crm-lead'], entryPath: '/apps/crm?tab=lead' },
  { unitCode: 'P1-12', name: '报价与销售合同', domain: 'CRM', appIds: ['fl-crm-quote'], entryPath: '/apps/crm?tab=quote' },
  { unitCode: 'P1-13', name: '订单与履约', domain: 'CRM', appIds: ['fl-crm-order'], entryPath: '/apps/crm?tab=order' },
  { unitCode: 'P1-14', name: '会员与营销', domain: 'CRM', appIds: ['fl-crm-member'], entryPath: '/apps/crm?tab=member' },
  { unitCode: 'P1-15', name: '立项与计划', domain: 'PM', appIds: ['fl-pm-project', 'fl-prj'], entryPath: '/apps/pm?tab=project' },
  { unitCode: 'P1-16', name: '执行与工时', domain: 'PM', appIds: ['fl-pm-execution'], entryPath: '/apps/pm?tab=execution' },
  { unitCode: 'P1-17', name: '成本与收入', domain: 'PM', appIds: ['fl-pm-finance'], entryPath: '/apps/pm?tab=finance' },
  { unitCode: 'P1-18', name: '经营分析驾驶舱', domain: 'BI', appIds: ['fl-bi', 'fl-bi-dashboard'], entryPath: '/apps/bi?tab=dashboard' },
  { unitCode: 'P1-19', name: '自助分析与报表', domain: 'BI', appIds: ['fl-bi-analysis'], entryPath: '/apps/bi?tab=analysis' },
  { unitCode: 'P1-20', name: '指标与数据资产', domain: 'BI', appIds: ['fl-bi-metric'], entryPath: '/apps/bi?tab=metric' },
  { unitCode: 'P1-21', name: '档案与知识', domain: 'OAC', appIds: ['fl-oac-archive', 'fl-oac-knowledge'], entryPath: '/apps/oac?tab=archive' },
  { unitCode: 'P2-01', name: '工艺与 BOM', domain: 'MOM', appIds: ['fl-mom-bom', 'fl-mom'], entryPath: '/apps/mom?tab=bom' },
  { unitCode: 'P2-02', name: '生产计划与排程', domain: 'MOM', appIds: ['fl-mom-planning'], entryPath: '/apps/mom?tab=planning' },
  { unitCode: 'P2-03', name: '生产执行', domain: 'MOM', appIds: ['fl-mom-execution'], entryPath: '/apps/mom?tab=execution' },
  { unitCode: 'P2-04', name: '质量管理', domain: 'MOM', appIds: ['fl-mom-quality'], entryPath: '/apps/mom?tab=quality' },
  { unitCode: 'P2-05', name: '设备与 TPM', domain: 'MOM', appIds: ['fl-mom-equipment'], entryPath: '/apps/mom?tab=equipment' },
  { unitCode: 'P2-06', name: '商旅与差旅', domain: 'FIN', appIds: ['fl-fin-travel'], entryPath: '/apps/fin?tab=travel' },
  { unitCode: 'P2-07', name: '资金与银企', domain: 'FIN', appIds: ['fl-fin-treasury'], entryPath: '/apps/fin?tab=treasury' },
  { unitCode: 'P2-08', name: '集团合并', domain: 'FIN', appIds: ['fl-fin-consolidation'], entryPath: '/apps/fin?tab=consolidation' },
  { unitCode: 'P2-09', name: '法务与诉讼', domain: 'GRC', appIds: ['fl-grc-legal'], entryPath: '/apps/grc?tab=legal' },
  { unitCode: 'P2-10', name: '内控与审计', domain: 'GRC', appIds: ['fl-grc-audit'], entryPath: '/apps/grc?tab=audit' },
  { unitCode: 'P2-11', name: '物流与运输', domain: 'SCM', appIds: ['fl-scm-logistics'], entryPath: '/apps/scm?tab=logistics' },
  { unitCode: 'P2-12', name: '需求计划与补货', domain: 'SCM', appIds: ['fl-scm-replenishment'], entryPath: '/apps/scm?tab=replenishment' },
  { unitCode: 'P2-13', name: '售后服务与工单', domain: 'CRM', appIds: ['fl-crm-service'], entryPath: '/apps/crm?tab=service' },
  { unitCode: 'P2-14', name: '渠道与经销', domain: 'CRM', appIds: ['fl-crm-channel'], entryPath: '/apps/crm?tab=channel' },
  { unitCode: 'P2-15', name: '培训与学习', domain: 'HCM', appIds: ['fl-hcm-training'], entryPath: '/apps/hcm?tab=training' },
  { unitCode: 'P2-16', name: '设施与空间', domain: 'EAM', appIds: ['fl-eam-facility', 'fl-asset-facility'], entryPath: '/apps/eam?tab=facility' },
  { unitCode: 'P2-17', name: '行政服务', domain: 'OAC', appIds: ['fl-oac-admin'], entryPath: '/apps/oac?tab=admin' },
  { unitCode: 'P2-18', name: '智能预测与 AI', domain: 'AI', appIds: ['fl-ai', 'fl-ai-risk', 'fl-ai-audit', 'fl-ai-assistant'], entryPath: '/apps/ai?tab=forecast' }
]

export const UNIT_BY_CODE = UNITS.reduce((map, unit) => {
  map[unit.unitCode] = unit
  return map
}, {})

export const UNIT_BY_APP_ID = UNITS.reduce((map, unit) => {
  unit.appIds.forEach(appId => {
    if (!map[appId]) {
      map[appId] = unit.unitCode
    }
  })
  return map
}, {})

export const DOMAIN_LABELS = {
  EXP: '费用',
  HCM: '人力',
  FIN: '财务',
  EAM: '资产',
  GRC: '合同与法务',
  PAY: '薪酬',
  OAC: '协同',
  SCM: '供应链',
  CRM: '客户',
  PM: '项目',
  BI: '数据',
  AI: '智能',
  MOM: '制造'
}

// §3.2 矩阵。required = ●，optional = ○，未列出 = —（不包含）。
const P0_BASE = ['P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8']

// §3.3 七套套件。kpis 对应 suite_kpi_template 字段（kpiCode/name/formula/datasetCode/dimensions/target），
// 目标值与口径为 v1.0.0 展示口径，正式数值由 BI 按套件模板物化。
export const SUITES = [
  {
    suiteCode: 'MFG_DISCRETE',
    suiteName: '离散制造行业套件',
    industryCode: 'MANUFACTURING_DISCRETE',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    minPlatformVersion: '5.0.0',
    description: '装备、零部件、电子组装等按 BOM/工艺路线生产的离散制造企业组合包',
    requiredUnits: [...P0_BASE, 'P1-1', 'P1-2', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P1-7', 'P1-8', 'P1-9',
      'P1-18', 'P1-19', 'P1-20', 'P2-01', 'P2-02', 'P2-03', 'P2-04', 'P2-05'],
    optionalUnits: ['P1-10', 'P1-11', 'P1-12', 'P1-13', 'P1-15', 'P1-16', 'P1-17', 'P1-21',
      'P2-06', 'P2-07', 'P2-09', 'P2-10', 'P2-11', 'P2-12', 'P2-13', 'P2-15', 'P2-16', 'P2-17', 'P2-18'],
    config: {
      'bom.maxLevel': 12,
      'routing.mode': 'STANDARD',
      'mrp.netting': 'WAREHOUSE',
      'scm.reservation.enabled': true,
      'fin.costMethod': 'STANDARD',
      'fin.wip.enabled': true,
      'quality.mode': 'INSPECTION',
      'eam.tpm.enabled': true
    },
    roles: [
      { roleCode: 'PRODUCTION_PLANNER', roleType: 'GLOBAL' },
      { roleCode: 'WORKSHOP_SUPERVISOR', roleType: 'GLOBAL' },
      { roleCode: 'QUALITY_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'QUALITY_INSPECTOR', roleType: 'GLOBAL' },
      { roleCode: 'EQUIPMENT_ENGINEER', roleType: 'GLOBAL' },
      { roleCode: 'PROCUREMENT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'MFG_SHOP_MANAGER', roleName: '车间主任', roleType: 'TENANT', permissions: ['mom:plan:read', 'mom:plan:run', 'mom:quality:read'] }
    ],
    kpis: [
      { kpiCode: 'OEE', name: '设备综合效率', formula: 'availability * performance * quality', datasetCode: 'ds_mom_oee', dimensions: ['plant', 'workshop', 'period'], target: '≥ 85%' },
      { kpiCode: 'ORDER_ONTIME_RATE', name: '订单交付及时率', formula: '按期交付订单数 / 应交付订单数', datasetCode: 'ds_order_revenue', dimensions: ['plant', 'customer', 'period'], target: '≥ 95%' },
      { kpiCode: 'INVENTORY_TURNOVER_DAYS', name: '库存周转天数', formula: '平均库存金额 / 日均出库成本', datasetCode: 'ds_inventory_cost', dimensions: ['warehouse', 'material_category', 'period'], target: '≤ 45 天' },
      { kpiCode: 'FPY_RATE', name: '一次交检合格率', formula: '一次检验合格数 / 送检数', datasetCode: 'ds_mom_quality', dimensions: ['plant', 'workshop', 'period'], target: '≥ 98%' },
      { kpiCode: 'UNIT_MFG_COST', name: '单位制造成本', formula: '制造成本合计 / 完工数量', datasetCode: 'ds_mom_cost', dimensions: ['plant', 'product', 'period'], target: '同比下降 5%' }
    ],
    gaps: ['无「委外加工」单元；委外可用采购订单 + 工序备注变通，P6 评估 MOM-06 委外。'],
    capabilityNote: ''
  },
  {
    suiteCode: 'MFG_PROCESS',
    suiteName: '流程制造行业套件',
    industryCode: 'MANUFACTURING_PROCESS',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    minPlatformVersion: '5.0.0',
    description: '食品饮料、化工、日化等按配方/批次生产、强调保质期与放行的企业组合包',
    requiredUnits: [...P0_BASE, 'P1-1', 'P1-2', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P1-7', 'P1-8', 'P1-9',
      'P1-18', 'P1-19', 'P2-01', 'P2-02', 'P2-03', 'P2-04', 'P2-05'],
    optionalUnits: ['P1-10', 'P1-11', 'P1-12', 'P1-13', 'P1-15', 'P1-16', 'P1-17', 'P1-20', 'P1-21',
      'P2-06', 'P2-07', 'P2-09', 'P2-10', 'P2-11', 'P2-12', 'P2-13', 'P2-15', 'P2-16', 'P2-17', 'P2-18'],
    config: {
      'quality.mode': 'LOT_RELEASE',
      'quality.retainSample': true,
      'scm.shelfLife.enabled': true,
      'eam.energy.enabled': true,
      'fin.costMethod': 'PROCESS',
      'mfg.batchTrace.enabled': true
    },
    roles: [
      { roleCode: 'PRODUCTION_PLANNER', roleType: 'GLOBAL' },
      { roleCode: 'WORKSHOP_SUPERVISOR', roleType: 'GLOBAL' },
      { roleCode: 'QUALITY_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'QUALITY_INSPECTOR', roleType: 'GLOBAL' },
      { roleCode: 'EQUIPMENT_ENGINEER', roleType: 'GLOBAL' },
      { roleCode: 'PROCUREMENT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'COMPLIANCE_OFFICER', roleType: 'GLOBAL' },
      { roleCode: 'QA_RELEASE_MANAGER', roleName: '放行经理', roleType: 'TENANT', permissions: ['mom:quality:read', 'mom:quality:release'] }
    ],
    kpis: [
      { kpiCode: 'LOT_PASS_RATE', name: '批次合格率', formula: '合格批次数 / 检验批次数', datasetCode: 'ds_mom_quality', dimensions: ['plant', 'product', 'period'], target: '≥ 99%' },
      { kpiCode: 'FIRST_RELEASE_RATE', name: '一次放行率', formula: '一次放行批次数 / 送检批次数', datasetCode: 'ds_mom_quality', dimensions: ['plant', 'workshop', 'period'], target: '≥ 96%' },
      { kpiCode: 'SHELF_LIFE_LOSS_RATE', name: '保质期损耗率', formula: '临期报废金额 / 入库金额', datasetCode: 'ds_inventory_cost', dimensions: ['warehouse', 'product', 'period'], target: '≤ 1.5%' },
      { kpiCode: 'UNIT_ENERGY', name: '单位能耗', formula: '综合能耗 / 产量', datasetCode: 'ds_mom_energy', dimensions: ['plant', 'workshop', 'period'], target: '同比下降 3%' },
      { kpiCode: 'COMPLAINT_RATE', name: '投诉率', formula: '客户投诉数 / 交付批次数', datasetCode: 'ds_crm_service', dimensions: ['customer', 'product', 'period'], target: '≤ 0.3%' }
    ],
    gaps: [
      '当前 MOM 无批次/配方实体，批次追溯、配方版本、保质期需新增单元（建议 MOM-06 批次与追溯、MOM-07 配方管理），P6 立项。',
      '套件 v1.0.0 对流程制造标注「能力受限」，销售不得承诺批次追溯。'
    ],
    capabilityNote: '能力受限'
  },
  {
    suiteCode: 'TRADE_DISTRIBUTION',
    suiteName: '商贸分销行业套件',
    industryCode: 'TRADE_DISTRIBUTION',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    minPlatformVersion: '5.0.0',
    description: '品牌商/总代/区域分销，多仓库、多价格政策、渠道返利的组合包',
    requiredUnits: ['P0-1', 'P0-2', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8',
      'P1-3', 'P1-4', 'P1-6', 'P1-7', 'P1-8', 'P1-9', 'P1-10', 'P1-11', 'P1-12', 'P1-13',
      'P1-18', 'P1-19', 'P1-20', 'P2-06', 'P2-11', 'P2-12', 'P2-14'],
    optionalUnits: ['P0-3', 'P1-1', 'P1-2', 'P1-5', 'P1-14', 'P1-15', 'P1-21',
      'P2-07', 'P2-09', 'P2-10', 'P2-13', 'P2-15', 'P2-16', 'P2-17', 'P2-18'],
    config: {
      'crm.credit.check': 'FIN_PARTNER',
      'crm.pricePolicy': 'CHANNEL',
      'crm.channel.enabled': true,
      'scm.logistics.enabled': true,
      'scm.replenishment.enabled': true,
      'scm.reservation.enabled': true,
      'fin.ar.autoInvoiceFromOrder': true,
      'crm.order.inventorySync': true
    },
    roles: [
      { roleCode: 'SALES_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'SALES_REP', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'CHANNEL_MANAGER', roleName: '渠道经理', roleType: 'TENANT', permissions: ['crm:channel:read', 'crm:channel:write'] },
      { roleCode: 'PRICING_MANAGER', roleName: '价格管理员', roleType: 'TENANT', permissions: ['crm:quote:read', 'crm:quote:write'] }
    ],
    kpis: [
      { kpiCode: 'ORDER_FULFILLMENT_RATE', name: '订单履约率', formula: '按期履约订单数 / 订单总数', datasetCode: 'ds_order_revenue', dimensions: ['channel', 'region', 'period'], target: '≥ 96%' },
      { kpiCode: 'INVENTORY_TURNOVER_DAYS', name: '库存周转天数', formula: '平均库存金额 / 日均出库成本', datasetCode: 'ds_inventory_cost', dimensions: ['warehouse', 'product_category', 'period'], target: '≤ 40 天' },
      { kpiCode: 'GROSS_MARGIN', name: '毛利率', formula: '(收入 - 成本) / 收入', datasetCode: 'ds_order_revenue', dimensions: ['channel', 'product_category', 'period'], target: '≥ 22%' },
      { kpiCode: 'COLLECTION_CYCLE', name: '回款周期', formula: '应收账款余额 / 日均销售额', datasetCode: 'ds_fin_ar', dimensions: ['customer', 'region', 'period'], target: '≤ 60 天' },
      { kpiCode: 'CHANNEL_REBATE_RATE', name: '渠道返利率', formula: '返利金额 / 渠道销售额', datasetCode: 'ds_crm_channel', dimensions: ['channel', 'dealer_level', 'period'], target: '≤ 5%' }
    ],
    gaps: ['无「价格表/促销引擎」实体；价格政策落在 CRM 报价与合同条款，P6 评估独立价格中心。'],
    capabilityNote: ''
  },
  {
    suiteCode: 'RETAIL_CHAIN',
    suiteName: '连锁零售行业套件',
    industryCode: 'RETAIL_CHAIN',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    minPlatformVersion: '5.0.0',
    description: '多门店/网点零售、会员运营、门店要货与盘点的组合包',
    requiredUnits: ['P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-7', 'P0-8',
      'P1-1', 'P1-2', 'P1-3', 'P1-4', 'P1-6', 'P1-7', 'P1-8', 'P1-9',
      'P1-10', 'P1-11', 'P1-12', 'P1-13', 'P1-14', 'P1-18', 'P1-19', 'P1-20',
      'P2-11', 'P2-12', 'P2-13', 'P2-15', 'P2-16', 'P2-17'],
    optionalUnits: ['P0-6', 'P1-5', 'P1-15', 'P1-21', 'P2-06', 'P2-07', 'P2-09', 'P2-10', 'P2-14', 'P2-18'],
    config: {
      'crm.member.enabled': true,
      'crm.campaign.enabled': true,
      'scm.storeReplenishment': true,
      'scm.warehouse.type': 'STORE',
      'eam.facility.enabled': true,
      'oac.admin.enabled': true,
      'fin.ar.receiptFromStore': true
    },
    roles: [
      { roleCode: 'SALES_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'STORE_MANAGER', roleName: '店长', roleType: 'TENANT', permissions: ['crm:member:read', 'scm:inventory:read', 'scm:replenish:read'] },
      { roleCode: 'MEMBER_OPERATOR', roleName: '会员运营', roleType: 'TENANT', permissions: ['crm:member:read', 'crm:member:write'] },
      { roleCode: 'PROMOTION_MANAGER', roleName: '促销管理员', roleType: 'TENANT', permissions: ['crm:campaign:read', 'crm:campaign:write'] }
    ],
    kpis: [
      { kpiCode: 'SALES_PER_SQM', name: '坪效', formula: '门店销售额 / 营业面积', datasetCode: 'ds_order_revenue', dimensions: ['store', 'period'], target: '同比提升 5%' },
      { kpiCode: 'AVG_TICKET', name: '客单价', formula: '销售额 / 交易笔数', datasetCode: 'ds_order_revenue', dimensions: ['store', 'period'], target: '同比提升 3%' },
      { kpiCode: 'MEMBER_REPURCHASE_RATE', name: '会员复购率', formula: '复购会员数 / 有效会员数', datasetCode: 'ds_crm_member', dimensions: ['store', 'member_level', 'period'], target: '≥ 35%' },
      { kpiCode: 'STOCKOUT_RATE', name: '缺货率', formula: '缺货 SKU 数 / 在售 SKU 数', datasetCode: 'ds_inventory_cost', dimensions: ['store', 'product_category', 'period'], target: '≤ 3%' },
      { kpiCode: 'INVENTORY_TURNOVER_DAYS', name: '库存周转天数', formula: '平均库存金额 / 日均出库成本', datasetCode: 'ds_inventory_cost', dimensions: ['store', 'product_category', 'period'], target: '≤ 35 天' }
    ],
    gaps: [
      '无 POS/零售单单元，当前订单与履约是 B2B 订单；门店零售、挂单、退货小票需新增 RETAIL-01 门店零售，P6 立项。',
      'v1.0.0 只覆盖「总部—门店要货—会员运营」，不承诺 POS。'
    ],
    capabilityNote: '能力受限'
  },
  {
    suiteCode: 'CONSTRUCTION',
    suiteName: '建筑工程行业套件',
    industryCode: 'CONSTRUCTION',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    minPlatformVersion: '5.0.0',
    description: '房建/市政/安装工程，项目制、分包、进度款、保证金的组合包',
    requiredUnits: [...P0_BASE,
      'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P1-7', 'P1-8', 'P1-9', 'P1-15', 'P1-16', 'P1-17',
      'P1-18', 'P1-19', 'P1-20', 'P2-06', 'P2-07', 'P2-09'],
    optionalUnits: ['P1-1', 'P1-2', 'P1-10', 'P1-11', 'P1-12', 'P1-13', 'P1-21', 'P2-01', 'P2-04', 'P2-05',
      'P2-10', 'P2-11', 'P2-13', 'P2-15', 'P2-16', 'P2-17', 'P2-18'],
    config: {
      'pm.revenueMethod': 'PERCENT_COMPLETE',
      'pm.wbs.level': 6,
      'pm.changeRequest.enabled': true,
      'grc.contract.type': 'CONSTRUCTION',
      'fin.treasury.enabled': true,
      'scm.projectPurchase': true,
      'eam.asset.rental': true
    },
    roles: [
      { roleCode: 'PROJECT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'PROJECT_MEMBER', roleType: 'GLOBAL' },
      { roleCode: 'SITE_MANAGER', roleName: '现场经理', roleType: 'TENANT', permissions: ['pm:project:read', 'pm:task:read', 'pm:timesheet:read'] },
      { roleCode: 'COST_ENGINEER', roleName: '造价工程师', roleType: 'TENANT', permissions: ['pm:cost:read', 'pm:cost:write'] },
      { roleCode: 'CONTRACT_ADMIN', roleName: '合同管理员', roleType: 'TENANT', permissions: ['grc:contract:read', 'grc:contract:write'] }
    ],
    kpis: [
      { kpiCode: 'PROJECT_GROSS_MARGIN', name: '项目毛利率', formula: '(项目收入 - 项目成本) / 项目收入', datasetCode: 'ds_project_cost', dimensions: ['project', 'customer', 'period'], target: '≥ 18%' },
      { kpiCode: 'SCHEDULE_VARIANCE', name: '完工进度偏差', formula: '实际进度 - 计划进度', datasetCode: 'ds_project_progress', dimensions: ['project', 'milestone', 'period'], target: '≥ -3%' },
      { kpiCode: 'COST_VARIANCE', name: '成本偏差', formula: '实际成本 - 预算成本', datasetCode: 'ds_project_cost', dimensions: ['project', 'cost_category', 'period'], target: '≤ 0' },
      { kpiCode: 'PROGRESS_PAYMENT_COLLECTION', name: '进度款回款率', formula: '已收进度款 / 已申报进度款', datasetCode: 'ds_fin_ar', dimensions: ['project', 'customer', 'period'], target: '≥ 90%' },
      { kpiCode: 'CHANGE_ORDER_RATE', name: '变更签证率', formula: '变更签证金额 / 合同金额', datasetCode: 'ds_project_change', dimensions: ['project', 'period'], target: '≤ 8%' }
    ],
    gaps: ['无「分包/劳务/签证/结算」实体；当前用 GRC 合同 + PM 变更请求 + 成本归集变通，P6 评估 PM-04 分包与结算。'],
    capabilityNote: ''
  },
  {
    suiteCode: 'PROFESSIONAL_SERVICE',
    suiteName: '专业服务行业套件',
    industryCode: 'PROFESSIONAL_SERVICE',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    minPlatformVersion: '5.0.0',
    description: '咨询、设计、IT 服务、审计等按人天/固定价交付的知识型服务组合包',
    requiredUnits: ['P0-1', 'P0-2', 'P0-4', 'P0-6', 'P0-7', 'P0-8',
      'P1-1', 'P1-2', 'P1-3', 'P1-4', 'P1-6', 'P1-10', 'P1-11', 'P1-12',
      'P1-15', 'P1-16', 'P1-17', 'P1-18', 'P1-19', 'P1-21', 'P2-06', 'P2-15', 'P2-18'],
    optionalUnits: ['P0-3', 'P0-5', 'P1-5', 'P1-7', 'P1-8', 'P1-13', 'P1-14', 'P1-20',
      'P2-07', 'P2-09', 'P2-10', 'P2-13', 'P2-16', 'P2-17'],
    config: {
      'pm.revenueMethod': 'T_AND_M',
      'pm.timesheet.enabled': true,
      'pm.utilization.enabled': true,
      'hcm.recruit.enabled': true,
      'hcm.perf.enabled': true,
      'oac.knowledge.enabled': true,
      'ai.forecast.enabled': true,
      'fin.ar.invoiceFromTimesheet': true
    },
    roles: [
      { roleCode: 'PROJECT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'PROJECT_MEMBER', roleType: 'GLOBAL' },
      { roleCode: 'DELIVERY_DIRECTOR', roleName: '交付总监', roleType: 'TENANT', permissions: ['pm:project:read', 'pm:timesheet:approve'] },
      { roleCode: 'KNOWLEDGE_MANAGER', roleName: '知识管理员', roleType: 'TENANT', permissions: ['oac:knowledge:read', 'oac:knowledge:write'] },
      { roleCode: 'RESOURCE_MANAGER', roleName: '资源经理', roleType: 'TENANT', permissions: ['pm:task:read', 'hcm:employee:read'] }
    ],
    kpis: [
      { kpiCode: 'UTILIZATION_RATE', name: '人员利用率', formula: '可计费工时 / 可用工时', datasetCode: 'ds_project_timesheet', dimensions: ['department', 'grade', 'period'], target: '≥ 75%' },
      { kpiCode: 'REVENUE_PER_HEAD', name: '人均产值', formula: '营业收入 / 期末人数', datasetCode: 'ds_headcount_cost', dimensions: ['department', 'period'], target: '同比提升 6%' },
      { kpiCode: 'PROJECT_GROSS_MARGIN', name: '项目毛利率', formula: '(项目收入 - 项目成本) / 项目收入', datasetCode: 'ds_project_cost', dimensions: ['project', 'customer', 'period'], target: '≥ 30%' },
      { kpiCode: 'CLIENT_RENEWAL_RATE', name: '客户续约率', formula: '续约客户数 / 到期客户数', datasetCode: 'ds_crm_renewal', dimensions: ['customer', 'service_line', 'period'], target: '≥ 85%' },
      { kpiCode: 'KNOWLEDGE_REUSE_RATE', name: '知识复用率', formula: '被引用的知识条目数 / 新增知识条目数', datasetCode: 'ds_oac_knowledge', dimensions: ['knowledge_space', 'period'], target: '≥ 40%' }
    ],
    gaps: ['无「资源排班/技能矩阵」单元；当前用 HCM 岗位 + PM 资源计划变通，P6 评估。'],
    capabilityNote: ''
  },
  {
    suiteCode: 'GROUP_HOLDING',
    suiteName: '集团控股行业套件',
    industryCode: 'GROUP_HOLDING',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    minPlatformVersion: '5.0.0',
    description: '多法人集团总部，管财务、资金、合并、内控、集采与人力的组合包',
    requiredUnits: [...P0_BASE,
      'P1-2', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P1-7', 'P1-8',
      'P1-18', 'P1-20', 'P1-21', 'P2-06', 'P2-07', 'P2-08', 'P2-09', 'P2-10',
      'P2-15', 'P2-16', 'P2-17', 'P2-18'],
    optionalUnits: ['P1-1', 'P1-10', 'P1-15', 'P1-16', 'P1-17', 'P1-19'],
    config: {
      'fin.consolidation.enabled': true,
      'fin.treasury.enabled': true,
      'fin.budget.group': true,
      'grc.audit.enabled': true,
      'org.multiLegalEntity': true,
      'scm.groupProcurement': true,
      'hcm.perf.enabled': true
    },
    roles: [
      { roleCode: 'FINANCE_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_ACCOUNTANT', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_VIEWER', roleType: 'GLOBAL' },
      { roleCode: 'AUDITOR', roleType: 'GLOBAL' },
      { roleCode: 'COMPLIANCE_OFFICER', roleType: 'GLOBAL' },
      { roleCode: 'LEGAL_COUNSEL', roleType: 'GLOBAL' },
      { roleCode: 'HR_ADMIN', roleType: 'GLOBAL' },
      { roleCode: 'HR_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'TENANT_ADMIN', roleType: 'GLOBAL' },
      { roleCode: 'GROUP_CONTROLLER', roleName: '集团财务控制', roleType: 'TENANT', permissions: ['fin:read', 'fin:report:read', 'fin:consolidation:read'] }
    ],
    kpis: [
      { kpiCode: 'GROUP_REVENUE_PROFIT', name: '集团收入/利润', formula: '合并营业收入 / 合并净利润', datasetCode: 'ds_group_finance', dimensions: ['legal_entity', 'period'], target: '达成年度预算' },
      { kpiCode: 'CONSOLIDATION_ELIMINATION_RATE', name: '合并抵消完成率', formula: '已抵消内部交易笔数 / 应抵消笔数', datasetCode: 'ds_group_consolidation', dimensions: ['legal_entity', 'period'], target: '100%' },
      { kpiCode: 'CASH_CENTRALIZATION', name: '资金集中度', formula: '归集资金 / 集团资金总额', datasetCode: 'ds_fin_treasury', dimensions: ['legal_entity', 'bank_account', 'period'], target: '≥ 80%' },
      { kpiCode: 'BUDGET_ACHIEVEMENT_RATE', name: '预算达成率', formula: '实际执行数 / 预算数', datasetCode: 'ds_fin_budget', dimensions: ['legal_entity', 'budget_item', 'period'], target: '95% ~ 105%' },
      { kpiCode: 'AUDIT_FINDING_CLOSURE_RATE', name: '审计问题整改率', formula: '已整改问题数 / 审计发现问题数', datasetCode: 'ds_grc_audit', dimensions: ['legal_entity', 'audit_project', 'period'], target: '≥ 95%' }
    ],
    gaps: ['多法人组织已由 HCM 组织树 + FIN 合并支持；内部交易自动抵消仅部分覆盖，需在 P5 跨链路补合同签署 → FIN 内部交易标识。'],
    capabilityNote: ''
  }
]

export const SUITE_BY_CODE = SUITES.reduce((map, suite) => {
  map[suite.suiteCode] = suite
  return map
}, {})

export function unitCodesOfSuite(suite) {
  if (!suite) {
    return []
  }
  return [...(suite.requiredUnits || []), ...(suite.optionalUnits || [])]
}

// 展开为 04 §2.1.2 的 units[] 形状：unitCode/appIds/required/defaultEnabled/config
export function unitEntriesOfSuite(suite) {
  if (!suite) {
    return []
  }
  const required = new Set(suite.requiredUnits || [])
  return unitCodesOfSuite(suite)
    .map(unitCode => {
      const unit = UNIT_BY_CODE[unitCode]
      if (!unit) {
        return null
      }
      return {
        unitCode,
        name: unit.name,
        domain: unit.domain,
        appIds: unit.appIds,
        entryPath: unit.entryPath,
        required: required.has(unitCode),
        defaultEnabled: required.has(unitCode),
        config: {}
      }
    })
    .filter(Boolean)
}
