// 集团合并演示数据与本地传输层：与 /api/fin/consolidation/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + consolidation/backend.js 适配
// 说明：fin.yaml 尚未收录合并端点，这里按 /api/fin/** 资源风格约定设计，后端契约补齐后收敛。

const PREFIX = '/api/fin/consolidation'
const AS_OF_DATE = '2026-12-18'
const CURRENT_PERIOD = '2026-12'
const DEFAULT_ACTOR = '林清'

const round2 = value => Math.round((Number(value) || 0) * 100) / 100

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function line(label, amount, elimination, level = 1) {
  return {
    label,
    amount: round2(amount),
    elimination: round2(elimination),
    net: round2(amount - elimination),
    level
  }
}

function buildStatements(period) {
  const balanceAssets = [
    line('货币资金', 128600000, 0),
    line('应收账款', 86400000, 12860000),
    line('存货', 64200000, 480000),
    line('其他应收款', 28600000, 2000000),
    line('长期股权投资', 52400000, 48000000),
    line('固定资产', 96800000, 320000)
  ]
  const balanceLiabilities = [
    line('应付账款', 72400000, 12860000),
    line('其他应付款', 18600000, 2000000),
    line('短期借款', 36000000, 18000000)
  ]
  const balanceEquity = [
    line('实收资本', 120000000, 48000000),
    line('少数股东权益', 8600000, 0),
    line('未分配利润', 218600000, 0)
  ]
  const sum = rows => round2(rows.reduce((total, row) => total + row.net, 0))
  const sumAmount = rows => round2(rows.reduce((total, row) => total + row.amount, 0))
  const sumElim = rows => round2(rows.reduce((total, row) => total + row.elimination, 0))
  const assetTotal = sum(balanceAssets)
  const liabEquityRows = [...balanceLiabilities, ...balanceEquity]
  const liabEquityTotal = sum(liabEquityRows)
  const balanceSheet = {
    key: 'balance-sheet',
    label: '合并资产负债表',
    unit: '元',
    rows: [
      { label: '资产', amount: 0, elimination: 0, net: 0, level: 0, group: true },
      ...balanceAssets,
      { label: '资产总计', amount: sumAmount(balanceAssets), elimination: sumElim(balanceAssets), net: assetTotal, level: 0, total: true },
      { label: '负债', amount: 0, elimination: 0, net: 0, level: 0, group: true },
      ...balanceLiabilities,
      { label: '负债合计', amount: sumAmount(balanceLiabilities), elimination: sumElim(balanceLiabilities), net: sum(balanceLiabilities), level: 0, total: true },
      { label: '所有者权益', amount: 0, elimination: 0, net: 0, level: 0, group: true },
      ...balanceEquity,
      { label: '所有者权益合计', amount: sumAmount(balanceEquity), elimination: sumElim(balanceEquity), net: sum(balanceEquity), level: 0, total: true },
      { label: '负债和所有者权益总计', amount: sumAmount(liabEquityRows), elimination: sumElim(liabEquityRows), net: liabEquityTotal, level: 0, total: true }
    ],
    check: { balanced: assetTotal === liabEquityTotal, difference: round2(assetTotal - liabEquityTotal) }
  }

  const incomeRows = [
    line('营业收入', 386000000, 16060000),
    line('营业成本', 268000000, 15580000),
    line('税金及附加', 6800000, 0),
    line('销售费用', 24600000, 0),
    line('管理费用', 32400000, 0),
    line('研发费用', 28600000, 0),
    line('财务费用', 8200000, 0),
    line('其他收益', 2600000, 0),
    line('投资收益', 1800000, 0)
  ]
  const netIncome = round2(
    (386000000 - 16060000) - (268000000 - 15580000) - 6800000 - 24600000 - 32400000
    - 28600000 - 8200000 + 2600000 + 1800000
  )
  const incomeTax = 5450000
  const netProfit = round2(netIncome - incomeTax)
  const operatingProfit = round2(netIncome - 2600000 - 1800000)
  const incomeStatement = {
    key: 'income-statement',
    label: '合并利润表',
    unit: '元',
    rows: [
      ...incomeRows,
      { label: '营业利润', amount: 0, elimination: 0, net: operatingProfit, level: 0, total: true },
      { label: '利润总额', amount: 0, elimination: 0, net: netIncome, level: 0, total: true },
      line('所得税费用', incomeTax, 0),
      { label: '净利润', amount: 0, elimination: 0, net: netProfit, level: 0, total: true },
      { label: '其中：归属于母公司股东的净利润', amount: 0, elimination: 0, net: round2(netProfit - 960000), level: 1 },
      { label: '少数股东损益', amount: 0, elimination: 0, net: 960000, level: 1 }
    ],
    check: { balanced: true, difference: 0 }
  }

  const cashFlow = {
    key: 'cash-flow',
    label: '合并现金流量表',
    unit: '元',
    rows: [
      line('经营活动现金流入', 402000000, 8600000),
      line('经营活动现金流出', 366200000, 8600000),
      { label: '经营活动产生的现金流量净额', amount: 0, elimination: 0, net: 35800000, level: 0, total: true },
      line('投资活动现金流入', 6800000, 0),
      line('投资活动现金流出', 38400000, 0),
      { label: '投资活动产生的现金流量净额', amount: 0, elimination: 0, net: -31600000, level: 0, total: true },
      line('筹资活动现金流入', 42000000, 0),
      line('筹资活动现金流出', 26800000, 0),
      { label: '筹资活动产生的现金流量净额', amount: 0, elimination: 0, net: 15200000, level: 0, total: true },
      { label: '现金及现金等价物净增加额', amount: 0, elimination: 0, net: 19400000, level: 0, total: true },
      { label: '期初现金及现金等价物余额', amount: 0, elimination: 0, net: 109200000, level: 1 },
      { label: '期末现金及现金等价物余额', amount: 0, elimination: 0, net: 128600000, level: 0, total: true }
    ],
    check: { balanced: true, difference: 0 }
  }

  return { period, statements: [balanceSheet, incomeStatement, cashFlow], asOfDate: AS_OF_DATE }
}

function createSeed() {
  const entities = [
    {
      id: 'ent_01',
      name: '上海丰麟数字科技股份有限公司',
      shortName: '集团本部',
      code: 'FL-GROUP',
      parentId: null,
      level: 0,
      directHolding: 1,
      indirectHolding: 0,
      ownership: 1,
      method: 'FULL',
      currency: 'CNY',
      status: 'ACTIVE',
      minority: 0,
      registeredCapital: 120000000
    },
    {
      id: 'ent_02',
      name: '丰麟华东制造有限公司',
      shortName: '华东制造',
      code: 'FL-EAST',
      parentId: 'ent_01',
      level: 1,
      directHolding: 1,
      indirectHolding: 0,
      ownership: 1,
      method: 'FULL',
      currency: 'CNY',
      status: 'ACTIVE',
      minority: 0,
      registeredCapital: 48000000
    },
    {
      id: 'ent_03',
      name: '丰麟华南销售有限公司',
      shortName: '华南销售',
      code: 'FL-SOUTH',
      parentId: 'ent_01',
      level: 1,
      directHolding: 1,
      indirectHolding: 0,
      ownership: 1,
      method: 'FULL',
      currency: 'CNY',
      status: 'ACTIVE',
      minority: 0,
      registeredCapital: 20000000
    },
    {
      id: 'ent_04',
      name: '丰麟数字科技（苏州）有限公司',
      shortName: '数字科技',
      code: 'FL-SUZHOU',
      parentId: 'ent_02',
      level: 2,
      directHolding: 0.8,
      indirectHolding: 0,
      ownership: 0.8,
      method: 'FULL',
      currency: 'CNY',
      status: 'ACTIVE',
      minority: 0.2,
      registeredCapital: 30000000
    },
    {
      id: 'ent_05',
      name: 'Fenglin Cloud (HK) Limited',
      shortName: '香港子公司',
      code: 'FL-HK',
      parentId: 'ent_01',
      level: 1,
      directHolding: 1,
      indirectHolding: 0,
      ownership: 1,
      method: 'FULL',
      currency: 'USD',
      status: 'ACTIVE',
      minority: 0,
      registeredCapital: 5000000
    },
    {
      id: 'ent_06',
      name: '丰麟云智（北京）信息技术有限公司',
      shortName: '云智北京',
      code: 'FL-BJ',
      parentId: 'ent_01',
      level: 1,
      directHolding: 0.45,
      indirectHolding: 0,
      ownership: 0.45,
      method: 'EQUITY',
      currency: 'CNY',
      status: 'ACTIVE',
      minority: 0.55,
      registeredCapital: 15000000
    },
    {
      id: 'ent_07',
      name: '上海丰麟物业管理有限公司',
      shortName: '丰麟物业',
      code: 'FL-PROPERTY',
      parentId: 'ent_01',
      level: 1,
      directHolding: 0.3,
      indirectHolding: 0,
      ownership: 0.3,
      method: 'EQUITY',
      currency: 'CNY',
      status: 'ACTIVE',
      minority: 0.7,
      registeredCapital: 10000000
    },
    {
      id: 'ent_08',
      name: '丰麟产业投资基金合伙企业',
      shortName: '产业基金',
      code: 'FL-FUND',
      parentId: 'ent_01',
      level: 1,
      directHolding: 0.15,
      indirectHolding: 0,
      ownership: 0.15,
      method: 'COST',
      currency: 'CNY',
      status: 'PENDING',
      minority: 0.85,
      registeredCapital: 200000000
    }
  ]

  const intercompany = [
    {
      id: 'ic_001',
      no: 'IC-2026-12-001',
      period: '2026-12',
      seller: '华东制造',
      buyer: '集团本部',
      type: 'SALE',
      amount: 12860000,
      matchedAmount: 12860000,
      currency: 'CNY',
      status: 'MATCHED',
      invoiceNo: 'INV-2026-12-3312',
      matchedAt: '2026-12-16 10:20',
      memo: '设备结构件内部销售'
    },
    {
      id: 'ic_002',
      no: 'IC-2026-12-002',
      period: '2026-12',
      seller: '集团本部',
      buyer: '华南销售',
      type: 'SERVICE',
      amount: 3200000,
      matchedAmount: 3200000,
      currency: 'CNY',
      status: 'MATCHED',
      invoiceNo: 'INV-2026-12-3320',
      matchedAt: '2026-12-15 15:40',
      memo: '平台使用与运维服务'
    },
    {
      id: 'ic_003',
      no: 'IC-2026-12-003',
      period: '2026-12',
      seller: '华东制造',
      buyer: '香港子公司',
      type: 'SALE',
      amount: 6480000,
      matchedAmount: 6480000,
      currency: 'CNY',
      status: 'MATCHED',
      invoiceNo: 'INV-2026-12-3331',
      matchedAt: '2026-12-14 09:30',
      memo: '智能制造设备出口'
    },
    {
      id: 'ic_004',
      no: 'IC-2026-12-004',
      period: '2026-12',
      seller: '集团本部',
      buyer: '华东制造',
      type: 'LOAN',
      amount: 20000000,
      matchedAmount: 18000000,
      currency: 'CNY',
      status: 'DIFF',
      invoiceNo: 'LOAN-2026-0188',
      matchedAt: '2026-12-17 11:00',
      memo: '内部借款本金，华东制造账面少记 200 万'
    },
    {
      id: 'ic_005',
      no: 'IC-2026-12-005',
      period: '2026-12',
      seller: '数字科技',
      buyer: '集团本部',
      type: 'SERVICE',
      amount: 2860000,
      matchedAmount: 0,
      currency: 'CNY',
      status: 'UNMATCHED',
      invoiceNo: '',
      matchedAt: '',
      memo: '技术开发服务，待对方确认'
    },
    {
      id: 'ic_006',
      no: 'IC-2026-12-006',
      period: '2026-12',
      seller: '集团本部',
      buyer: '华南销售',
      type: 'ASSET',
      amount: 1200000,
      matchedAmount: 1200000,
      currency: 'CNY',
      status: 'MATCHED',
      invoiceNo: 'ASSET-2026-0021',
      matchedAt: '2026-12-12 16:20',
      memo: '办公设备内部调拨'
    },
    {
      id: 'ic_007',
      no: 'IC-2026-12-007',
      period: '2026-12',
      seller: '华南销售',
      buyer: '华东制造',
      type: 'SALE',
      amount: 860000,
      matchedAmount: 820000,
      currency: 'CNY',
      status: 'DIFF',
      invoiceNo: 'INV-2026-12-3350',
      matchedAt: '2026-12-17 10:10',
      memo: '商品内部销售，运费 4 万归属差异'
    },
    {
      id: 'ic_008',
      no: 'IC-2026-12-008',
      period: '2026-12',
      seller: '香港子公司',
      buyer: '集团本部',
      type: 'SERVICE',
      amount: 480000,
      matchedAmount: 0,
      currency: 'CNY',
      status: 'UNMATCHED',
      invoiceNo: '',
      matchedAt: '',
      memo: '跨境技术服务费，待汇率折算确认'
    }
  ].map(item => ({
    ...item,
    difference: round2(item.amount - item.matchedAmount)
  }))

  const eliminations = [
    {
      id: 'el_001',
      no: 'EL-2026-12-001',
      period: '2026-12',
      type: 'INTERCOMPANY_AR_AP',
      debitAccount: '应付账款',
      creditAccount: '应收账款',
      amount: 12860000,
      entity: '华东制造 / 集团本部',
      status: 'POSTED',
      auto: true,
      createdBy: '系统自动',
      createdAt: '2026-12-17 02:00',
      postedAt: '2026-12-17 09:10',
      memo: '内部购销往来抵销'
    },
    {
      id: 'el_002',
      no: 'EL-2026-12-002',
      period: '2026-12',
      type: 'REVENUE_COST',
      debitAccount: '营业收入',
      creditAccount: '营业成本',
      amount: 16060000,
      entity: '集团合并',
      status: 'POSTED',
      auto: true,
      createdBy: '系统自动',
      createdAt: '2026-12-17 02:00',
      postedAt: '2026-12-17 09:11',
      memo: '内部收入与成本抵销'
    },
    {
      id: 'el_003',
      no: 'EL-2026-12-003',
      period: '2026-12',
      type: 'INVESTMENT_EQUITY',
      debitAccount: '实收资本',
      creditAccount: '长期股权投资',
      amount: 48000000,
      entity: '华东制造 / 华南销售',
      status: 'POSTED',
      auto: true,
      createdBy: '系统自动',
      createdAt: '2026-12-17 02:00',
      postedAt: '2026-12-17 09:12',
      memo: '长期股权投资与子公司权益抵销'
    },
    {
      id: 'el_004',
      no: 'EL-2026-12-004',
      period: '2026-12',
      type: 'UNREALIZED_PROFIT',
      debitAccount: '营业成本',
      creditAccount: '存货',
      amount: 480000,
      entity: '华东制造 / 集团本部',
      status: 'DRAFT',
      auto: false,
      createdBy: '林清',
      createdAt: '2026-12-18 09:40',
      postedAt: '',
      memo: '期末存货中未实现内部损益抵销'
    },
    {
      id: 'el_005',
      no: 'EL-2026-12-005',
      period: '2026-12',
      type: 'INTERCOMPANY_AR_AP',
      debitAccount: '其他应付款',
      creditAccount: '其他应收款',
      amount: 2000000,
      entity: '集团本部 / 华东制造',
      status: 'DRAFT',
      auto: false,
      createdBy: '林清',
      createdAt: '2026-12-18 10:10',
      postedAt: '',
      memo: '内部借款差异待补充对账后抵销'
    },
    {
      id: 'el_006',
      no: 'EL-2026-12-006',
      period: '2026-12',
      type: 'INTERCOMPANY_AR_AP',
      debitAccount: '短期借款',
      creditAccount: '其他应收款',
      amount: 18000000,
      entity: '集团本部 / 华东制造',
      status: 'POSTED',
      auto: true,
      createdBy: '系统自动',
      createdAt: '2026-12-17 02:00',
      postedAt: '2026-12-17 09:13',
      memo: '内部借贷本金抵销'
    },
    {
      id: 'el_007',
      no: 'EL-2026-12-007',
      period: '2026-12',
      type: 'UNREALIZED_PROFIT',
      debitAccount: '资产处置收益',
      creditAccount: '固定资产',
      amount: 320000,
      entity: '集团本部 / 华南销售',
      status: 'REVERSED',
      auto: false,
      createdBy: '赵敏',
      createdAt: '2026-12-10 14:20',
      postedAt: '2026-12-10 16:00',
      memo: '资产内部调拨损益，因调拨取消已冲销'
    },
    {
      id: 'el_008',
      no: 'EL-2026-12-008',
      period: '2026-12',
      type: 'INVESTMENT_EQUITY',
      debitAccount: '少数股东损益',
      creditAccount: '少数股东权益',
      amount: 960000,
      entity: '数字科技',
      status: 'DRAFT',
      auto: false,
      createdBy: '赵敏',
      createdAt: '2026-12-18 11:20',
      postedAt: '',
      memo: '少数股东损益与权益确认'
    }
  ]

  const disclosureItems = [
    { id: 'dc_01', metric: '营业收入', cas: 369940000, ifrs: 371200000, mgmt: 369940000, note: 'IFRS 口径将代收代付纳入总额法' },
    { id: 'dc_02', metric: '净利润', cas: 15870000, ifrs: 16240000, mgmt: 17100000, note: '管理口径剔除股权激励摊销 63 万' },
    { id: 'dc_03', metric: '资产总额', cas: 393340000, ifrs: 401860000, mgmt: 393340000, note: 'IFRS 口径确认使用权资产' },
    { id: 'dc_04', metric: '负债总额', cas: 94140000, ifrs: 96200000, mgmt: 94140000, note: 'IFRS 口径确认租赁负债' },
    { id: 'dc_05', metric: '所有者权益', cas: 299200000, ifrs: 305660000, mgmt: 299200000, note: '准则差异调整留存收益' },
    { id: 'dc_06', metric: '少数股东权益', cas: 8600000, ifrs: 8600000, mgmt: 8600000, note: '无口径差异' },
    { id: 'dc_07', metric: '研发费用', cas: 28600000, ifrs: 28600000, mgmt: 31200000, note: '管理口径含资本化研发投入' }
  ]

  const segments = [
    { id: 'sg_01', name: '数字科技', revenue: 186400000, profit: 12860000, assets: 168200000, share: 0.5 },
    { id: 'sg_02', name: '智能制造', revenue: 108600000, profit: 4860000, assets: 142800000, share: 0.29 },
    { id: 'sg_03', name: '销售与服务', revenue: 52400000, profit: 2180000, assets: 48600000, share: 0.14 },
    { id: 'sg_04', name: '海外业务', revenue: 18600000, profit: 1260000, assets: 33600000, share: 0.07 }
  ]

  return {
    asOfDate: AS_OF_DATE,
    currentPeriod: CURRENT_PERIOD,
    periods: ['2026-10', '2026-11', '2026-12'],
    group: {
      id: 'grp_01',
      name: '丰麟云创科技有限公司',
      code: 'FL-CLOUD-GROUP',
      reportingCurrency: 'CNY',
      consolidationLevel: 3,
      auditor: '立信会计师事务所',
      period: CURRENT_PERIOD
    },
    entities,
    intercompany,
    eliminations,
    disclosureItems,
    segments
  }
}

export function createConsolidationMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 90
  const state = clone(seed)
  const asOfDate = state.asOfDate || AS_OF_DATE

  function structure() {
    const consolidated = state.entities.filter(item => item.method === 'FULL')
    return {
      asOfDate,
      period: state.currentPeriod,
      group: state.group,
      entities: state.entities,
      summary: {
        total: state.entities.length,
        consolidated: consolidated.length,
        equityMethod: state.entities.filter(item => item.method === 'EQUITY').length,
        costMethod: state.entities.filter(item => item.method === 'COST').length,
        minority: round2(state.entities.reduce((sum, item) => sum + (item.minority || 0), 0)),
        registeredCapital: round2(state.entities.reduce((sum, item) => sum + item.registeredCapital, 0))
      }
    }
  }

  function listIntercompany(query) {
    let items = state.intercompany.slice()
    if (query.period) {
      items = items.filter(item => item.period === query.period)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    return {
      items,
      total: items.length,
      summary: {
        total: state.intercompany.length,
        matched: state.intercompany.filter(item => item.status === 'MATCHED').length,
        diff: state.intercompany.filter(item => item.status === 'DIFF').length,
        unmatched: state.intercompany.filter(item => item.status === 'UNMATCHED').length,
        amount: round2(items.reduce((sum, item) => sum + item.amount, 0)),
        difference: round2(items.reduce((sum, item) => sum + item.difference, 0))
      }
    }
  }

  function listEliminations(query) {
    let items = state.eliminations.slice()
    if (query.period) {
      items = items.filter(item => item.period === query.period)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    return {
      items,
      total: items.length,
      summary: {
        draft: state.eliminations.filter(item => item.status === 'DRAFT').length,
        posted: state.eliminations.filter(item => item.status === 'POSTED').length,
        reversed: state.eliminations.filter(item => item.status === 'REVERSED').length,
        amount: round2(items.filter(item => item.status !== 'REVERSED')
          .reduce((sum, item) => sum + item.amount, 0))
      }
    }
  }

  async function route(path, { method, body }) {
    const { pathname, query } = splitPath(path)

    if (method === 'GET' && pathname === `${PREFIX}/structure`) {
      return structure()
    }
    if (method === 'GET' && pathname === `${PREFIX}/intercompany`) {
      return listIntercompany(query)
    }
    const matchAction = pathname.match(new RegExp(`^${PREFIX}/intercompany/([^/]+)/match$`))
    if (method === 'POST' && matchAction) {
      const record = state.intercompany.find(item => item.id === matchAction[1])
      if (!record) {
        throw fail(404, 'CONSOL_INTERCOMPANY_NOT_FOUND', '内部交易不存在')
      }
      if (record.status === 'MATCHED') {
        throw fail(409, 'CONSOL_INTERCOMPANY_STATE', '该笔内部交易已对平，无需重复对账')
      }
      const matchedAmount = body?.matchedAmount === undefined || body?.matchedAmount === null
        ? record.amount
        : round2(body.matchedAmount)
      record.matchedAmount = matchedAmount
      record.difference = round2(record.amount - matchedAmount)
      record.status = record.difference === 0 ? 'MATCHED' : 'DIFF'
      record.matchedAt = `${asOfDate} 15:00`
      record.memo = body?.comment ? `${record.memo} · ${body.comment}` : record.memo
      return record
    }
    if (method === 'GET' && pathname === `${PREFIX}/eliminations`) {
      return listEliminations(query)
    }
    if (method === 'POST' && pathname === `${PREFIX}/eliminations`) {
      if (!body?.type || !(Number(body?.amount) > 0)) {
        throw fail(400, 'CONSOL_ELIMINATION_INVALID', '请填写抵消类型与大于 0 的抵消金额')
      }
      const seq = state.eliminations.length + 1
      const created = {
        id: `el_${String(100 + seq)}`,
        no: `EL-2026-12-${String(seq).padStart(3, '0')}`,
        period: body.period || state.currentPeriod,
        type: body.type,
        debitAccount: body.debitAccount || '内部往来',
        creditAccount: body.creditAccount || '内部往来',
        amount: round2(body.amount),
        entity: body.entity || '集团合并',
        status: 'DRAFT',
        auto: false,
        createdBy: body.actor || DEFAULT_ACTOR,
        createdAt: `${asOfDate} 16:00`,
        postedAt: '',
        memo: body.memo || ''
      }
      state.eliminations.unshift(created)
      return created
    }
    const postAction = pathname.match(new RegExp(`^${PREFIX}/eliminations/([^/]+)/post$`))
    if (method === 'POST' && postAction) {
      const record = state.eliminations.find(item => item.id === postAction[1])
      if (!record) {
        throw fail(404, 'CONSOL_ELIMINATION_NOT_FOUND', '抵消分录不存在')
      }
      if (record.status !== 'DRAFT') {
        throw fail(409, 'CONSOL_ELIMINATION_STATE', '仅草稿状态的抵消分录可过账')
      }
      if (record.createdBy === (body?.actor || DEFAULT_ACTOR)) {
        throw fail(403, 'CONSOL_APPROVAL_SEPARATION', '审批分离：编制人不可过账本人抵消分录')
      }
      record.status = 'POSTED'
      record.postedAt = `${asOfDate} 17:00`
      record.postedBy = body?.actor || DEFAULT_ACTOR
      return record
    }
    if (method === 'GET' && pathname === `${PREFIX}/statements`) {
      const statements = buildStatements(query.period || state.currentPeriod)
      return {
        ...statements,
        standard: query.standard || 'CAS',
        standards: ['CAS', 'IFRS', 'MGMT']
      }
    }
    if (method === 'GET' && pathname === `${PREFIX}/disclosure`) {
      const period = query.period || state.currentPeriod
      const scope = query.scope && ['CAS', 'IFRS', 'MGMT'].includes(query.scope) ? query.scope : 'CAS'
      return {
        period,
        scope,
        asOfDate,
        items: state.disclosureItems,
        segments: state.segments,
        summary: {
          revenue: state.disclosureItems[0].cas,
          netProfit: state.disclosureItems[1].cas,
          assets: state.disclosureItems[2].cas,
          segments: state.segments.length
        }
      }
    }
    throw fail(404, 'CONSOL_NOT_FOUND', `未实现的合并接口：${method} ${pathname}`)
  }

  return {
    handles: path => splitPath(path).pathname.startsWith(PREFIX),
    async handle(path, { method = 'GET', body = {}, actor = DEFAULT_ACTOR } = {}) {
      await new Promise(resolve => setTimeout(resolve, latency))
      const resolvedActor = body?.actor || actor || DEFAULT_ACTOR
      return route(path, { method, body: { ...body, actor: resolvedActor }, actor: resolvedActor })
    },
    seed: state
  }
}

export { createSeed as createConsolidationSeed, CURRENT_PERIOD as CONSOLIDATION_CURRENT_PERIOD }
