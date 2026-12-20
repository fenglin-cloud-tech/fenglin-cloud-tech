// 数据域演示数据：驾驶舱、数据集、指标、资产、质量规则与术语表
// 所有数值为确定性生成，便于截图与测试复用，不依赖随机数

const nowIso = '2026-12-18T09:30:00+08:00'

function round2(value) {
  return Math.round(Number(value) * 100) / 100
}

function series(base, factors = [1, 1.04, 0.98, 1.09, 1.13, 1.07, 1.18, 1.24]) {
  return factors.map(factor => round2(base * factor))
}

const PERIODS = ['2026-12', '2026-11', '2026-10', '2026Q4']
const ORGS = ['集团', '华东大区', '华南大区', '北方大区', '西部大区']
const REGIONS = ['全部', '华东', '华南', '华北', '西部']
const TREND_LABELS = ['2026-05', '2026-06', '2026-07', '2026-08', '2026-09', '2026-10', '2026-11', '2026-12']

const ORG_FACTORS = {
  集团: 1,
  华东大区: 0.34,
  华南大区: 0.27,
  北方大区: 0.22,
  西部大区: 0.17
}

const REGION_FACTORS = {
  全部: 1,
  华东: 0.36,
  华南: 0.24,
  华北: 0.22,
  西部: 0.18
}

const PERIOD_FACTORS = {
  '2026-12': 1,
  '2026-11': 0.96,
  '2026-10': 0.93,
  '2026Q4': 2.92
}

function dashboardFactors(filters = {}) {
  const org = ORG_FACTORS[filters.org] || 1
  const region = REGION_FACTORS[filters.region] || 1
  const period = PERIOD_FACTORS[filters.period] || 1
  const scope = region !== 1 ? region : org
  return { scope, period, total: round2(scope * period) }
}

function scaleRow(row, factor, formats) {
  const next = { ...row }
  Object.entries(row).forEach(([key, value]) => {
    if (typeof value === 'number' && !formats?.[key]?.noScale) {
      next[key] = round2(value * factor)
    }
  })
  return next
}

const DASHBOARD_SEEDS = [
  {
    id: 'dash_revenue',
    code: 'DB-REV-001',
    name: '集团经营收入驾驶舱',
    domain: '经营分析',
    description: '集团合并口径营业收入、毛利与回款的核心经营视图，按区域与产品线拆解收入结构。',
    status: 'PUBLISHED',
    owner: '周衡',
    ownerDept: '经营管理部 / 经营分析组',
    updatedAt: '2026-12-18T08:40:00+08:00',
    publishedAt: '2026-12-01T10:00:00+08:00',
    refreshAt: '2026-12-18T08:40:00+08:00',
    cadence: '每日 08:30 自动刷新',
    kpis: [
      { key: 'revenue', label: '营业收入', value: 1286400000, format: 'currency', target: 1350000000, delta: 12.4, status: 'up', hint: '同比 +12.4%，完成年度目标 95.3%', trend: series(9.2, [0.82, 0.88, 0.86, 0.94, 1, 0.97, 1.08, 1.16]) },
      { key: 'gross', label: '毛利额', value: 412800000, format: 'currency', target: 430000000, delta: 8.7, status: 'up', hint: '毛利率 32.1%，较上月提升 0.6pp', trend: series(3.1, [0.85, 0.9, 0.88, 0.95, 1, 1.02, 1.1, 1.15]) },
      { key: 'cash', label: '回款金额', value: 1104200000, format: 'currency', target: 1200000000, delta: -3.2, status: 'risk', hint: '回款率 85.8%，华东大区账期拉长', trend: series(8.4, [1.05, 1.02, 0.99, 0.96, 0.98, 0.94, 0.92, 0.9]) },
      { key: 'margin', label: '综合毛利率', value: 32.1, format: 'percent', target: 33, delta: 0.6, status: 'flat', hint: '目标 33.0%，差距 0.9pp', trend: series(30.8, [0.99, 1, 0.995, 1.01, 1.02, 1.015, 1.03, 1.04]) },
      { key: 'orders', label: '有效订单数', value: 18642, format: 'number', target: 20000, delta: 6.9, status: 'up', hint: '客单价 6.9 万元，环比 +2.1%', trend: series(2450, [0.9, 0.93, 0.95, 0.98, 1, 1.02, 1.05, 1.08]) },
      { key: 'customers', label: '活跃客户数', value: 1248, format: 'number', target: 1300, delta: 4.2, status: 'up', hint: '新增客户 68 家，流失 21 家', trend: series(1180, [0.96, 0.97, 0.98, 0.99, 1, 1.01, 1.03, 1.05]) }
    ],
    trend: {
      title: '收入与毛利趋势',
      subtitle: '近 8 个月 · 合并口径',
      labels: TREND_LABELS,
      series: [
        { name: '营业收入', color: '#4ee1c1', values: series(148000000, [0.82, 0.88, 0.86, 0.94, 1, 0.97, 1.08, 1.16]) },
        { name: '毛利额', color: '#f5b45c', values: series(46800000, [0.85, 0.9, 0.88, 0.95, 1, 1.02, 1.1, 1.15]) }
      ]
    },
    bar: {
      title: '区域收入分布',
      subtitle: '2026 年 12 月 · 单位：万元',
      items: [
        { label: '华东', value: 46200 },
        { label: '华南', value: 31800 },
        { label: '华北', value: 27600 },
        { label: '西部', value: 14900 },
        { label: '海外', value: 8100 }
      ]
    },
    donut: {
      title: '产品收入结构',
      subtitle: '按产品线拆分',
      items: [
        { label: '云枢 SaaS', value: 46, color: '#4ee1c1' },
        { label: '行业解决方案', value: 27, color: '#f5b45c' },
        { label: '实施与咨询', value: 16, color: '#7aa2ff' },
        { label: '运维与增值', value: 11, color: '#f0709a' }
      ]
    },
    table: {
      title: '重点客户收入 Top 5',
      subtitle: '按合同确认收入排序',
      columns: [
        { key: 'customer', label: '客户' },
        { key: 'industry', label: '行业' },
        { key: 'revenue', label: '收入', format: 'currency' },
        { key: 'growth', label: '同比', format: 'percent' },
        { key: 'owner', label: '客户经理' }
      ],
      rows: [
        { customer: '恒远制造集团', industry: '装备制造', revenue: 86400000, growth: 18.2, owner: '陈涛' },
        { customer: '东辰医药', industry: '医药健康', revenue: 73200000, growth: 9.6, owner: '林清' },
        { customer: '海川物流', industry: '物流运输', revenue: 58600000, growth: 22.4, owner: '王敏' },
        { customer: '启明能源', industry: '能源电力', revenue: 51200000, growth: -3.1, owner: '赵磊' },
        { customer: '晟景地产', industry: '房地产', revenue: 43800000, growth: 6.8, owner: '周婷' }
      ]
    }
  },
  {
    id: 'dash_profit',
    code: 'DB-FIN-002',
    name: '利润与成本驾驶舱',
    domain: '财务',
    description: '利润中心视角的成本结构、费用率与经营利润，定位毛利与净利之间的主要漏损环节。',
    status: 'PUBLISHED',
    owner: '沈岚',
    ownerDept: '财务中心 / FP&A',
    updatedAt: '2026-12-18T08:20:00+08:00',
    publishedAt: '2026-11-20T09:00:00+08:00',
    refreshAt: '2026-12-18T08:20:00+08:00',
    cadence: '每日 08:00 自动刷新',
    kpis: [
      { key: 'op_profit', label: '经营利润', value: 184600000, format: 'currency', target: 200000000, delta: 5.4, status: 'up', hint: '经营利润率 14.4%', trend: series(1.42, [0.88, 0.91, 0.94, 0.99, 1, 1.02, 1.06, 1.1]) },
      { key: 'cost_rate', label: '成本费用率', value: 85.6, format: 'percent', target: 84, delta: -0.8, status: 'risk', hint: '高于目标 1.6pp，主要来自交付人力', trend: series(87.2, [1.02, 1.01, 1.005, 0.998, 0.99, 0.985, 0.982, 0.98]) },
      { key: 'rd', label: '研发投入', value: 142800000, format: 'currency', target: 150000000, delta: 9.1, status: 'up', hint: '研发费用率 11.1%，同比 +0.4pp', trend: series(1.12, [0.86, 0.9, 0.95, 0.98, 1, 1.03, 1.07, 1.12]) },
      { key: 'cashflow', label: '经营现金流', value: 96400000, format: 'currency', target: 110000000, delta: -6.7, status: 'risk', hint: '应收账期延长影响现金流', trend: series(0.78, [1.1, 1.06, 1.02, 0.99, 0.96, 0.93, 0.9, 0.86]) }
    ],
    trend: {
      title: '收入 / 成本 / 经营利润',
      subtitle: '近 8 个月 · 单位：万元',
      labels: TREND_LABELS,
      series: [
        { name: '收入', color: '#4ee1c1', values: series(142000000, [0.86, 0.9, 0.89, 0.95, 1, 0.98, 1.06, 1.12]) },
        { name: '成本费用', color: '#f0709a', values: series(121000000, [0.88, 0.91, 0.92, 0.96, 1, 1.01, 1.05, 1.09]) },
        { name: '经营利润', color: '#f5b45c', values: series(19300000, [0.82, 0.88, 0.85, 0.93, 1, 0.97, 1.08, 1.16]) }
      ]
    },
    bar: {
      title: '成本构成',
      subtitle: '2026 年 12 月 · 单位：万元',
      items: [
        { label: '人力成本', value: 48200 },
        { label: '项目交付', value: 31600 },
        { label: '云资源', value: 14800 },
        { label: '市场费用', value: 9600 },
        { label: '管理费用', value: 7200 }
      ]
    },
    donut: {
      title: '费用率结构',
      subtitle: '占营业收入比例',
      items: [
        { label: '研发费用', value: 34, color: '#4ee1c1' },
        { label: '销售费用', value: 28, color: '#f5b45c' },
        { label: '管理费用', value: 22, color: '#7aa2ff' },
        { label: '财务费用', value: 16, color: '#f0709a' }
      ]
    },
    table: {
      title: '利润中心偏差 Top 5',
      subtitle: '预算完成率低于 95% 的利润中心',
      columns: [
        { key: 'unit', label: '利润中心' },
        { key: 'budget', label: '预算利润', format: 'currency' },
        { key: 'actual', label: '实际利润', format: 'currency' },
        { key: 'rate', label: '完成率', format: 'percent' },
        { key: 'reason', label: '主要偏差原因' }
      ],
      rows: [
        { unit: '华东交付中心', budget: 42800000, actual: 36200000, rate: 84.6, reason: '项目延期确认收入' },
        { unit: '行业解决方案部', budget: 36400000, actual: 33100000, rate: 90.9, reason: '外采成本上升' },
        { unit: '华南销售大区', budget: 28600000, actual: 26400000, rate: 92.3, reason: '渠道返点增加' },
        { unit: '云服务事业部', budget: 31200000, actual: 29300000, rate: 93.9, reason: '资源单价上涨' },
        { unit: '西部销售大区', budget: 18600000, actual: 17600000, rate: 94.6, reason: '新客户折扣' }
      ]
    }
  },
  {
    id: 'dash_supply',
    code: 'DB-SCM-003',
    name: '供应链交付驾驶舱',
    domain: '供应链',
    description: '采购到交付全链路的准时率、库存周转与供应商履约表现，识别交付瓶颈与库存风险。',
    status: 'DRAFT',
    owner: '顾言',
    ownerDept: '供应链中心 / 运营分析',
    updatedAt: '2026-12-17T18:10:00+08:00',
    publishedAt: '',
    refreshAt: '2026-12-17T18:10:00+08:00',
    cadence: '每日 07:30 自动刷新',
    kpis: [
      { key: 'ontime', label: '订单准时交付率', value: 94.8, format: 'percent', target: 96, delta: 1.2, status: 'up', hint: '距目标 1.2pp，华北仓仍有缺口', trend: series(93.2, [0.99, 1, 1.005, 1.01, 1.012, 1.015, 1.018, 1.017]) },
      { key: 'cycle', label: '库存周转天数', value: 42.6, format: 'number', target: 38, delta: -4.8, status: 'risk', hint: '高于目标 4.6 天，成品库存积压', trend: series(46.2, [1.02, 1.01, 1.005, 0.99, 0.98, 0.97, 0.955, 0.922]) },
      { key: 'supplier', label: '供应商履约评分', value: 91.4, format: 'number', target: 92, delta: 2.6, status: 'flat', hint: '3 家供应商进入预警名单', trend: series(88.6, [0.99, 1, 1.005, 1.01, 1.015, 1.02, 1.025, 1.032]) },
      { key: 'stockout', label: '缺货预警 SKU', value: 37, format: 'number', target: 20, delta: 18.5, status: 'risk', hint: '主要集中在电子元器件', trend: series(24, [1, 1.05, 1.12, 1.18, 1.24, 1.3, 1.42, 1.54]) }
    ],
    trend: {
      title: '准时交付率与履约评分',
      subtitle: '近 8 个月',
      labels: TREND_LABELS,
      series: [
        { name: '准时交付率', color: '#4ee1c1', values: series(92.8, [0.995, 1, 1.002, 1.006, 1.01, 1.014, 1.018, 1.022]) },
        { name: '供应商评分', color: '#f5b45c', values: series(89.2, [0.99, 0.995, 1, 1.004, 1.01, 1.015, 1.02, 1.025]) }
      ]
    },
    bar: {
      title: '区域仓库存金额',
      subtitle: '2026 年 12 月 · 单位：万元',
      items: [
        { label: '上海仓', value: 18600 },
        { label: '广州仓', value: 12400 },
        { label: '北京仓', value: 10800 },
        { label: '成都仓', value: 6800 },
        { label: '武汉仓', value: 5200 }
      ]
    },
    donut: {
      title: '交付延迟原因',
      subtitle: '近 30 天工单归因',
      items: [
        { label: '供应商延期', value: 38, color: '#f0709a' },
        { label: '物流在途', value: 26, color: '#f5b45c' },
        { label: '仓内作业', value: 21, color: '#4ee1c1' },
        { label: '需求变更', value: 15, color: '#7aa2ff' }
      ]
    },
    table: {
      title: '供应商履约预警',
      subtitle: '评分低于 85 分或延期超过 3 次',
      columns: [
        { key: 'supplier', label: '供应商' },
        { key: 'category', label: '品类' },
        { key: 'score', label: '履约评分', format: 'number' },
        { key: 'delay', label: '延期次数', format: 'number' },
        { key: 'action', label: '处置建议' }
      ],
      rows: [
        { supplier: '苏州精工电子', category: '电子元器件', score: 78.4, delay: 6, action: '启动替代供应商认证' },
        { supplier: '东莞恒达结构件', category: '结构件', score: 81.2, delay: 4, action: '约定整改与赔付条款' },
        { supplier: '宁波华远包装', category: '包装材料', score: 83.6, delay: 3, action: '调整安全库存策略' },
        { supplier: '深圳讯联模组', category: '通信模组', score: 84.9, delay: 3, action: '周度履约复盘' },
        { supplier: '无锡盛昌线束', category: '线束', score: 86.1, delay: 2, action: '保持观察' }
      ]
    }
  },
  {
    id: 'dash_talent',
    code: 'DB-HCM-004',
    name: '人力效能驾驶舱',
    domain: '人力',
    description: '组织编制、人效与流动的关键指标，支撑人力预算与关键岗位保留决策。',
    status: 'PUBLISHED',
    owner: '许宁',
    ownerDept: '人力中心 / HRBP',
    updatedAt: '2026-12-16T17:40:00+08:00',
    publishedAt: '2026-10-08T09:30:00+08:00',
    refreshAt: '2026-12-16T17:40:00+08:00',
    cadence: '每周一 08:00 自动刷新',
    kpis: [
      { key: 'headcount', label: '在职人数', value: 2864, format: 'number', target: 3000, delta: 3.8, status: 'up', hint: '编制使用率 95.5%', trend: series(2680, [0.97, 0.98, 0.99, 1, 1.01, 1.02, 1.03, 1.05]) },
      { key: 'perf', label: '人均营收', value: 449000, format: 'currency', target: 460000, delta: 7.2, status: 'up', hint: '同比 +7.2%，接近目标', trend: series(382000, [0.88, 0.9, 0.93, 0.96, 1, 1.02, 1.06, 1.1]) },
      { key: 'churn', label: '主动流失率', value: 8.6, format: 'percent', target: 8, delta: 1.4, status: 'risk', hint: '研发序列流失率 11.2%', trend: series(7.8, [1.01, 0.99, 1.02, 1.04, 1.06, 1.08, 1.1, 1.12]) },
      { key: 'offer', label: 'Offer 接受率', value: 87.4, format: 'percent', target: 90, delta: 2.1, status: 'flat', hint: '高级岗位接受率 81%', trend: series(84.2, [0.98, 0.99, 1, 1.005, 1.01, 1.02, 1.03, 1.04]) }
    ],
    trend: {
      title: '人数与人均营收',
      subtitle: '近 8 个月',
      labels: TREND_LABELS,
      series: [
        { name: '在职人数', color: '#4ee1c1', values: series(2620, [0.98, 0.985, 0.99, 1, 1.005, 1.01, 1.02, 1.035]) },
        { name: '人均营收（千元）', color: '#f5b45c', values: series(340, [0.9, 0.92, 0.95, 0.98, 1, 1.03, 1.07, 1.11]) }
      ]
    },
    bar: {
      title: '各部门编制使用',
      subtitle: '在职 / 编制',
      items: [
        { label: '研发中心', value: 1180 },
        { label: '交付中心', value: 726 },
        { label: '销售体系', value: 486 },
        { label: '职能平台', value: 312 },
        { label: '客户成功', value: 160 }
      ]
    },
    donut: {
      title: '人员结构',
      subtitle: '按序列拆分',
      items: [
        { label: '研发序列', value: 41, color: '#4ee1c1' },
        { label: '交付序列', value: 25, color: '#f5b45c' },
        { label: '销售序列', value: 17, color: '#7aa2ff' },
        { label: '职能序列', value: 11, color: '#f0709a' },
        { label: '其他', value: 6, color: '#8b9bb4' }
      ]
    },
    table: {
      title: '关键岗位保留风险',
      subtitle: '风险等级高且不可替代',
      columns: [
        { key: 'role', label: '岗位' },
        { key: 'dept', label: '部门' },
        { key: 'risk', label: '流失风险' },
        { key: 'impact', label: '业务影响' },
        { key: 'action', label: '保留动作' }
      ],
      rows: [
        { role: '云原生架构师', dept: '平台研发部', risk: '高', impact: '核心产品路线', action: '专项激励与晋升通道' },
        { role: '行业解决方案总监', dept: '行业解决方案部', risk: '高', impact: '头部客户续约', action: '股权激励沟通' },
        { role: '数据平台负责人', dept: '数据智能部', risk: '中高', impact: '数据中台交付', action: '增加团队编制' },
        { role: '大客户销售总监', dept: '华东大区', risk: '中', impact: '区域收入 34%', action: '调整提成结构' },
        { role: '交付项目经理', dept: '交付中心', risk: '中', impact: '重点项目交付', action: '轮岗与导师制' }
      ]
    }
  },
  {
    id: 'dash_customer',
    code: 'DB-CRM-005',
    name: '客户增长驾驶舱',
    domain: '客户',
    description: '从线索到回款的客户增长漏斗、客户健康度与续约风险，支撑销售与客户成功协同。',
    status: 'DRAFT',
    owner: '林清',
    ownerDept: '客户成功中心 / 增长分析',
    updatedAt: '2026-12-17T16:20:00+08:00',
    publishedAt: '',
    refreshAt: '2026-12-17T16:20:00+08:00',
    cadence: '每日 09:00 自动刷新',
    kpis: [
      { key: 'leads', label: '新增线索', value: 4860, format: 'number', target: 5200, delta: 14.6, status: 'up', hint: '线索转商机率 28.4%', trend: series(420, [0.92, 0.96, 0.94, 1, 1.04, 1.08, 1.12, 1.18]) },
      { key: 'win', label: '商机赢单率', value: 31.2, format: 'percent', target: 33, delta: -1.8, status: 'risk', hint: '价格竞争导致丢单增加', trend: series(33.4, [1.01, 1, 0.995, 0.99, 0.985, 0.975, 0.968, 0.958]) },
      { key: 'nps', label: '客户 NPS', value: 54, format: 'number', target: 58, delta: 3, status: 'flat', hint: '实施类项目 NPS 偏低', trend: series(49, [0.98, 0.99, 1, 1.01, 1.02, 1.04, 1.06, 1.08]) },
      { key: 'renewal', label: '续约率', value: 92.6, format: 'percent', target: 94, delta: 1.1, status: 'up', hint: '3 家战略客户存在流失风险', trend: series(91.2, [0.99, 1, 1.002, 1.004, 1.008, 1.01, 1.012, 1.015]) }
    ],
    trend: {
      title: '线索 / 商机 / 赢单',
      subtitle: '近 8 个月',
      labels: TREND_LABELS,
      series: [
        { name: '新增线索', color: '#4ee1c1', values: series(560, [0.9, 0.94, 0.92, 0.98, 1, 1.03, 1.07, 1.12]) },
        { name: '赢单数', color: '#f5b45c', values: series(86, [0.92, 0.95, 0.94, 0.98, 1, 1.02, 1.05, 1.08]) }
      ]
    },
    bar: {
      title: '行业商机金额',
      subtitle: '2026 年 12 月 · 单位：万元',
      items: [
        { label: '装备制造', value: 18600 },
        { label: '医药健康', value: 14200 },
        { label: '物流运输', value: 11800 },
        { label: '能源电力', value: 9600 },
        { label: '房地产', value: 6200 }
      ]
    },
    donut: {
      title: '客户健康度',
      subtitle: '按客户数占比',
      items: [
        { label: '健康', value: 58, color: '#4ee1c1' },
        { label: '关注', value: 27, color: '#f5b45c' },
        { label: '风险', value: 11, color: '#f0709a' },
        { label: '流失', value: 4, color: '#8b9bb4' }
      ]
    },
    table: {
      title: '续约风险客户',
      subtitle: '未来 90 天到期且健康度偏低',
      columns: [
        { key: 'customer', label: '客户' },
        { key: 'arr', label: '年度合同额', format: 'currency' },
        { key: 'health', label: '健康度' },
        { key: 'expire', label: '到期日' },
        { key: 'action', label: '跟进策略' }
      ],
      rows: [
        { customer: '启明能源', arr: 12600000, health: '风险', expire: '2027-01-31', action: '高层拜访 + 价值复盘' },
        { customer: '晟景地产', arr: 8600000, health: '关注', expire: '2027-02-15', action: '使用率提升计划' },
        { customer: '海川物流', arr: 7400000, health: '关注', expire: '2027-03-01', action: '增购方案沟通' },
        { customer: '东辰医药', arr: 6800000, health: '健康', expire: '2027-03-20', action: '标杆案例共建' },
        { customer: '恒远制造集团', arr: 15800000, health: '健康', expire: '2027-03-31', action: '续约提前锁定' }
      ]
    }
  },
  {
    id: 'dash_project',
    code: 'DB-PRJ-006',
    name: '项目经营驾驶舱',
    domain: '项目',
    description: '项目组合的收入、成本、毛利与交付健康度，识别低毛利与高风险项目。',
    status: 'PUBLISHED',
    owner: '唐越',
    ownerDept: '交付中心 / PMO',
    updatedAt: '2026-12-18T07:50:00+08:00',
    publishedAt: '2026-12-05T09:00:00+08:00',
    refreshAt: '2026-12-18T07:50:00+08:00',
    cadence: '每日 07:30 自动刷新',
    kpis: [
      { key: 'projects', label: '在管项目', value: 186, format: 'number', target: 180, delta: 5.7, status: 'up', hint: '其中高风险项目 12 个', trend: series(168, [0.97, 0.98, 0.99, 1, 1.01, 1.03, 1.05, 1.07]) },
      { key: 'ontime', label: '里程碑准时率', value: 88.4, format: 'percent', target: 92, delta: -2.3, status: 'risk', hint: '交付资源冲突是主因', trend: series(91.2, [1.01, 1, 0.995, 0.99, 0.985, 0.978, 0.972, 0.968]) },
      { key: 'profit', label: '项目毛利率', value: 29.8, format: 'percent', target: 32, delta: -1.6, status: 'risk', hint: '外采占比较高的项目拖累', trend: series(31.6, [1.01, 1, 0.995, 0.99, 0.982, 0.975, 0.968, 0.962]) },
      { key: 'wip', label: '在建收入', value: 486000000, format: 'currency', target: 500000000, delta: 9.4, status: 'up', hint: '完工百分比法确认', trend: series(3.4, [0.86, 0.9, 0.93, 0.96, 1, 1.03, 1.07, 1.12]) }
    ],
    trend: {
      title: '项目收入与毛利',
      subtitle: '近 8 个月 · 单位：万元',
      labels: TREND_LABELS,
      series: [
        { name: '项目收入', color: '#4ee1c1', values: series(56000000, [0.86, 0.9, 0.93, 0.96, 1, 1.03, 1.07, 1.12]) },
        { name: '项目毛利', color: '#f5b45c', values: series(16800000, [0.84, 0.88, 0.9, 0.94, 1, 1.02, 1.06, 1.1]) }
      ]
    },
    bar: {
      title: '项目收入分布',
      subtitle: '按行业 · 单位：万元',
      items: [
        { label: '制造', value: 28600 },
        { label: '医药', value: 21800 },
        { label: '物流', value: 16400 },
        { label: '能源', value: 12800 },
        { label: '地产', value: 8600 }
      ]
    },
    donut: {
      title: '项目健康度',
      subtitle: '按项目数占比',
      items: [
        { label: '健康', value: 62, color: '#4ee1c1' },
        { label: '关注', value: 24, color: '#f5b45c' },
        { label: '风险', value: 11, color: '#f0709a' },
        { label: '暂停', value: 3, color: '#8b9bb4' }
      ]
    },
    table: {
      title: '低毛利项目 Top 5',
      subtitle: '毛利率低于 20% 且在建',
      columns: [
        { key: 'project', label: '项目' },
        { key: 'customer', label: '客户' },
        { key: 'revenue', label: '在建收入', format: 'currency' },
        { key: 'margin', label: '毛利率', format: 'percent' },
        { key: 'risk', label: '风险' }
      ],
      rows: [
        { project: '启明能源数据中台', customer: '启明能源', revenue: 28600000, margin: 12.4, risk: '高' },
        { project: '晟景地产数字化一期', customer: '晟景地产', revenue: 18400000, margin: 14.8, risk: '中高' },
        { project: '海川物流 TMS 升级', customer: '海川物流', revenue: 12600000, margin: 16.2, risk: '中' },
        { project: '东辰医药 GxP 合规', customer: '东辰医药', revenue: 9800000, margin: 18.6, risk: '中' },
        { project: '恒远制造 MES 集成', customer: '恒远制造集团', revenue: 8600000, margin: 19.4, risk: '低' }
      ]
    }
  }
]

function dashboardSummary(seed) {
  return {
    id: seed.id,
    code: seed.code,
    name: seed.name,
    domain: seed.domain,
    description: seed.description,
    status: seed.status,
    owner: seed.owner,
    ownerDept: seed.ownerDept,
    updatedAt: seed.updatedAt,
    publishedAt: seed.publishedAt,
    refreshAt: seed.refreshAt,
    cadence: seed.cadence,
    kpiCount: seed.kpis.length,
    chartCount: 3
  }
}

export function buildDashboardDetail(seed, filters = {}) {
  const factor = dashboardFactors(filters)
  const applied = {
    period: filters.period || PERIODS[0],
    org: filters.org || ORGS[0],
    region: filters.region || REGIONS[0]
  }
  const scaledKpis = seed.kpis.map(kpi => ({
    ...kpi,
    value: round2(kpi.value * factor.total),
    trend: kpi.trend.map(value => round2(value * factor.total))
  }))
  const scaledTrend = {
    ...seed.trend,
    series: seed.trend.series.map(item => ({
      ...item,
      values: item.values.map(value => round2(value * factor.total))
    }))
  }
  const scaledBar = {
    ...seed.bar,
    items: seed.bar.items.map(item => ({ ...item, value: round2(item.value * factor.total) }))
  }
  const scaledDonut = {
    ...seed.donut,
    items: seed.donut.items.map(item => ({ ...item, value: item.value }))
  }
  const formats = Object.fromEntries(seed.table.columns.map(column => [column.key, column]))
  const scaledTable = {
    ...seed.table,
    rows: seed.table.rows.map(row => scaleRow(row, factor.total, formats))
  }
  return {
    ...dashboardSummary(seed),
    refreshAt: seed.refreshAt,
    filterOptions: {
      periods: PERIODS,
      orgs: ORGS,
      regions: REGIONS
    },
    appliedFilters: applied,
    filtersActive: applied.period !== PERIODS[0] || applied.org !== ORGS[0] || applied.region !== REGIONS[0],
    kpis: scaledKpis,
    trend: scaledTrend,
    bar: scaledBar,
    donut: scaledDonut,
    table: scaledTable,
    insight: [
      `当前口径：${applied.org} / ${applied.region} / ${applied.period}，数据完成度 98.6%。`,
      '收入增长主要由云枢 SaaS 与行业解决方案驱动，华东区域贡献 36%。',
      '回款率低于目标 4.2pp，建议优先跟进 3 家账期超过 60 天的战略客户。'
    ]
  }
}

// ---------- 自助分析数据集 ----------

const REGION_SEED = [
  { region: '华东', factor: 1.18, owner: '陈涛' },
  { region: '华南', factor: 0.92, owner: '林清' },
  { region: '华北', factor: 0.84, owner: '王敏' },
  { region: '西部', factor: 0.62, owner: '赵磊' }
]

const MONTH_SEED = [
  { month: '2026-07', factor: 0.9 },
  { month: '2026-08', factor: 0.94 },
  { month: '2026-09', factor: 1 },
  { month: '2026-10', factor: 1.04 },
  { month: '2026-11', factor: 1.08 },
  { month: '2026-12', factor: 1.16 }
]

const PRODUCT_SEED = [
  { product: '云枢 SaaS', price: 128000, costRate: 0.58 },
  { product: '行业解决方案', price: 360000, costRate: 0.68 },
  { product: '实施与咨询', price: 186000, costRate: 0.72 },
  { product: '运维与增值', price: 68000, costRate: 0.46 }
]

const CHANNEL_SEED = [
  { channel: '直销', factor: 1 },
  { channel: '渠道', factor: 0.72 },
  { channel: '线上', factor: 0.48 }
]

function noise(seed) {
  const value = Math.sin(seed * 12.9898) * 43758.5453
  return value - Math.floor(value)
}

function buildOrderRows() {
  const rows = []
  let index = 0
  REGION_SEED.forEach(region => {
    MONTH_SEED.forEach(month => {
      PRODUCT_SEED.forEach(product => {
        CHANNEL_SEED.forEach(channel => {
          index += 1
          const variance = 0.86 + noise(index) * 0.3
          const quantity = Math.max(8, Math.round(36 * region.factor * month.factor * channel.factor * variance))
          const amount = Math.round(product.price * quantity * (0.94 + noise(index + 7) * 0.12))
          const cost = Math.round(amount * product.costRate * (0.97 + noise(index + 13) * 0.06))
          rows.push({
            id: `ord_${String(index).padStart(4, '0')}`,
            region: region.region,
            month: month.month,
            product: product.product,
            channel: channel.channel,
            owner: region.owner,
            quantity,
            amount,
            cost,
            profit: amount - cost
          })
        })
      })
    })
  })
  return rows
}

const INDUSTRIES = [
  { industry: '装备制造', factor: 1.24 },
  { industry: '医药健康', factor: 1.02 },
  { industry: '物流运输', factor: 0.86 },
  { industry: '能源电力', factor: 0.94 },
  { industry: '房地产', factor: 0.7 }
]

const STAGES = [
  { stage: '线索', factor: 1, winRate: 0 },
  { stage: '需求确认', factor: 0.72, winRate: 0 },
  { stage: '方案报价', factor: 0.54, winRate: 0 },
  { stage: '商务谈判', factor: 0.38, winRate: 0 },
  { stage: '赢单', factor: 0.21, winRate: 100 },
  { stage: '丢单', factor: 0.17, winRate: 0 }
]

function buildOpportunityRows() {
  const rows = []
  let index = 0
  INDUSTRIES.forEach(industry => {
    MONTH_SEED.forEach(month => {
      STAGES.forEach(stage => {
        index += 1
        const variance = 0.82 + noise(index + 31) * 0.36
        const count = Math.max(1, Math.round(18 * industry.factor * stage.factor * variance))
        const amount = Math.round(620000 * count * (0.9 + noise(index + 41) * 0.2))
        rows.push({
          id: `opp_${String(index).padStart(4, '0')}`,
          industry: industry.industry,
          month: month.month,
          stage: stage.stage,
          owner: REGION_SEED[index % REGION_SEED.length].owner,
          count,
          amount,
          winRate: stage.winRate
        })
      })
    })
  })
  return rows
}

const DATASETS = [
  {
    id: 'ds_order',
    name: '销售订单明细',
    domain: '客户 / 交易',
    description: '订单粒度的区域、产品线、渠道与金额明细，T+1 更新，覆盖 2026-07 至 2026-12。',
    owner: '数据智能部 / 交易数据组',
    updatedAt: '2026-12-18T06:00:00+08:00',
    dimensions: [
      { key: 'region', label: '区域' },
      { key: 'month', label: '月份' },
      { key: 'product', label: '产品线' },
      { key: 'channel', label: '渠道' },
      { key: 'owner', label: '客户经理' }
    ],
    measures: [
      { key: 'amount', label: '订单金额', format: 'currency', aggregation: 'SUM' },
      { key: 'cost', label: '订单成本', format: 'currency', aggregation: 'SUM' },
      { key: 'profit', label: '毛利额', format: 'currency', aggregation: 'SUM' },
      { key: 'quantity', label: '订单数量', format: 'number', aggregation: 'SUM' }
    ],
    rows: buildOrderRows()
  },
  {
    id: 'ds_opportunity',
    name: '商机与漏斗明细',
    domain: '客户 / 增长',
    description: '按行业、阶段与月份沉淀的商机漏斗数据，用于赢单率与管道健康度分析。',
    owner: '客户成功中心 / 增长分析组',
    updatedAt: '2026-12-17T22:10:00+08:00',
    dimensions: [
      { key: 'industry', label: '行业' },
      { key: 'month', label: '月份' },
      { key: 'stage', label: '商机阶段' },
      { key: 'owner', label: '负责人' }
    ],
    measures: [
      { key: 'amount', label: '商机金额', format: 'currency', aggregation: 'SUM' },
      { key: 'count', label: '商机数量', format: 'number', aggregation: 'SUM' },
      { key: 'winRate', label: '赢单率', format: 'percent', aggregation: 'AVG' }
    ],
    rows: buildOpportunityRows()
  }
]

function datasetSummary(dataset) {
  return {
    id: dataset.id,
    name: dataset.name,
    domain: dataset.domain,
    description: dataset.description,
    owner: dataset.owner,
    updatedAt: dataset.updatedAt,
    rowCount: dataset.rows.length,
    dimensionCount: dataset.dimensions.length,
    measureCount: dataset.measures.length,
    dimensions: dataset.dimensions,
    measures: dataset.measures
  }
}

// ---------- 指标 ----------

const METRICS = [
  {
    id: 'm_revenue',
    code: 'M_REV_001',
    name: '营业收入',
    english: 'Operating Revenue',
    domain: '财务',
    type: 'ATOMIC',
    unit: '元',
    status: 'CERTIFIED',
    owner: '周衡',
    ownerDept: '经营管理部',
    steward: '数据智能部 / 指标治理组',
    version: 'v2.4',
    updatedAt: '2026-12-15T14:20:00+08:00',
    freshness: 'T+1',
    qualityScore: 98.6,
    definition: '企业在正常经营活动中形成的经济利益总流入，按企业会计准则第 14 号收入准则确认。',
    caliber: '合并口径，剔除内部交易；按合同履约义务完成进度确认，含税金额还原为不含税金额。',
    formula: 'SUM(fct_order.paid_amount) - SUM(fct_order.refund_amount) WHERE status IN (\'PAID\',\'SETTLED\')',
    dimensions: ['期间', '区域', '产品线', '渠道', '客户行业'],
    sourceTables: ['dwd_order_fact', 'dim_customer', 'dim_product'],
    tags: ['核心指标', '财务口径', '董事会报表'],
    versions: [
      { version: 'v2.4', date: '2026-12-15', author: '周衡', change: '新增退款金额扣减口径，与财务总账对齐', status: 'CURRENT' },
      { version: 'v2.3', date: '2026-09-01', author: '沈岚', change: '统一含税与不含税金额换算规则', status: 'HISTORY' },
      { version: 'v2.2', date: '2026-05-18', author: '周衡', change: '补充渠道维度与海外区域', status: 'HISTORY' },
      { version: 'v2.1', date: '2026-01-10', author: '沈岚', change: '首次纳入集团合并报表', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dwd_order_fact', name: 'dwd_order_fact', type: 'TABLE', domain: '交易' },
        { id: 'dim_customer', name: 'dim_customer', type: 'TABLE', domain: '客户' },
        { id: 'dim_product', name: 'dim_product', type: 'TABLE', domain: '产品' }
      ],
      downstream: [
        { id: 'dash_revenue', name: '集团经营收入驾驶舱', type: 'DASHBOARD', domain: '经营分析' },
        { id: 'dash_profit', name: '利润与成本驾驶舱', type: 'DASHBOARD', domain: '财务' },
        { id: 'rep_monthly_revenue', name: '月度收入分析报表', type: 'REPORT', domain: '自助分析' }
      ]
    },
    related: ['m_gross_margin', 'm_order_amount']
  },
  {
    id: 'm_gross_margin',
    code: 'M_FIN_002',
    name: '综合毛利率',
    english: 'Gross Margin Rate',
    domain: '财务',
    type: 'DERIVED',
    unit: '%',
    status: 'CERTIFIED',
    owner: '沈岚',
    ownerDept: '财务中心 / FP&A',
    steward: '数据智能部 / 指标治理组',
    version: 'v1.8',
    updatedAt: '2026-12-12T10:05:00+08:00',
    freshness: 'T+1',
    qualityScore: 97.2,
    definition: '毛利额占营业收入的比重，反映核心业务的盈利能力。',
    caliber: '毛利额 = 营业收入 - 营业成本；成本采用移动加权平均，包含直接交付人力与外采成本。',
    formula: '(SUM(revenue) - SUM(cost)) / SUM(revenue) * 100',
    dimensions: ['期间', '区域', '产品线', '客户'],
    sourceTables: ['dws_fin_profit_month', 'dwd_order_fact'],
    tags: ['核心指标', '盈利能力'],
    versions: [
      { version: 'v1.8', date: '2026-12-12', author: '沈岚', change: '外采成本按项目归集，修正跨期摊销', status: 'CURRENT' },
      { version: 'v1.7', date: '2026-08-20', author: '沈岚', change: '成本口径纳入云资源分摊', status: 'HISTORY' },
      { version: 'v1.6', date: '2026-03-02', author: '周衡', change: '新增产品线维度', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dws_fin_profit_month', name: 'dws_fin_profit_month', type: 'TABLE', domain: '财务' },
        { id: 'dwd_order_fact', name: 'dwd_order_fact', type: 'TABLE', domain: '交易' }
      ],
      downstream: [
        { id: 'dash_revenue', name: '集团经营收入驾驶舱', type: 'DASHBOARD', domain: '经营分析' },
        { id: 'dash_project', name: '项目经营驾驶舱', type: 'DASHBOARD', domain: '项目' },
        { id: 'rep_product_margin', name: '产品线毛利月报', type: 'REPORT', domain: '自助分析' }
      ]
    },
    related: ['m_revenue', 'm_project_profit']
  },
  {
    id: 'm_order_amount',
    code: 'M_CRM_003',
    name: '订单金额',
    english: 'Order Amount',
    domain: '客户',
    type: 'ATOMIC',
    unit: '元',
    status: 'CERTIFIED',
    owner: '林清',
    ownerDept: '客户成功中心',
    steward: '数据智能部 / 交易数据组',
    version: 'v3.1',
    updatedAt: '2026-12-16T09:40:00+08:00',
    freshness: 'T+1',
    qualityScore: 99.1,
    definition: '已确认销售订单的含税金额合计，不包含取消与退货订单。',
    caliber: '按订单确认时间归属期间；订单状态为已确认、已发货、已签收；退货按原订单冲减。',
    formula: 'SUM(order.total_amount) WHERE order.status IN (\'CONFIRMED\',\'SHIPPED\',\'SIGNED\')',
    dimensions: ['期间', '区域', '产品线', '渠道', '客户'],
    sourceTables: ['dwd_order_fact', 'dim_customer'],
    tags: ['交易指标', '销售管理'],
    versions: [
      { version: 'v3.1', date: '2026-12-16', author: '林清', change: '退货订单按原单期间冲减', status: 'CURRENT' },
      { version: 'v3.0', date: '2026-10-08', author: '林清', change: '接入订单履约状态机', status: 'HISTORY' },
      { version: 'v2.9', date: '2026-06-30', author: '陈涛', change: '增加渠道维度', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dwd_order_fact', name: 'dwd_order_fact', type: 'TABLE', domain: '交易' },
        { id: 'dim_customer', name: 'dim_customer', type: 'TABLE', domain: '客户' }
      ],
      downstream: [
        { id: 'dash_customer', name: '客户增长驾驶舱', type: 'DASHBOARD', domain: '客户' },
        { id: 'rep_order_detail', name: '订单明细分析报表', type: 'REPORT', domain: '自助分析' }
      ]
    },
    related: ['m_revenue', 'm_customer_churn']
  },
  {
    id: 'm_delivery_ontime',
    code: 'M_SCM_004',
    name: '订单准时交付率',
    english: 'On-time Delivery Rate',
    domain: '供应链',
    type: 'DERIVED',
    unit: '%',
    status: 'CERTIFIED',
    owner: '顾言',
    ownerDept: '供应链中心 / 运营分析',
    steward: '数据智能部 / 供应链数据组',
    version: 'v2.0',
    updatedAt: '2026-12-14T16:30:00+08:00',
    freshness: 'T+1',
    qualityScore: 96.4,
    definition: '在承诺交期内完成签收的订单数占应交付订单数的比例。',
    caliber: '以客户签收时间与承诺交付日期比较，允许 0 天宽限；部分交付按订单行判断。',
    formula: 'COUNT(order.signed_at <= order.promised_at) / COUNT(order) * 100',
    dimensions: ['期间', '区域', '仓库', '供应商', '产品线'],
    sourceTables: ['dwd_delivery_fact', 'dim_warehouse', 'dim_supplier'],
    tags: ['交付指标', '供应链绩效'],
    versions: [
      { version: 'v2.0', date: '2026-12-14', author: '顾言', change: '交付判断改为订单行级', status: 'CURRENT' },
      { version: 'v1.9', date: '2026-07-22', author: '顾言', change: '剔除客户原因改期', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dwd_delivery_fact', name: 'dwd_delivery_fact', type: 'TABLE', domain: '供应链' },
        { id: 'dim_warehouse', name: 'dim_warehouse', type: 'TABLE', domain: '供应链' }
      ],
      downstream: [
        { id: 'dash_supply', name: '供应链交付驾驶舱', type: 'DASHBOARD', domain: '供应链' }
      ]
    },
    related: ['m_order_amount']
  },
  {
    id: 'm_ar_days',
    code: 'M_FIN_005',
    name: '应收账款周转天数',
    english: 'DSO',
    domain: '财务',
    type: 'DERIVED',
    unit: '天',
    status: 'CERTIFIED',
    owner: '沈岚',
    ownerDept: '财务中心 / 资金管理',
    steward: '数据智能部 / 财务数据组',
    version: 'v1.5',
    updatedAt: '2026-12-10T11:15:00+08:00',
    freshness: 'T+1',
    qualityScore: 95.8,
    definition: '企业从确认收入到收回货款的平均天数，衡量应收账款管理效率。',
    caliber: '期末应收账款余额 / 期间营业收入 × 期间天数；合并口径，剔除内部往来。',
    formula: 'AVG(ar.balance) / SUM(revenue) * DAYS(period)',
    dimensions: ['期间', '客户', '区域', '账龄段'],
    sourceTables: ['dws_fin_ar_month', 'dwd_receipt_fact'],
    tags: ['资金效率', '风险指标'],
    versions: [
      { version: 'v1.5', date: '2026-12-10', author: '沈岚', change: '账龄段口径统一为自然日', status: 'CURRENT' },
      { version: 'v1.4', date: '2026-05-06', author: '沈岚', change: '新增客户维度', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dws_fin_ar_month', name: 'dws_fin_ar_month', type: 'TABLE', domain: '财务' },
        { id: 'dwd_receipt_fact', name: 'dwd_receipt_fact', type: 'TABLE', domain: '财务' }
      ],
      downstream: [
        { id: 'dash_profit', name: '利润与成本驾驶舱', type: 'DASHBOARD', domain: '财务' }
      ]
    },
    related: ['m_revenue']
  },
  {
    id: 'm_headcount',
    code: 'M_HCM_006',
    name: '在职人数',
    english: 'Headcount',
    domain: '人力',
    type: 'ATOMIC',
    unit: '人',
    status: 'CERTIFIED',
    owner: '许宁',
    ownerDept: '人力中心 / HRBP',
    steward: '数据智能部 / 人力数据组',
    version: 'v2.2',
    updatedAt: '2026-12-16T10:00:00+08:00',
    freshness: 'T+1',
    qualityScore: 99.4,
    definition: '统计期末与企业存在劳动关系且在职的员工人数，含试用期员工。',
    caliber: '按员工主数据状态统计，不含外包与实习；月末最后一天快照。',
    formula: 'COUNT(employee.id) WHERE employee.status = \'ACTIVE\'',
    dimensions: ['期间', '组织', '序列', '职级', '城市'],
    sourceTables: ['dim_employee', 'dwd_hr_movement'],
    tags: ['人力指标', '组织效能'],
    versions: [
      { version: 'v2.2', date: '2026-12-16', author: '许宁', change: '试用期员工纳入在职口径', status: 'CURRENT' },
      { version: 'v2.1', date: '2026-04-12', author: '许宁', change: '新增城市维度', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dim_employee', name: 'dim_employee', type: 'TABLE', domain: '人力' },
        { id: 'dwd_hr_movement', name: 'dwd_hr_movement', type: 'TABLE', domain: '人力' }
      ],
      downstream: [
        { id: 'dash_talent', name: '人力效能驾驶舱', type: 'DASHBOARD', domain: '人力' }
      ]
    },
    related: ['m_revenue']
  },
  {
    id: 'm_project_profit',
    code: 'M_PRJ_007',
    name: '项目毛利率',
    english: 'Project Gross Margin',
    domain: '项目',
    type: 'DERIVED',
    unit: '%',
    status: 'DRAFT',
    owner: '唐越',
    ownerDept: '交付中心 / PMO',
    steward: '数据智能部 / 项目数据组',
    version: 'v0.9',
    updatedAt: '2026-12-17T15:45:00+08:00',
    freshness: 'T+1',
    qualityScore: 92.1,
    definition: '单个项目在建收入与项目归集成本的差额占在建收入的比例。',
    caliber: '收入按完工百分比确认；成本包含人工、外采、差旅与分摊费用，按项目号归集。',
    formula: '(SUM(project.revenue) - SUM(project.cost)) / SUM(project.revenue) * 100',
    dimensions: ['期间', '项目', '行业', '项目经理', '区域'],
    sourceTables: ['dws_prj_profit_month', 'dwd_timesheet_fact'],
    tags: ['项目经营', '毛利率'],
    versions: [
      { version: 'v0.9', date: '2026-12-17', author: '唐越', change: '试算版本，待财务复核成本分摊', status: 'CURRENT' },
      { version: 'v0.8', date: '2026-11-20', author: '唐越', change: '补充人工成本分摊规则', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dws_prj_profit_month', name: 'dws_prj_profit_month', type: 'TABLE', domain: '项目' },
        { id: 'dwd_timesheet_fact', name: 'dwd_timesheet_fact', type: 'TABLE', domain: '项目' }
      ],
      downstream: [
        { id: 'dash_project', name: '项目经营驾驶舱', type: 'DASHBOARD', domain: '项目' }
      ]
    },
    related: ['m_gross_margin', 'm_revenue']
  },
  {
    id: 'm_customer_churn',
    code: 'M_CRM_008',
    name: '客户流失率',
    english: 'Customer Churn Rate',
    domain: '客户',
    type: 'DERIVED',
    unit: '%',
    status: 'DEPRECATED',
    owner: '林清',
    ownerDept: '客户成功中心',
    steward: '数据智能部 / 客户数据组',
    version: 'v1.2',
    updatedAt: '2026-10-08T09:20:00+08:00',
    freshness: 'T+7',
    qualityScore: 88.6,
    definition: '统计期内到期未续约客户数占到期客户数的比例。',
    caliber: '按合同到期自然月统计，不含主动终止的合作客户；已被客户留存率替代。',
    formula: 'COUNT(churn_customer) / COUNT(expiring_customer) * 100',
    dimensions: ['期间', '客户等级', '行业', '区域'],
    sourceTables: ['dws_crm_retention_month'],
    tags: ['客户留存', '已下线'],
    versions: [
      { version: 'v1.2', date: '2026-10-08', author: '林清', change: '标记下线，由客户留存率替代', status: 'CURRENT' },
      { version: 'v1.1', date: '2026-05-20', author: '林清', change: '调整到期客户识别规则', status: 'HISTORY' }
    ],
    lineage: {
      upstream: [
        { id: 'dws_crm_retention_month', name: 'dws_crm_retention_month', type: 'TABLE', domain: '客户' }
      ],
      downstream: [
        { id: 'dash_customer', name: '客户增长驾驶舱', type: 'DASHBOARD', domain: '客户' }
      ]
    },
    related: ['m_order_amount']
  }
]

function metricSummary(metric) {
  return {
    id: metric.id,
    code: metric.code,
    name: metric.name,
    english: metric.english,
    domain: metric.domain,
    type: metric.type,
    unit: metric.unit,
    status: metric.status,
    owner: metric.owner,
    ownerDept: metric.ownerDept,
    version: metric.version,
    updatedAt: metric.updatedAt,
    freshness: metric.freshness,
    qualityScore: metric.qualityScore,
    definition: metric.definition,
    tags: metric.tags
  }
}

// ---------- 数据资产 / 质量规则 / 术语 ----------

const ASSETS = [
  { id: 'a_order_fact', name: 'dwd_order_fact', label: '订单交易事实表', type: 'TABLE', domain: '交易', owner: '数据智能部 / 交易数据组', rows: 18642000, size: '42.6 GB', updatedAt: '2026-12-18T06:00:00+08:00', sensitivity: 'L3', qualityScore: 99.1, status: 'ACTIVE', description: '订单粒度事实表，覆盖下单、支付、发货、签收与退款状态。' },
  { id: 'a_customer_dim', name: 'dim_customer', label: '客户主数据维表', type: 'TABLE', domain: '客户', owner: '客户成功中心 / 客户数据组', rows: 128600, size: '1.8 GB', updatedAt: '2026-12-18T05:30:00+08:00', sensitivity: 'L3', qualityScore: 98.4, status: 'ACTIVE', description: '客户主数据，含集团客户层级、行业、区域与信用等级。' },
  { id: 'a_product_dim', name: 'dim_product', label: '产品主数据维表', type: 'TABLE', domain: '产品', owner: '产品中心 / 产品运营组', rows: 4860, size: '86 MB', updatedAt: '2026-12-17T20:00:00+08:00', sensitivity: 'L1', qualityScore: 99.6, status: 'ACTIVE', description: '产品与 SKU 主数据，含产品线、版本与标准成本。' },
  { id: 'a_profit_month', name: 'dws_fin_profit_month', label: '财务利润月汇总', type: 'TABLE', domain: '财务', owner: '财务中心 / FP&A', rows: 86400, size: '2.4 GB', updatedAt: '2026-12-18T04:00:00+08:00', sensitivity: 'L3', qualityScore: 97.2, status: 'ACTIVE', description: '按利润中心、产品线与期间汇总的收入、成本与利润。' },
  { id: 'a_delivery_fact', name: 'dwd_delivery_fact', label: '交付履约事实表', type: 'TABLE', domain: '供应链', owner: '供应链中心 / 运营分析', rows: 6420000, size: '18.2 GB', updatedAt: '2026-12-18T06:20:00+08:00', sensitivity: 'L2', qualityScore: 96.4, status: 'ACTIVE', description: '订单行级交付、签收与延期原因明细。' },
  { id: 'a_employee_dim', name: 'dim_employee', label: '员工主数据维表', type: 'TABLE', domain: '人力', owner: '人力中心 / 共享服务', rows: 12640, size: '428 MB', updatedAt: '2026-12-18T03:00:00+08:00', sensitivity: 'L4', qualityScore: 99.4, status: 'ACTIVE', description: '员工主数据，含组织、岗位、职级与在职状态，敏感级别高。' },
  { id: 'a_retention', name: 'dws_crm_retention_month', label: '客户留存月汇总', type: 'VIEW', domain: '客户', owner: '数据智能部 / 客户数据组', rows: 38400, size: '620 MB', updatedAt: '2026-12-16T22:00:00+08:00', sensitivity: 'L2', qualityScore: 91.8, status: 'DEPRECATED', description: '客户留存与流失月汇总视图，已由客户健康度模型替代。' },
  { id: 'a_order_api', name: 'api_sales_order_v2', label: '销售订单开放接口', type: 'API', domain: '交易', owner: '平台研发部 / 开放平台组', rows: null, size: '实时', updatedAt: '2026-12-18T09:00:00+08:00', sensitivity: 'L3', qualityScore: 99.8, status: 'ACTIVE', description: '面向生态伙伴的销售订单查询接口，QPS 峰值 1200。' },
  { id: 'a_budget_file', name: 'budget_2027_plan.xlsx', label: '2027 年度预算编制底稿', type: 'FILE', domain: '财务', owner: '财务中心 / 预算管理', rows: null, size: '8.6 MB', updatedAt: '2026-12-12T18:40:00+08:00', sensitivity: 'L4', qualityScore: 86.2, status: 'ACTIVE', description: '年度预算编制底稿，仅财务预算组与经管会可见。' }
]

const QUALITY_RULES = [
  { id: 'qr_001', name: '订单金额非空校验', asset: 'dwd_order_fact', dimension: '完整性', rule: 'total_amount IS NOT NULL', passRate: 99.98, threshold: 99.5, status: 'PASS', lastRunAt: '2026-12-18T06:30:00+08:00', owner: '数据智能部 / 交易数据组' },
  { id: 'qr_002', name: '客户主键唯一性', asset: 'dim_customer', dimension: '唯一性', rule: 'COUNT(DISTINCT customer_id) = COUNT(*)', passRate: 100, threshold: 100, status: 'PASS', lastRunAt: '2026-12-18T06:10:00+08:00', owner: '客户成功中心 / 客户数据组' },
  { id: 'qr_003', name: '订单状态枚举合法', asset: 'dwd_order_fact', dimension: '有效性', rule: 'status IN (\'CREATED\',\'CONFIRMED\',\'SHIPPED\',\'SIGNED\',\'REFUNDED\')', passRate: 99.72, threshold: 99.5, status: 'PASS', lastRunAt: '2026-12-18T06:30:00+08:00', owner: '数据智能部 / 交易数据组' },
  { id: 'qr_004', name: '交付及时性时效校验', asset: 'dwd_delivery_fact', dimension: '及时性', rule: 'signed_at >= shipped_at', passRate: 97.4, threshold: 99, status: 'WARN', lastRunAt: '2026-12-18T06:40:00+08:00', owner: '供应链中心 / 运营分析' },
  { id: 'qr_005', name: '员工在职状态完整性', asset: 'dim_employee', dimension: '完整性', rule: 'status IS NOT NULL AND org_id IS NOT NULL', passRate: 99.96, threshold: 99.9, status: 'PASS', lastRunAt: '2026-12-18T03:20:00+08:00', owner: '人力中心 / 共享服务' },
  { id: 'qr_006', name: '利润月汇总勾稽校验', asset: 'dws_fin_profit_month', dimension: '一致性', rule: 'ABS(revenue - cost - profit) < 0.01', passRate: 95.2, threshold: 99, status: 'FAIL', lastRunAt: '2026-12-18T04:20:00+08:00', owner: '财务中心 / FP&A' },
  { id: 'qr_007', name: '客户留存视图新鲜度', asset: 'dws_crm_retention_month', dimension: '及时性', rule: 'DATEDIFF(NOW(), updated_at) <= 1', passRate: 88.6, threshold: 95, status: 'FAIL', lastRunAt: '2026-12-16T22:10:00+08:00', owner: '数据智能部 / 客户数据组' }
]

const GLOSSARY = [
  { id: 'g_001', term: '营业收入', english: 'Operating Revenue', domain: '财务', definition: '企业正常经营活动中形成的经济利益总流入，按收入准则确认。', synonyms: ['营收', '收入'], owner: '周衡', relatedMetrics: ['m_revenue'], status: 'PUBLISHED', updatedAt: '2026-12-15T14:20:00+08:00' },
  { id: 'g_002', term: '毛利额', english: 'Gross Profit', domain: '财务', definition: '营业收入扣除营业成本后的余额，反映产品与服务的直接盈利水平。', synonyms: ['毛利'], owner: '沈岚', relatedMetrics: ['m_gross_margin'], status: 'PUBLISHED', updatedAt: '2026-12-12T10:05:00+08:00' },
  { id: 'g_003', term: '商机', english: 'Sales Opportunity', domain: '客户', definition: '具备明确客户需求、预算与决策链，且已进入销售流程的潜在交易。', synonyms: ['销售机会', 'Pipeline'], owner: '林清', relatedMetrics: ['m_order_amount'], status: 'PUBLISHED', updatedAt: '2026-11-28T09:30:00+08:00' },
  { id: 'g_004', term: '准时交付率', english: 'OTD', domain: '供应链', definition: '在承诺交期内完成签收的订单数占应交付订单数的比例。', synonyms: ['OTD', '按时交付率'], owner: '顾言', relatedMetrics: ['m_delivery_ontime'], status: 'PUBLISHED', updatedAt: '2026-12-14T16:30:00+08:00' },
  { id: 'g_005', term: '应收账款周转天数', english: 'DSO', domain: '财务', definition: '从确认收入到收回货款的平均天数，衡量资金回笼效率。', synonyms: ['DSO', '账期天数'], owner: '沈岚', relatedMetrics: ['m_ar_days'], status: 'PUBLISHED', updatedAt: '2026-12-10T11:15:00+08:00' },
  { id: 'g_006', term: '编制使用率', english: 'Headcount Utilization', domain: '人力', definition: '在职人数占组织核定编制数的比例。', synonyms: ['满编率'], owner: '许宁', relatedMetrics: ['m_headcount'], status: 'PUBLISHED', updatedAt: '2026-12-16T10:00:00+08:00' },
  { id: 'g_007', term: '完工百分比', english: 'Percentage of Completion', domain: '项目', definition: '按项目已发生成本占预计总成本的比例确认项目收入与毛利。', synonyms: ['POC'], owner: '唐越', relatedMetrics: ['m_project_profit'], status: 'DRAFT', updatedAt: '2026-12-17T15:45:00+08:00' },
  { id: 'g_008', term: '客户健康度', english: 'Customer Health Score', domain: '客户', definition: '综合产品使用、服务工单、满意度与续约意向形成的客户状态评分。', synonyms: ['健康分'], owner: '林清', relatedMetrics: ['m_customer_churn'], status: 'PUBLISHED', updatedAt: '2026-12-08T13:20:00+08:00' }
]

const REPORTS = [
  {
    id: 'rep_monthly_revenue',
    name: '月度收入区域分析',
    description: '按区域与月份汇总订单金额与毛利，用于月度经营例会。',
    datasetId: 'ds_order',
    datasetName: '销售订单明细',
    owner: '周衡',
    updatedAt: '2026-12-16T18:20:00+08:00',
    query: {
      dimensions: ['region', 'month'],
      measures: ['amount', 'profit'],
      filters: [{ field: 'month', operator: 'GTE', value: '2026-10' }],
      sorts: [{ field: 'amount', direction: 'desc' }],
      limit: 50
    },
    subscriptions: [
      { id: 'sub_001', frequency: 'MONTHLY', time: '09:00', recipients: '经管会 / 财务BP', format: 'XLSX', status: 'ACTIVE', createdAt: '2026-11-02T09:30:00+08:00' }
    ]
  },
  {
    id: 'rep_order_detail',
    name: '订单明细分析报表',
    description: '按产品线与渠道拆解订单金额、成本与毛利，支持区域筛选。',
    datasetId: 'ds_order',
    datasetName: '销售订单明细',
    owner: '陈涛',
    updatedAt: '2026-12-15T11:05:00+08:00',
    query: {
      dimensions: ['product', 'channel'],
      measures: ['amount', 'cost', 'profit'],
      filters: [],
      sorts: [{ field: 'profit', direction: 'desc' }],
      limit: 100
    },
    subscriptions: []
  },
  {
    id: 'rep_pipeline_health',
    name: '商机漏斗健康度',
    description: '按行业与阶段查看商机金额与数量，识别漏斗转化瓶颈。',
    datasetId: 'ds_opportunity',
    datasetName: '商机与漏斗明细',
    owner: '林清',
    updatedAt: '2026-12-14T16:40:00+08:00',
    query: {
      dimensions: ['industry', 'stage'],
      measures: ['amount', 'count'],
      filters: [],
      sorts: [{ field: 'amount', direction: 'desc' }],
      limit: 50
    },
    subscriptions: [
      { id: 'sub_002', frequency: 'WEEKLY', time: '08:30', recipients: '销售管理部', format: 'PDF', status: 'ACTIVE', createdAt: '2026-12-01T08:00:00+08:00' }
    ]
  }
]

export function createSeed() {
  return {
    dashboards: JSON.parse(JSON.stringify(DASHBOARD_SEEDS)),
    datasets: JSON.parse(JSON.stringify(DATASETS)),
    metrics: JSON.parse(JSON.stringify(METRICS)),
    assets: JSON.parse(JSON.stringify(ASSETS)),
    qualityRules: JSON.parse(JSON.stringify(QUALITY_RULES)),
    glossary: JSON.parse(JSON.stringify(GLOSSARY)),
    reports: JSON.parse(JSON.stringify(REPORTS)),
    meta: {
      periods: PERIODS,
      orgs: ORGS,
      regions: REGIONS,
      now: nowIso,
      defaultFilters: { period: PERIODS[0], org: ORGS[0], region: REGIONS[0] }
    }
  }
}

export {
  DASHBOARD_SEEDS,
  DATASETS,
  METRICS,
  ASSETS,
  QUALITY_RULES,
  GLOSSARY,
  REPORTS,
  buildOpportunityRows,
  buildOrderRows,
  datasetSummary,
  dashboardSummary,
  metricSummary
}
