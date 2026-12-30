// 丰麟云枢 · 行业套件前端共享目录
//
// 数据基线：行业内容包 v2（industry-suites-20261220-v2）
//   suite.yaml 的 suite.code / suite.name / suite.version / units[] 为唯一事实来源；
//   首发 10 套：manufacturing、process-manufacturing、distribution、retail-chain、
//   construction、professional-services、holding-group，以及 MVP 已交付的
//   healthcare、education、logistics（含垂直单元 CLN/FIN/EDU/SCM-TMS）。
//   单元目录（66 个业务单元 = 47 个通用 + 19 个行业垂直）沿用设计文档 01 §3.1 与
//   docs/vertical-prd；零售 POS/全渠道/促销（CRM-V01/V02/V03）、制造成本（MOM-V01）、
//   工程计量（PM-V01）随 P12 交付并入目录。套件的最低开通组合、加购建议、依赖与能力缺口取自内容包
//   suite.yaml / gaps.md。
//
// 接口字段（suiteCode / units[].unitCode / appIds / required / defaultEnabled /
// kpis[] / masterData[] / sampleDocuments[] / featureFlags[]）以
// docs/design/04-接口与错误码.md §2.1.2 为准。KPI 与角色模板沿用设计文档 01 §3.3 口径
// （内容包 kpis.yaml / roles.yaml 未并入本次改造）。
// 本文件只是前端渲染与本地 mock 使用的目录快照，正式数据由 backend/platform/tenant 的
// suite_package / suite_unit / suite_kpi_template 提供，前端按 GET /api/admin/suites 结果覆盖。

export const PLATFORM_UNIT_TOTAL = 66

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
  { unitCode: 'P2-18', name: '智能预测与 AI', domain: 'AI', appIds: ['fl-ai', 'fl-ai-risk', 'fl-ai-audit', 'fl-ai-assistant'], entryPath: '/apps/ai?tab=forecast' },

  // ---------------------------------------------------------------- 行业垂直单元（MVP 已交付）
  { unitCode: 'CLN-V01', name: '患者主索引（EMPI）', domain: 'CLN', appIds: ['fl-cln-patient', 'fl-cln-web'], entryPath: '/apps/cln?tab=patient' },
  { unitCode: 'CLN-V02a', name: '号源与挂号', domain: 'CLN', appIds: ['fl-cln-registration', 'fl-cln-web'], entryPath: '/apps/cln?tab=registration' },
  { unitCode: 'CLN-V02b', name: '签到分诊与接诊', domain: 'CLN', appIds: ['fl-cln-visit', 'fl-cln-web'], entryPath: '/apps/cln?tab=visit' },
  { unitCode: 'CLN-V03', name: '医嘱与门诊病历', domain: 'CLN', appIds: ['fl-cln-emr', 'fl-cln-web'], entryPath: '/apps/cln?tab=emr' },
  { unitCode: 'FIN-V01a', name: '医疗收费', domain: 'FIN', appIds: ['fl-fin-medical', 'fl-cln-web'], entryPath: '/apps/cln?tab=charge' },
  { unitCode: 'FIN-V01b', name: '医保结算', domain: 'FIN', appIds: ['fl-fin-insurance', 'fl-cln-web'], entryPath: '/apps/cln?tab=insurance' },
  { unitCode: 'EDU-ADM', name: '招生与录取', domain: 'EDU', appIds: ['fl-edu-admission'], entryPath: '/apps/edu?tab=admission' },
  { unitCode: 'EDU-STU', name: '学籍与异动', domain: 'EDU', appIds: ['fl-edu-student'], entryPath: '/apps/edu?tab=student' },
  { unitCode: 'EDU-ACA', name: '教务排课与考务', domain: 'EDU', appIds: ['fl-edu-academic'], entryPath: '/apps/edu?tab=academic' },
  { unitCode: 'EDU-FEE', name: '教育收费与退费', domain: 'EDU', appIds: ['fl-fin-education'], entryPath: '/apps/fin?tab=education' },
  { unitCode: 'SCM-TMS-01', name: 'TMS 运输订单', domain: 'TMS', appIds: ['fl-scm-tms-order'], entryPath: '/apps/scm?tab=tms&tv=order' },
  { unitCode: 'SCM-TMS-02', name: '调度与派车', domain: 'TMS', appIds: ['fl-scm-tms-dispatch'], entryPath: '/apps/scm?tab=tms&tv=dispatch' },
  { unitCode: 'SCM-TMS-03', name: 'GPS 轨迹与温控', domain: 'TMS', appIds: ['fl-scm-tms-tracking'], entryPath: '/apps/scm?tab=tms&tv=tracking' },
  { unitCode: 'SCM-TMS-04', name: '运费计费与对账', domain: 'TMS', appIds: ['fl-scm-freight'], entryPath: '/apps/scm?tab=freight' },

  // ---------------------------------------------------------------- 行业 P0 垂直扩展单元（MVP 已交付）
  { unitCode: 'CRM-V01', name: 'POS 收银与门店日结', domain: 'CRM', appIds: ['fl-crm-pos'], entryPath: '/apps/pos?tab=pos' },
  { unitCode: 'CRM-V02', name: '全渠道订单中心', domain: 'CRM', appIds: ['fl-crm-omni'], entryPath: '/apps/pos?tab=omni' },
  { unitCode: 'CRM-V03', name: '促销与价格引擎', domain: 'CRM', appIds: ['fl-crm-promo'], entryPath: '/apps/pos?tab=promo' },
  { unitCode: 'MOM-V01', name: '制造成本核算', domain: 'MOM', appIds: ['fl-mom-cost'], entryPath: '/apps/mom?tab=cost' },
  { unitCode: 'PM-V01', name: '工程进度计量与产值结算', domain: 'PM', appIds: ['fl-pm-measurement'], entryPath: '/apps/pm?tab=measurement' }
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
  MOM: '制造',
  CLN: '临床',
  EDU: '教育',
  TMS: '运输'
}

// §3.2 矩阵。required = ●，optional = ○，未列出 = —（不包含）。
const P0_BASE = ['P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8']

// §3.3 七套套件。kpis 对应 suite_kpi_template 字段（kpiCode/name/formula/datasetCode/dimensions/target），
// 目标值与口径为 v1.0.0 展示口径，正式数值由 BI 按套件模板物化。

export const SUITES = [
  {
    suiteCode: 'manufacturing',
    suiteName: '离散制造行业套件',
    industryCode: 'MANUFACTURING_DISCRETE',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: '待评审',  // 内容包 release_status，评审口径与平台发布状态分开
    minPlatformVersion: '5.0.0',
    description: '以「订单到交付 + 采购到付款 + 设备到质量」三条闭环为主轴的离散制造业开通包。',
    requiredUnits: [
      'MOM-V01', 'P2-01', 'P2-02', 'P2-03', 'P2-04', 'P2-05', 'P1-7', 'P1-8', 'P1-9', 'P2-12', 'P0-4', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P0-5', 'P0-2', 'P0-3', 'P0-7', 'P0-1', 'P0-6', 'P0-8', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P2-11', 'P2-16', 'P2-15', 'P2-10', 'P1-21', 'P2-18'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（13 单元）', unitCount: 13, scenario: '演示「MPS→MRP→工单→派工→报工→成本归集→结算→成本差异→应付」主链', note: '不含设备与 TPM、薪酬、预算、税务，适合首轮售前演示' },
      { code: 'standard', name: '标准开通组合（19 单元）', unitCount: 19, scenario: '覆盖生产、成本核算、采购、库存、财务、资产、人事薪酬的完整日常运营', note: '建议作为离散制造业标准报价组合' },
      { code: 'full', name: '全量组合（25 单元）', unitCount: 25, scenario: '多工厂 + 成本核算 + 设备管理 + 质量体系 + 内控审计 + 培训', note: '可按工厂数量分批开通，MOM 六单元必须同批' },
    ],
    addOns: [
      { appId: 'fl-crm-account', reason: '有经销商/大客户直销时启用，用于客户 360 与商机管理' },
      { appId: 'fl-crm-order', reason: '需要销售订单驱动生产（MTO）时启用，订单可回写工单来源' },
      { appId: 'fl-pm-project', reason: '非标设备/工程项目型制造启用，按项目归集工时与成本' },
      { appId: 'fl-fin-treasury', reason: '多工厂资金集中管理时启用，做资金计划与银企支付' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 9 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '制造成本核算（实际成本、标准成本差异、工序成本）', status: 'MVP 已交付：MOM-V01' },
      { id: 'G-02', priority: 'P1', title: 'PLM 图文档、CAD 集成、模具与工装寿命' },
      { id: 'G-03', priority: 'P1', title: '设备数据采集驱动（PLC / OPC-UA / SCADA / 边缘网关）' },
      { id: 'G-04', priority: 'P1', title: '有限产能排程与插单模拟' },
      { id: 'G-05', priority: 'P1', title: '供应商准时交付率与质量绩效联动' },
      { id: 'G-06', priority: 'P1', title: '质量与设备数据集入 BI' },
      { id: 'G-07', priority: 'P2', title: '条码打印模板与 PDA/扫码枪作业' },
      { id: 'G-08', priority: 'P2', title: '租户级字段/流程开关与行业菜单下发' },
      { id: 'G-09', priority: 'P2', title: '备件安全库存与补货策略联动' },
      { id: 'G-10', priority: 'P2', title: '工艺文件与作业指导书工位发放/签收' },
    ],
    kpis: [
      { kpiCode: 'OEE', name: '设备综合效率', formula: 'availability * performance * quality', datasetCode: 'ds_mom_oee', dimensions: ['plant', 'workshop', 'period'], target: '≥ 85%' },
      { kpiCode: 'ORDER_ONTIME_RATE', name: '订单交付及时率', formula: '按期交付订单数 / 应交付订单数', datasetCode: 'ds_order_revenue', dimensions: ['plant', 'customer', 'period'], target: '≥ 95%' },
      { kpiCode: 'INVENTORY_TURNOVER_DAYS', name: '库存周转天数', formula: '平均库存金额 / 日均出库成本', datasetCode: 'ds_inventory_cost', dimensions: ['warehouse', 'material_category', 'period'], target: '≤ 45 天' },
      { kpiCode: 'FPY_RATE', name: '一次交检合格率', formula: '一次检验合格数 / 送检数', datasetCode: 'ds_mom_quality', dimensions: ['plant', 'workshop', 'period'], target: '≥ 98%' },
      { kpiCode: 'UNIT_MFG_COST', name: '单位制造成本', formula: '制造成本合计 / 完工数量', datasetCode: 'ds_mom_cost', dimensions: ['plant', 'product', 'period'], target: '同比下降 5%' }
    ],
    roles: [
      { roleCode: 'PRODUCTION_PLANNER', roleType: 'GLOBAL' },
      { roleCode: 'WORKSHOP_SUPERVISOR', roleType: 'GLOBAL' },
      { roleCode: 'QUALITY_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'QUALITY_INSPECTOR', roleType: 'GLOBAL' },
      { roleCode: 'EQUIPMENT_ENGINEER', roleType: 'GLOBAL' },
      { roleCode: 'PROCUREMENT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'MFG_SHOP_MANAGER', roleName: '车间主任', roleType: 'TENANT', permissions: ['mom:plan:read', 'mom:plan:run', 'mom:quality:read'] }
    ]
  },
  {
    suiteCode: 'process-manufacturing',
    suiteName: '流程制造行业套件',
    industryCode: 'MANUFACTURING_PROCESS',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: '待评审',  // 内容包 release_status，评审口径与平台发布状态分开
    minPlatformVersion: '5.0.0',
    description: '以「配方到批次放行 + 计划到投料 + 采购到结算」为主轴的流程制造开通包，覆盖化工、食品饮料、医药中间体与新材料等连续性生产场景。',
    requiredUnits: [
      'MOM-V01', 'P2-01', 'P2-02', 'P2-03', 'P2-04', 'P2-05', 'P1-7', 'P1-8', 'P1-9', 'P2-12', 'P0-4', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P0-5', 'P0-2', 'P0-3', 'P0-7', 'P0-1', 'P0-6', 'P0-8', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: [],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（13 单元）', unitCount: 13, scenario: '配方 BOM→MPS→MRP→工单→投料报工→成品检验→成本归集与结算→采购补料→应付', note: '适合流程制造首轮售前演示，不含设备、预算、税务与合同' },
      { code: 'standard', name: '标准开通组合（19 单元）', unitCount: 19, scenario: '覆盖配方、计划、批次生产、质量、成本核算、采购补货、财务与人事薪酬的日常运营', note: '建议作为流程制造业标准报价组合' },
      { code: 'full', name: '全量组合（25 单元）', unitCount: 25, scenario: '多基地 + 成本核算 + 合同 + 费用 + 指标分析；MOM 六单元必须同批开通', note: 'None' },
    ],
    addOns: [
      { appId: 'fl-scm-logistics', reason: '危化品与冷链运输需要承运商、线路与运费结算时开通' },
      { appId: 'fl-eam-facility', reason: '厂区罐区门禁、访客与能耗分摊需要时开通' },
      { appId: 'fl-grc-legal', reason: '危化品经营许可、环保处罚与诉讼案件需要单独管理时开通' },
      { appId: 'fl-grc-audit', reason: 'GMP/安全环保内审与整改跟踪需要时开通' },
      { appId: 'fl-crm-order', reason: '按订单配方（MTO）直销客户需要销售订单驱动生产时开通' },
      { appId: 'fl-ai', reason: '需求预测与批次质量风险预警试点时开通' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 9 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '流程制造成本核算（步骤成本、联产品与副产品分摊、标准成本差异）', status: '部分交付：MOM-V01（联副产品与步骤成本未交付）' },
      { id: 'G-02', priority: 'P0', title: '配方主数据与版本比对' },
      { id: 'G-03', priority: 'P1', title: '设备与产线数据采集驱动（DCS / PLC / OPC-UA）' },
      { id: 'G-04', priority: 'P1', title: '连续生产排程与切换清洗（CIP）计划' },
      { id: 'G-05', priority: 'P1', title: '供应商准时交付率与来料质量联动' },
      { id: 'G-06', priority: 'P1', title: '批次质量与设备数据集入 BI' },
      { id: 'G-07', priority: 'P2', title: '条码/标签打印与移动扫码作业' },
      { id: 'G-08', priority: 'P2', title: '租户级字段/流程开关与行业菜单下发' },
      { id: 'G-09', priority: 'P2', title: '备件与包材补货策略联动' },
      { id: 'G-10', priority: 'P2', title: '作业指导书与批记录工位签收' },
      { id: 'G-11', priority: 'P0', title: '电子批记录（EBR）与 GMP 签核' },
      { id: 'G-12', priority: 'P0', title: '批次效期、复验期与放行状态' },
      { id: 'G-13', priority: 'P1', title: '罐区液位计量与地磅过磅' },
    ],
    kpis: [
      { kpiCode: 'LOT_PASS_RATE', name: '批次合格率', formula: '合格批次数 / 检验批次数', datasetCode: 'ds_mom_quality', dimensions: ['plant', 'product', 'period'], target: '≥ 99%' },
      { kpiCode: 'FIRST_RELEASE_RATE', name: '一次放行率', formula: '一次放行批次数 / 送检批次数', datasetCode: 'ds_mom_quality', dimensions: ['plant', 'workshop', 'period'], target: '≥ 96%' },
      { kpiCode: 'SHELF_LIFE_LOSS_RATE', name: '保质期损耗率', formula: '临期报废金额 / 入库金额', datasetCode: 'ds_inventory_cost', dimensions: ['warehouse', 'product', 'period'], target: '≤ 1.5%' },
      { kpiCode: 'UNIT_ENERGY', name: '单位能耗', formula: '综合能耗 / 产量', datasetCode: 'ds_mom_energy', dimensions: ['plant', 'workshop', 'period'], target: '同比下降 3%' },
      { kpiCode: 'COMPLAINT_RATE', name: '投诉率', formula: '客户投诉数 / 交付批次数', datasetCode: 'ds_crm_service', dimensions: ['customer', 'product', 'period'], target: '≤ 0.3%' }
    ],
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
    ]
  },
  {
    suiteCode: 'distribution',
    suiteName: '商贸分销行业套件',
    industryCode: 'TRADE_DISTRIBUTION',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: '待评审',  // 内容包 release_status，评审口径与平台发布状态分开
    minPlatformVersion: '5.0.0',
    description: '以「渠道招募到返利结算 + 订单到回款 + 采购到付款」为主轴的商贸分销开通包，面向品牌商、总代理与区域分销企业。',
    requiredUnits: [
      'P1-10', 'P1-11', 'P1-12', 'P1-13', 'P1-14', 'P2-14', 'P1-7', 'P1-8', 'P1-9', 'P2-12', 'P2-11', 'P0-4', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P0-6', 'P0-2', 'P0-3', 'P0-7', 'P0-1', 'P0-8', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P2-13'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（13 单元）', unitCount: 13, scenario: '经销商准入→渠道政策→渠道订单→发货签收→开票回款→合同到期提醒', note: '适合分销首轮售前演示，不含会员、售后与预算税票' },
      { code: 'standard', name: '标准开通组合（22 单元）', unitCount: 22, scenario: '渠道、订单、采购、库存、财务、人事的完整分销运营', note: '建议作为商贸分销标准报价组合' },
      { code: 'full', name: '全量组合（26 单元）', unitCount: 26, scenario: '渠道 + 会员 + 售后 + 合同 + 分析；可按大区分批开通', note: 'None' },
    ],
    addOns: [
      { appId: 'fl-fin-treasury', reason: '多法人贸易主体与集中收付时需要资金计划与银企直联' },
      { appId: 'fl-asset', reason: '仓储设备、车辆与陈列资产需要台账与折旧时开通' },
      { appId: 'fl-grc-legal', reason: '经销合同纠纷、应收诉讼与知识产权需要单独管理时开通' },
      { appId: 'fl-grc-audit', reason: '渠道费用与返利的内控审计需要时开通' },
      { appId: 'fl-oac-archive', reason: '经销合同与资质档案需按保管期限管理时开通' },
      { appId: 'fl-ai', reason: '需求预测与渠道流失预警试点时开通' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 9 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '价格与返利规则引擎（阶梯价、组合价、返利表达式）' },
      { id: 'G-02', priority: 'P0', title: '全渠道订单中心与电商平台对接' },
      { id: 'G-03', priority: 'P1', title: '渠道库存上报对账与真实性校验' },
      { id: 'G-04', priority: 'P1', title: '商品与品类主数据（在售 SKU、渠道价目表）' },
      { id: 'G-05', priority: 'P1', title: '终端消费明细与订单会员关联' },
      { id: 'G-06', priority: 'P1', title: '分销数据集入 BI（补货执行、周转、渠道）' },
      { id: 'G-07', priority: 'P1', title: '渠道与经销商维度数据范围' },
      { id: 'G-08', priority: 'P2', title: '租户级字段/流程开关与行业菜单下发' },
      { id: 'G-09', priority: 'P1', title: '经销商门户与自助下单' },
      { id: 'G-10', priority: 'P0', title: '订单拆分、多仓履约与代发直运' },
      { id: 'G-11', priority: 'P2', title: '渠道返利开票与个税处理' },
    ],
    kpis: [
      { kpiCode: 'ORDER_FULFILLMENT_RATE', name: '订单履约率', formula: '按期履约订单数 / 订单总数', datasetCode: 'ds_order_revenue', dimensions: ['channel', 'region', 'period'], target: '≥ 96%' },
      { kpiCode: 'INVENTORY_TURNOVER_DAYS', name: '库存周转天数', formula: '平均库存金额 / 日均出库成本', datasetCode: 'ds_inventory_cost', dimensions: ['warehouse', 'product_category', 'period'], target: '≤ 40 天' },
      { kpiCode: 'GROSS_MARGIN', name: '毛利率', formula: '(收入 - 成本) / 收入', datasetCode: 'ds_order_revenue', dimensions: ['channel', 'product_category', 'period'], target: '≥ 22%' },
      { kpiCode: 'COLLECTION_CYCLE', name: '回款周期', formula: '应收账款余额 / 日均销售额', datasetCode: 'ds_fin_ar', dimensions: ['customer', 'region', 'period'], target: '≤ 60 天' },
      { kpiCode: 'CHANNEL_REBATE_RATE', name: '渠道返利率', formula: '返利金额 / 渠道销售额', datasetCode: 'ds_crm_channel', dimensions: ['channel', 'dealer_level', 'period'], target: '≤ 5%' }
    ],
    roles: [
      { roleCode: 'SALES_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'SALES_REP', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'CHANNEL_MANAGER', roleName: '渠道经理', roleType: 'TENANT', permissions: ['crm:channel:read', 'crm:channel:write'] },
      { roleCode: 'PRICING_MANAGER', roleName: '价格管理员', roleType: 'TENANT', permissions: ['crm:quote:read', 'crm:quote:write'] }
    ]
  },
  {
    suiteCode: 'retail-chain',
    suiteName: '连锁零售行业套件',
    industryCode: 'RETAIL_CHAIN',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: '待评审',  // 内容包 release_status，评审口径与平台发布状态分开
    minPlatformVersion: '5.0.0',
    description: '以「会员增长 + 门店补货 + 渠道经销」为主轴，叠加总部财务与人事管控的连锁零售开通包。',
    requiredUnits: [
      'CRM-V01', 'CRM-V02', 'CRM-V03', 'P1-10', 'P1-14', 'P2-13', 'P2-14', 'P1-11', 'P1-12', 'P1-13', 'P1-9', 'P2-12', 'P1-8', 'P1-7', 'P0-4', 'P1-3', 'P1-4', 'P1-6', 'P1-5', 'P0-2', 'P0-3', 'P0-7', 'P0-1', 'P0-8', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P2-11'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（13 单元）', unitCount: 13, scenario: '门店收银→日结→积分/优惠券→促销试算→全渠道接单→自提核销→库存分配→开票', note: '不含采购、应付、税务、薪酬，适合零售前台 + 会员运营演示' },
      { code: 'standard', name: '标准开通组合（25 单元）', unitCount: 25, scenario: '零售前台 + 会员 + 门店补货 + 渠道 + 财务 + 人事的完整连锁运营', note: '建议作为标准报价组合' },
      { code: 'full', name: '全量组合（30 单元）', unitCount: 30, scenario: '直营+加盟、门店资产、租赁合同与稽核全覆盖', note: 'None' },
    ],
    addOns: [
      { appId: 'fl-asset', reason: '门店设备与陈列资产需要台账与折旧时开通' },
      { appId: 'fl-eam-facility', reason: '总部/门店空间、会议室与访客管理' },
      { appId: 'fl-ctr', reason: '加盟合同、联营合同与门店租赁合同量较大时开通' },
      { appId: 'fl-grc-audit', reason: '加盟商合规与门店稽核需要审计计划与整改跟踪' },
      { appId: 'fl-ai', reason: '会员流失预警与销售预测' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 6 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: 'POS 收银与门店零售开单', status: 'MVP 已交付：CRM-V01' },
      { id: 'G-02', priority: 'P0', title: '全渠道订单中心（线上单、门店发货、自提）', status: 'MVP 已交付：CRM-V02' },
      { id: 'G-03', priority: 'P1', title: '促销与价格引擎', status: 'MVP 已交付：CRM-V03' },
      { id: 'G-04', priority: 'P1', title: '商品企划与生命周期（品类、选品、上新、汰换）' },
      { id: 'G-05', priority: 'P1', title: '会员消费明细与 RFM/复购分析' },
      { id: 'G-06', priority: 'P1', title: '零售数据集入 BI（补货执行率、周转、缺货率）' },
      { id: 'G-07', priority: 'P1', title: '门店主数据与坪效（面积、租金、商圈）' },
      { id: 'G-08', priority: 'P2', title: '租户级字段/流程开关与行业菜单下发' },
      { id: 'G-09', priority: 'P2', title: '门店巡检与陈列检查' },
      { id: 'G-10', priority: 'P2', title: '电子价签、称重、自助收银等门店设备集成' },
      { id: 'G-11', priority: 'P2', title: '门店排班优化（客流预测驱动）' },
    ],
    kpis: [
      { kpiCode: 'SALES_PER_SQM', name: '坪效', formula: '门店销售额 / 营业面积', datasetCode: 'ds_order_revenue', dimensions: ['store', 'period'], target: '同比提升 5%' },
      { kpiCode: 'AVG_TICKET', name: '客单价', formula: '销售额 / 交易笔数', datasetCode: 'ds_order_revenue', dimensions: ['store', 'period'], target: '同比提升 3%' },
      { kpiCode: 'MEMBER_REPURCHASE_RATE', name: '会员复购率', formula: '复购会员数 / 有效会员数', datasetCode: 'ds_crm_member', dimensions: ['store', 'member_level', 'period'], target: '≥ 35%' },
      { kpiCode: 'STOCKOUT_RATE', name: '缺货率', formula: '缺货 SKU 数 / 在售 SKU 数', datasetCode: 'ds_inventory_cost', dimensions: ['store', 'product_category', 'period'], target: '≤ 3%' },
      { kpiCode: 'INVENTORY_TURNOVER_DAYS', name: '库存周转天数', formula: '平均库存金额 / 日均出库成本', datasetCode: 'ds_inventory_cost', dimensions: ['store', 'product_category', 'period'], target: '≤ 35 天' }
    ],
    roles: [
      { roleCode: 'SALES_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'STORE_MANAGER', roleName: '店长', roleType: 'TENANT', permissions: ['crm:member:read', 'scm:inventory:read', 'scm:replenish:read'] },
      { roleCode: 'MEMBER_OPERATOR', roleName: '会员运营', roleType: 'TENANT', permissions: ['crm:member:read', 'crm:member:write'] },
      { roleCode: 'PROMOTION_MANAGER', roleName: '促销管理员', roleType: 'TENANT', permissions: ['crm:campaign:read', 'crm:campaign:write'] }
    ]
  },
  {
    suiteCode: 'construction',
    suiteName: '建筑工程行业套件',
    industryCode: 'CONSTRUCTION',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: '待评审',  // 内容包 release_status，评审口径与平台发布状态分开
    minPlatformVersion: '5.0.0',
    description: '以「项目立项到结项 + 进度计量到产值结算 + 合同到收款 + 采购到付款」为主轴，覆盖施工企业总部与项目部的开通包。',
    requiredUnits: [
      'PM-V01', 'P1-15', 'P1-16', 'P1-17', 'P1-7', 'P1-8', 'P1-9', 'P0-6', 'P2-09', 'P2-10', 'P0-4', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P2-07', 'P0-5', 'P0-2', 'P0-3', 'P0-7', 'P0-1', 'P0-8', 'P1-21', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P2-11', 'P2-08', 'P2-16'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（10 单元）', unitCount: 10, scenario: '立项→WBS→计量→产值确认→成本→合同→采购→收入确认→项目损益', note: '适合项目型售前演示' },
      { code: 'standard', name: '标准开通组合（23 单元）', unitCount: 23, scenario: '施工企业总部+项目部的完整业务与风控，含进度计量与产值结算', note: '建议作为标准报价组合' },
      { code: 'full', name: '全量组合（27 单元）', unitCount: 27, scenario: '集团多法人、项目现场、资产设施与合并报表', note: 'None' },
    ],
    addOns: [
      { appId: 'fl-crm-account', reason: '业主与分包单位关系维护、业主 360' },
      { appId: 'fl-hcm-recruit', reason: '项目部人员批量招聘' },
      { appId: 'fl-ai', reason: '项目成本预测与回款风险预警' },
      { appId: 'fl-scm-replenishment', reason: '周转材料与大宗材料按安全库存补货' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 6 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '进度计量、产值确认与业主结算', status: 'MVP 已交付：PM-V01' },
      { id: 'G-02', priority: 'P0', title: '工地管理（劳务实名制、闸机考勤、安全教育、隐患整改）' },
      { id: 'G-03', priority: 'P1', title: 'BIM 模型、图纸会审与竣工资料' },
      { id: 'G-04', priority: 'P1', title: '现场材料验收与限额领料' },
      { id: 'G-05', priority: 'P1', title: '分包合同与分包结算' },
      { id: 'G-06', priority: 'P1', title: '项目数据集入 BI（工时、里程碑、审计整改、资金执行）' },
      { id: 'G-07', priority: 'P2', title: '质量安全巡检移动端' },
      { id: 'G-08', priority: 'P2', title: '设备租赁、塔吊与大型机械监测' },
      { id: 'G-09', priority: 'P2', title: '跨区域涉税与项目预缴' },
      { id: 'G-10', priority: 'P2', title: '进度计划与关键路径计算' },
      { id: 'G-11', priority: 'P2', title: '租户级字段/流程开关与行业菜单下发' },
      { id: 'G-12', priority: 'P1', title: '项目维度数据范围（按项目部隔离）' },
    ],
    kpis: [
      { kpiCode: 'PROJECT_GROSS_MARGIN', name: '项目毛利率', formula: '(项目收入 - 项目成本) / 项目收入', datasetCode: 'ds_project_cost', dimensions: ['project', 'customer', 'period'], target: '≥ 18%' },
      { kpiCode: 'SCHEDULE_VARIANCE', name: '完工进度偏差', formula: '实际进度 - 计划进度', datasetCode: 'ds_project_progress', dimensions: ['project', 'milestone', 'period'], target: '≥ -3%' },
      { kpiCode: 'COST_VARIANCE', name: '成本偏差', formula: '实际成本 - 预算成本', datasetCode: 'ds_project_cost', dimensions: ['project', 'cost_category', 'period'], target: '≤ 0' },
      { kpiCode: 'PROGRESS_PAYMENT_COLLECTION', name: '进度款回款率', formula: '已收进度款 / 已申报进度款', datasetCode: 'ds_fin_ar', dimensions: ['project', 'customer', 'period'], target: '≥ 90%' },
      { kpiCode: 'CHANGE_ORDER_RATE', name: '变更签证率', formula: '变更签证金额 / 合同金额', datasetCode: 'ds_project_change', dimensions: ['project', 'period'], target: '≤ 8%' }
    ],
    roles: [
      { roleCode: 'PROJECT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'PROJECT_MEMBER', roleType: 'GLOBAL' },
      { roleCode: 'SITE_MANAGER', roleName: '现场经理', roleType: 'TENANT', permissions: ['pm:project:read', 'pm:task:read', 'pm:timesheet:read'] },
      { roleCode: 'COST_ENGINEER', roleName: '造价工程师', roleType: 'TENANT', permissions: ['pm:cost:read', 'pm:cost:write'] },
      { roleCode: 'CONTRACT_ADMIN', roleName: '合同管理员', roleType: 'TENANT', permissions: ['grc:contract:read', 'grc:contract:write'] }
    ]
  },
  {
    suiteCode: 'professional-services',
    suiteName: '专业服务行业套件',
    industryCode: 'PROFESSIONAL_SERVICE',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: '待评审',  // 内容包 release_status，评审口径与平台发布状态分开
    minPlatformVersion: '5.0.0',
    description: '以「商机到合同 + 项目到损益 + 人才到工时」为主轴，面向咨询、审计、税务、法务与设计等知识密集型服务企业。',
    requiredUnits: [
      'P1-15', 'P1-16', 'P1-17', 'P1-10', 'P1-11', 'P1-12', 'P0-6', 'P0-4', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P0-1', 'P0-2', 'P0-3', 'P1-1', 'P1-2', 'P2-15', 'P0-7', 'P0-8', 'P1-21', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P2-09'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（8 单元）', unitCount: 8, scenario: '商机→报价→合同→立项→工时→收入确认→开票', note: 'None' },
      { code: 'standard', name: '标准开通组合（21 单元）', unitCount: 21, scenario: '项目交付+人才+财务的完整专业服务运营', note: 'None' },
      { code: 'full', name: '全量组合（24 单元）', unitCount: 24, scenario: '含法务、培训、知识与档案的完整版本', note: 'None' },
    ],
    addOns: [
      { appId: 'fl-grc-audit', reason: '事务所内部质控与合规审计' },
      { appId: 'fl-asset', reason: '办公设备与测试设备资产管理' },
      { appId: 'fl-eam-facility', reason: '办公场地、会议室与访客管理' },
      { appId: 'fl-ai', reason: '项目交付风险与客户流失预警' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 6 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '项目计费引擎（T&M、固定价、封顶价、里程碑）' },
      { id: 'G-02', priority: 'P0', title: '资源排班与利用率管理' },
      { id: 'G-03', priority: 'P1', title: '客户交付门户与交付物签收' },
      { id: 'G-04', priority: 'P1', title: '审计底稿与质控复核' },
      { id: 'G-05', priority: 'P1', title: 'WIP 未开票收入与收入成本配比' },
      { id: 'G-06', priority: 'P1', title: '服务数据集入 BI（利用率、招聘周期、人工成本占比）' },
      { id: 'G-07', priority: 'P2', title: '知识文档浏览/引用统计' },
      { id: 'G-08', priority: 'P2', title: '项目模板与快速复制' },
      { id: 'G-09', priority: 'P2', title: '合伙人/业务线数据范围与菜单下发' },
      { id: 'G-10', priority: 'P2', title: '项目利润分成与合伙人分配' },
    ],
    kpis: [
      { kpiCode: 'UTILIZATION_RATE', name: '人员利用率', formula: '可计费工时 / 可用工时', datasetCode: 'ds_project_timesheet', dimensions: ['department', 'grade', 'period'], target: '≥ 75%' },
      { kpiCode: 'REVENUE_PER_HEAD', name: '人均产值', formula: '营业收入 / 期末人数', datasetCode: 'ds_headcount_cost', dimensions: ['department', 'period'], target: '同比提升 6%' },
      { kpiCode: 'PROJECT_GROSS_MARGIN', name: '项目毛利率', formula: '(项目收入 - 项目成本) / 项目收入', datasetCode: 'ds_project_cost', dimensions: ['project', 'customer', 'period'], target: '≥ 30%' },
      { kpiCode: 'CLIENT_RENEWAL_RATE', name: '客户续约率', formula: '续约客户数 / 到期客户数', datasetCode: 'ds_crm_renewal', dimensions: ['customer', 'service_line', 'period'], target: '≥ 85%' },
      { kpiCode: 'KNOWLEDGE_REUSE_RATE', name: '知识复用率', formula: '被引用的知识条目数 / 新增知识条目数', datasetCode: 'ds_oac_knowledge', dimensions: ['knowledge_space', 'period'], target: '≥ 40%' }
    ],
    roles: [
      { roleCode: 'PROJECT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'PROJECT_MEMBER', roleType: 'GLOBAL' },
      { roleCode: 'DELIVERY_DIRECTOR', roleName: '交付总监', roleType: 'TENANT', permissions: ['pm:project:read', 'pm:timesheet:approve'] },
      { roleCode: 'KNOWLEDGE_MANAGER', roleName: '知识管理员', roleType: 'TENANT', permissions: ['oac:knowledge:read', 'oac:knowledge:write'] },
      { roleCode: 'RESOURCE_MANAGER', roleName: '资源经理', roleType: 'TENANT', permissions: ['pm:task:read', 'hcm:employee:read'] }
    ]
  },
  {
    suiteCode: 'holding-group',
    suiteName: '集团控股行业套件',
    industryCode: 'GROUP_HOLDING',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: '待评审',  // 内容包 release_status，评审口径与平台发布状态分开
    minPlatformVersion: '5.0.0',
    description: '以「多法人账务合并 + 资金集中 + 集团管控」为主轴的控股集团开通包，面向多业态、多法人的集团总部。',
    requiredUnits: [
      'P0-4', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P2-07', 'P2-08', 'P0-6', 'P2-09', 'P2-10', 'P0-2', 'P0-3', 'P0-7', 'P0-1', 'P0-8', 'P1-21', 'P0-5', 'P1-15', 'P1-16', 'P1-17', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: [],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（9 单元）', unitCount: 9, scenario: '多法人关账→内部交易对账→抵消→合并三表→资金头寸→合同与审计', note: '适合集团管控售前演示' },
      { code: 'standard', name: '标准开通组合（18 单元）', unitCount: 18, scenario: '覆盖集团总部财务、资金、合并、合同、审计、人事与资产的完整管控', note: '建议作为集团控股标准报价组合' },
      { code: 'full', name: '全量组合（23 单元）', unitCount: 23, scenario: '集团管控 + 投资项目管理 + 多维分析；下属公司业务侧叠加对应行业套件', note: 'None' },
    ],
    addOns: [
      { appId: 'fl-scm-purchase', reason: '集团总部统采与集中采购需要请购、比价与采购订单时开通' },
      { appId: 'fl-scm-inventory', reason: '集团统采物资需要中心仓与共享仓管理时开通' },
      { appId: 'fl-scm-logistics', reason: '集团物流集中调度与运费结算需要时开通' },
      { appId: 'fl-eam-facility', reason: '集团总部办公楼、会议室、门禁与能耗分摊需要时开通' },
      { appId: 'fl-crm-account', reason: '集团级客户与投资伙伴关系维护需要客户 360 时开通' },
      { appId: 'fl-ai', reason: '集团经营异常预警与现金流预测试点时开通' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 9 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '长期股权投资与投资收益核算（成本法/权益法/投资处置）' },
      { id: 'G-02', priority: 'P0', title: '多维合并（板块/区域/币种）、内部交易自动配对与抵消模板' },
      { id: 'G-03', priority: 'P0', title: '集团委派治理与法人级数据范围' },
      { id: 'G-04', priority: 'P1', title: '内部结算与资金池计息' },
      { id: 'G-05', priority: 'P1', title: '集团预算的多版本与滚动预测' },
      { id: 'G-06', priority: 'P1', title: '集团数据集入 BI（合并、资金、审计、投资）' },
      { id: 'G-07', priority: 'P1', title: '共享服务中心（工单、SLA、坐席绩效）' },
      { id: 'G-08', priority: 'P2', title: '租户级字段/流程开关与行业菜单下发' },
      { id: 'G-09', priority: 'P1', title: '多法人租户与法人切换（单租户多法人 vs 多租户）' },
    ],
    kpis: [
      { kpiCode: 'GROUP_REVENUE_PROFIT', name: '集团收入/利润', formula: '合并营业收入 / 合并净利润', datasetCode: 'ds_group_finance', dimensions: ['legal_entity', 'period'], target: '达成年度预算' },
      { kpiCode: 'CONSOLIDATION_ELIMINATION_RATE', name: '合并抵消完成率', formula: '已抵消内部交易笔数 / 应抵消笔数', datasetCode: 'ds_group_consolidation', dimensions: ['legal_entity', 'period'], target: '100%' },
      { kpiCode: 'CASH_CENTRALIZATION', name: '资金集中度', formula: '归集资金 / 集团资金总额', datasetCode: 'ds_fin_treasury', dimensions: ['legal_entity', 'bank_account', 'period'], target: '≥ 80%' },
      { kpiCode: 'BUDGET_ACHIEVEMENT_RATE', name: '预算达成率', formula: '实际执行数 / 预算数', datasetCode: 'ds_fin_budget', dimensions: ['legal_entity', 'budget_item', 'period'], target: '95% ~ 105%' },
      { kpiCode: 'AUDIT_FINDING_CLOSURE_RATE', name: '审计问题整改率', formula: '已整改问题数 / 审计发现问题数', datasetCode: 'ds_grc_audit', dimensions: ['legal_entity', 'audit_project', 'period'], target: '≥ 95%' }
    ],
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
    ]
  },
  {
    suiteCode: 'healthcare',
    suiteName: '医疗健康行业套件',
    industryCode: 'HEALTHCARE',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: 'MVP 已交付',
    minPlatformVersion: '5.0.0',
    description: '面向医院、连锁门诊与医疗集团的门诊闭环 + 运营后台一体化套件：建档挂号、就诊病历、收费医保，叠加人事、财务、药耗、资产与合规。',
    requiredUnits: [
      'CLN-V01', 'CLN-V02a', 'CLN-V02b', 'CLN-V03', 'FIN-V01a', 'FIN-V01b',
      'P0-2', 'P0-3', 'P1-1', 'P1-2', 'P2-15', 'P0-7', 'P0-1', 'P0-4', 'P1-3', 'P1-4',
      'P1-5', 'P1-6', 'P2-07', 'P0-5', 'P2-16', 'P1-7', 'P1-8', 'P1-9', 'P2-12',
      'P0-6', 'P2-09', 'P2-10', 'P0-8', 'P1-21', 'P2-17', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P1-10', 'P2-13'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（12 单元）', unitCount: 12, scenario: '建档→挂号→签到叫号→接诊→医嘱病历签名→收费→医保结算；药房库存扣减', note: '门诊闭环售前演示，含最小财务与人事' },
      { code: 'standard', name: '标准开通组合（31 单元）', unitCount: 31, scenario: '门诊闭环 + 运营后台完整覆盖', note: '建议作为医院标准报价组合' },
      { code: 'full', name: '全量组合（35 单元）', unitCount: 35, scenario: '集团多院区 + 门诊闭环 + 团体客户 + 行政服务', note: '含知识库、行政服务与团体客户工单' },
    ],
    addOns: [
      { appId: 'fl-crm-account', reason: '企业体检与保险机构客户需要客户 360 时开通' },
      { appId: 'fl-crm-service', reason: '团体体检服务工单、派单与 SLA 回访需要时开通' },
      { appId: 'fl-crm-member', reason: '会员制健康管理与企业员工福利需要时开通' },
      { appId: 'fl-ai', reason: '药品耗材用量预测与供应商风险预警试点' },
      { appId: 'fl-scm-logistics', reason: '药品冷链配送与院外物流需要时开通' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 12 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '住院、手术麻醉与护理记录' },
      { id: 'G-02', priority: 'P0', title: '全量 LIS 检验与 PACS 影像（仅申请与结果索引）' },
      { id: 'G-03', priority: 'P0', title: '医保政策全覆盖与 DRG/DIP 结算' },
      { id: 'G-04', priority: 'P1', title: '药事管理（审方、合理用药、近效期）' },
      { id: 'G-05', priority: 'P1', title: '病案首页与 ICD 编码质控' },
      { id: 'G-08', priority: 'P1', title: '医疗设备 IoT、计量与质控' },
      { id: 'G-09', priority: 'P1', title: '耗材 SPD 与高值耗材 UDI 追溯' },
      { id: 'G-12', priority: 'P1', title: '院区/科室行级数据范围' },
    ],
    kpis: [
      { kpiCode: 'HC-KPI-16', name: '门诊人次', formula: "COUNT(DISTINCT visit_id) WHERE visit_status = 'FINISHED'", datasetCode: 'ds_cln_visit', dimensions: ['campus', 'department', 'doctor', 'period'], target: '按年度门诊预算' },
      { kpiCode: 'HC-KPI-17', name: '挂号量', formula: "COUNT(registration_id) WHERE status IN ('PAID','CHECKED_IN','FINISHED')", datasetCode: 'ds_cln_registration', dimensions: ['campus', 'department', 'reg_type', 'channel', 'period'], target: '按号源开放量' },
      { kpiCode: 'HC-KPI-18', name: '门诊收费金额', formula: 'SUM(charge_amount) - SUM(refund_amount)', datasetCode: 'ds_fin_medical_charge', dimensions: ['campus', 'department', 'cashier', 'pay_method', 'period'], target: '按年度收入预算' },
      { kpiCode: 'HC-KPI-19', name: '医保结算率', formula: '已结算金额 / 应结算金额', datasetCode: 'ds_fin_medical_settlement', dimensions: ['campus', 'insurance_type', 'period'], target: '≥ 98%' },
      { kpiCode: 'HC-KPI-21', name: '门诊病历签名率', formula: '已签名病历数 / 已结束就诊数', datasetCode: 'ds_cln_emr', dimensions: ['campus', 'department', 'doctor', 'period'], target: '100%' },
    ],
    roles: [
      { roleCode: 'TENANT_ADMIN', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_ACCOUNTANT', roleType: 'GLOBAL' },
      { roleCode: 'HR_ADMIN', roleType: 'GLOBAL' },
      { roleCode: 'PROCUREMENT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'EQUIPMENT_ENGINEER', roleType: 'GLOBAL' },
      { roleCode: 'CLN_REGISTRATION_CLERK', roleName: '挂号员', roleType: 'TENANT', permissions: ['cln:patient:read', 'cln:patient:write', 'cln:queue:read', 'cln:registration:cancel', 'cln:registration:read', 'cln:registration:write', 'cln:schedule:read'] },
      { roleCode: 'CLN_DOCTOR', roleName: '门诊医生', roleType: 'TENANT', permissions: ['cln:patient:read', 'cln:visit:read', 'cln:visit:start', 'cln:visit:finish', 'cln:order:read', 'cln:order:write', 'cln:order:cancel', 'cln:order:execute', 'cln:prescription:issue', 'cln:emr:read', 'cln:emr:write', 'cln:emr:sign', 'cln:lis:read', 'cln:pacs:read'] },
      { roleCode: 'CLN_NURSE', roleName: '分诊护士', roleType: 'TENANT', permissions: ['cln:visit:read', 'cln:visit:triage', 'cln:queue:read', 'cln:queue:call', 'cln:order:read', 'cln:order:execute', 'cln:emr:read'] },
      { roleCode: 'CLN_CASHIER', roleName: '收费员', roleType: 'TENANT', permissions: ['fin:medical:read', 'fin:medical:write', 'fin:medical:charge', 'cln:patient:read'] },
      { roleCode: 'CLN_CASHIER_SUPERVISOR', roleName: '收费主管', roleType: 'TENANT', permissions: ['fin:medical:read', 'fin:medical:refund:approve', 'fin:medical:audit'] },
      { roleCode: 'CLN_INSURANCE_OFFICER', roleName: '医保专员', roleType: 'TENANT', permissions: ['fin:medical:read', 'fin:medical:settle', 'fin:medical:claim', 'fin:medical:reconcile'] },
      { roleCode: 'CLN_PHARMACIST', roleName: '药师', roleType: 'TENANT', permissions: ['cln:order:read', 'cln:prescription:dispense', 'scm:inventory:read'] },
      { roleCode: 'CLN_DATA_STEWARD', roleName: '病案数据管理员', roleType: 'TENANT', permissions: ['cln:patient:read', 'cln:patient:merge', 'cln:patient:split', 'cln:patient:export'] },
    ]
  },
  {
    suiteCode: 'education',
    suiteName: '教育行业套件',
    industryCode: 'EDUCATION',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: 'MVP 已交付',
    minPlatformVersion: '5.0.0',
    description: '面向职业院校、民办高校、教育集团与大型培训机构的招生—学籍—教务—收费闭环 + 运营管理套件。',
    requiredUnits: [
      'EDU-ADM', 'EDU-STU', 'EDU-ACA', 'EDU-FEE',
      'P0-2', 'P0-3', 'P1-1', 'P1-2', 'P2-15', 'P0-7', 'P0-1', 'P1-11', 'P1-10',
      'P0-6', 'P1-7', 'P1-8', 'P1-9', 'P0-5', 'P2-16', 'P0-4', 'P1-3', 'P1-4',
      'P1-5', 'P1-6', 'P0-8', 'P1-21', 'P2-17', 'P1-15', 'P1-16', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P1-14'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（13 单元）', unitCount: 13, scenario: '招生报名→录取→缴费→报到注册→排课→学期账单→开票；教师考勤与教材采购', note: '招生—收费闭环售前演示' },
      { code: 'standard', name: '标准开通组合（26 单元）', unitCount: 26, scenario: '招生—学籍—教务—收费闭环 + 师资、财务、采购、资产', note: '建议作为院校标准报价组合' },
      { code: 'full', name: '全量组合（31 单元）', unitCount: 31, scenario: '含教研项目、行政服务、校友会员的完整版本', note: '按校区数量分批开通' },
    ],
    addOns: [
      { appId: 'fl-crm-member', reason: '校友与学员会员运营需要时开通' },
      { appId: 'fl-crm-quote', reason: '企业培训报价与合同需要时开通' },
      { appId: 'fl-ai', reason: '招生线索评分与流失预警试点' },
      { appId: 'fl-scm-replenishment', reason: '教材与实训耗材按安全库存补货' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 11 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '成绩、学分制选课与绩点（教务深度）' },
      { id: 'G-04', priority: 'P1', title: '家校沟通与班主任工作台' },
      { id: 'G-05', priority: 'P1', title: '在线教学与课程资源' },
      { id: 'G-06', priority: 'P1', title: '教育数据集入 BI（学费、招生、教务）' },
      { id: 'G-07', priority: 'P1', title: '实训室与设备预约管理' },
      { id: 'G-10', priority: 'P2', title: '校园一卡通、门禁消费与图书馆' },
      { id: 'G-11', priority: 'P1', title: '校区/院系行级数据范围' },
      { id: 'G-12', priority: 'P2', title: '教育主管部门数据上报' },
    ],
    kpis: [
      { kpiCode: 'EDU-KPI-16', name: '招生转化率', formula: '缴费确认人数 / 报名人数', datasetCode: 'ds_edu_admission', dimensions: ['school_year', 'batch', 'campus', 'major', 'channel'], target: '按招生计划' },
      { kpiCode: 'EDU-KPI-17', name: '报到率', formula: '已报到人数 / 已录取人数', datasetCode: 'ds_edu_student', dimensions: ['school_year', 'campus', 'major'], target: '≥ 95%' },
      { kpiCode: 'EDU-KPI-18', name: '学费收缴率', formula: '已收金额 / 应收金额', datasetCode: 'ds_fin_education_bill', dimensions: ['school_year', 'term', 'campus', 'fee_item'], target: '≥ 98%' },
      { kpiCode: 'EDU-KPI-19', name: '退费率', formula: '退费金额 / 已收金额', datasetCode: 'ds_fin_education_refund', dimensions: ['school_year', 'term', 'campus', 'reason'], target: '≤ 3%' },
      { kpiCode: 'EDU-KPI-20', name: '排课冲突数', formula: '教师/班级/教室同一时段冲突记录数', datasetCode: 'ds_edu_schedule', dimensions: ['term', 'campus', 'department'], target: '0' },
    ],
    roles: [
      { roleCode: 'TENANT_ADMIN', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_ACCOUNTANT', roleType: 'GLOBAL' },
      { roleCode: 'HR_ADMIN', roleType: 'GLOBAL' },
      { roleCode: 'SALES_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'SALES_REP', roleType: 'GLOBAL' },
      { roleCode: 'EDU_ADMISSION_OFFICER', roleName: '招生专员', roleType: 'TENANT', permissions: ['edu:admission:read', 'edu:admission:write', 'edu:admission:offer', 'edu:admission:confirm'] },
      { roleCode: 'EDU_REGISTRAR', roleName: '学籍管理员', roleType: 'TENANT', permissions: ['edu:student:read', 'edu:student:write', 'edu:student:status', 'edu:admission:read', 'edu:admission:confirm'] },
      { roleCode: 'EDU_ACADEMIC_AFFAIRS', roleName: '教务管理员', roleType: 'TENANT', permissions: ['edu:academic:read', 'edu:academic:write', 'edu:academic:schedule', 'edu:academic:exam', 'edu:student:read'] },
      { roleCode: 'EDU_TEACHER', roleName: '任课教师', roleType: 'TENANT', permissions: ['edu:academic:read', 'edu:student:read'] },
      { roleCode: 'EDU_CLASS_ADVISOR', roleName: '班主任', roleType: 'TENANT', permissions: ['edu:student:read', 'edu:academic:read', 'edu:admission:read'] },
    ]
  },
  {
    suiteCode: 'logistics',
    suiteName: '物流运输行业套件',
    industryCode: 'LOGISTICS',
    vendor: '丰麟云创',
    latestVersion: '1.0.0',
    status: 'PUBLISHED',
    releaseStatus: 'MVP 已交付',
    minPlatformVersion: '5.0.0',
    description: '以「运输订单到运费结算 + 仓储库存 + 客户服务」为主轴，覆盖 3PL、专线、仓配一体与冷链运输企业的开通包。',
    requiredUnits: [
      'SCM-TMS-01', 'SCM-TMS-02', 'SCM-TMS-03', 'SCM-TMS-04',
      'P2-11', 'P1-9', 'P2-12', 'P1-8', 'P1-7', 'P1-10', 'P2-13', 'P1-13',
      'P0-4', 'P1-3', 'P1-4', 'P1-6', 'P2-07', 'P1-5', 'P0-5',
      'P0-2', 'P0-3', 'P0-7', 'P0-1', 'P0-6', 'P0-8', 'P1-18', 'P1-19', 'P1-20'
    ],
    optionalUnits: ['P2-14', 'P2-09'],
    minimumCombos: [
      { code: 'demo', name: '最小可演示组合（13 单元）', unitCount: 13, scenario: '客户订单→运输订单→调度派车→出车→轨迹→签收→计费→对账→应收应付', note: '运输闭环售前演示' },
      { code: 'standard', name: '标准开通组合（26 单元）', unitCount: 26, scenario: '运输+仓配+客户服务+财务+人事的完整运营', note: '建议作为物流企业标准报价组合' },
      { code: 'full', name: '全量组合（30 单元）', unitCount: 30, scenario: '多网点、加盟、法务与合并报表', note: '按网点数量分批开通' },
    ],
    addOns: [
      { appId: 'fl-crm-channel', reason: '网点/加盟商准入、返利与渠道订单需要时开通' },
      { appId: 'fl-grc-legal', reason: '货损货差诉讼与外聘律师管理需要时开通' },
      { appId: 'fl-pm-project', reason: '入厂物流与供应链项目需要项目台账与成本时开通' },
      { appId: 'fl-eam-facility', reason: '分拨中心场地、月台与访客管理需要时开通' },
      { appId: 'fl-fin-consolidation', reason: '多法人网点合并报表需要时开通' },
      { appId: 'fl-ai', reason: '运量预测与客户流失预警试点' },
    ],
    dependencySummary: { platformServices: 6, middleware: 2, unitEdges: 11 },
    gaps: [
      { id: 'G-01', priority: 'P0', title: '路径优化、全局最优调度与车辆维保计划' },
      { id: 'G-04', priority: 'P1', title: '电子回单 POD 与影像归档' },
      { id: 'G-05', priority: 'P1', title: 'WMS 波次、拣选路径与库位策略' },
      { id: 'G-06', priority: 'P1', title: '物流数据集入 BI（及时率、准时率、差异率）' },
      { id: 'G-07', priority: 'P2', title: '多式联运单证与报关' },
      { id: 'G-08', priority: 'P2', title: '大客户 EDI/API 与客户自助对账门户' },
      { id: 'G-09', priority: 'P2', title: '危险品与冷链资质校验' },
      { id: 'G-10', priority: 'P1', title: '网点/区域行级数据范围' },
    ],
    kpis: [
      { kpiCode: 'LOG-KPI-17', name: '准时交付率', formula: '按承诺时效签收的运单数 / 已签收运单数', datasetCode: 'ds_tms_order', dimensions: ['site', 'customer', 'lane', 'period'], target: '≥ 95%' },
      { kpiCode: 'LOG-KPI-18', name: '车辆装载率', formula: '实际载重（或体积）/ 额定载重（或容积）', datasetCode: 'ds_tms_dispatch', dimensions: ['site', 'fleet', 'vehicle_type', 'period'], target: '≥ 85%' },
      { kpiCode: 'LOG-KPI-19', name: '运费差异率', formula: 'ABS(计费金额 - 对方账单金额) / 计费金额', datasetCode: 'ds_freight_reconcile', dimensions: ['legal_entity', 'partner', 'rule', 'period'], target: '≤ 1%' },
      { kpiCode: 'LOG-KPI-20', name: '轨迹完整率', formula: '有完整关键节点的运单数 / 在途运单数', datasetCode: 'ds_tms_tracking', dimensions: ['site', 'carrier', 'lane', 'period'], target: '≥ 95%' },
      { kpiCode: 'LOG-KPI-21', name: '单均调度耗时', formula: 'AVG(派车完成时间 - 订单确认时间)', datasetCode: 'ds_tms_dispatch', dimensions: ['site', 'dispatcher', 'period'], target: '≤ 3.6 分钟' },
    ],
    roles: [
      { roleCode: 'TENANT_ADMIN', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'FINANCE_ACCOUNTANT', roleType: 'GLOBAL' },
      { roleCode: 'SALES_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'SALES_REP', roleType: 'GLOBAL' },
      { roleCode: 'PROCUREMENT_MANAGER', roleType: 'GLOBAL' },
      { roleCode: 'WAREHOUSE_KEEPER', roleType: 'GLOBAL' },
      { roleCode: 'TMS_DISPATCHER', roleName: '调度员', roleType: 'TENANT', permissions: ['scm:tms:read', 'scm:tms:order:write', 'scm:tms:dispatch:write', 'scm:tms:track:read'] },
      { roleCode: 'FLEET_MANAGER', roleName: '车队主管', roleType: 'TENANT', permissions: ['scm:tms:read', 'scm:tms:dispatch:write', 'scm:tms:dispatch:reassign', 'scm:tms:geofence:write', 'scm:tms:track:read'] },
      { roleCode: 'DRIVER', roleName: '司机', roleType: 'TENANT', permissions: ['scm:tms:track:read', 'scm:tms:dispatch:write'] },
      { roleCode: 'FREIGHT_AUDITOR', roleName: '运费审核', roleType: 'TENANT', permissions: ['scm:freight:read', 'scm:freight:calc', 'scm:freight:reconcile'] },
      { roleCode: 'CRM_ACCOUNT_MANAGER', roleName: '客户经理', roleType: 'TENANT', permissions: ['scm:tms:read', 'scm:tms:track:read', 'crm:account:read'] },
    ]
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
// 内容包不提供单元级 config，这里保持空对象，待 suite_unit.config_json 由后端下发。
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
