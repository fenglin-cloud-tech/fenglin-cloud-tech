// 资金与银企演示数据与本地传输层：与 /api/fin/treasury/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + treasury/backend.js 适配
// 说明：fin.yaml 尚未收录资金端点，这里按 /api/fin/** 资源风格约定设计，后端契约补齐后收敛。

const PREFIX = '/api/fin/treasury'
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

function createSeed() {
  const accounts = [
    {
      id: 'acc_001',
      no: 'ACC-001',
      name: '上海丰麟数字科技股份有限公司',
      bank: '中国工商银行',
      branch: '上海分行营业部',
      accountNo: '1001 **** **** 8821',
      type: 'BASIC',
      currency: 'CNY',
      balance: 18620450.3,
      available: 18220450.3,
      frozen: 400000,
      status: 'ACTIVE',
      isMain: true,
      entity: '集团本部',
      openedAt: '2018-03-12',
      lastSyncAt: '2026-12-18 08:05'
    },
    {
      id: 'acc_002',
      no: 'ACC-002',
      name: '上海丰麟数字科技股份有限公司',
      bank: '中国建设银行',
      branch: '上海浦东分行',
      accountNo: '3105 **** **** 3102',
      type: 'GENERAL',
      currency: 'CNY',
      balance: 8240180,
      available: 8240180,
      frozen: 0,
      status: 'ACTIVE',
      isMain: false,
      entity: '集团本部',
      openedAt: '2019-07-01',
      lastSyncAt: '2026-12-18 08:05'
    },
    {
      id: 'acc_003',
      no: 'ACC-003',
      name: '上海丰麟数字科技股份有限公司',
      bank: '招商银行',
      branch: '上海分行陆家嘴支行',
      accountNo: '1219 **** **** 6745',
      type: 'GENERAL',
      currency: 'CNY',
      balance: 5120880.5,
      available: 4820880.5,
      frozen: 300000,
      status: 'ACTIVE',
      isMain: false,
      entity: '集团本部',
      openedAt: '2020-05-18',
      lastSyncAt: '2026-12-18 08:05'
    },
    {
      id: 'acc_004',
      no: 'ACC-004',
      name: '上海丰麟数字科技股份有限公司（工资专户）',
      bank: '中国银行',
      branch: '上海分行张江支行',
      accountNo: '4380 **** **** 9902',
      type: 'SPECIAL',
      currency: 'CNY',
      balance: 2860000,
      available: 2860000,
      frozen: 0,
      status: 'ACTIVE',
      isMain: false,
      entity: '集团本部',
      openedAt: '2021-02-20',
      lastSyncAt: '2026-12-18 08:05'
    },
    {
      id: 'acc_005',
      no: 'ACC-005',
      name: '丰麟华东制造有限公司',
      bank: '上海浦东发展银行',
      branch: '杭州分行',
      accountNo: '9801 **** **** 4410',
      type: 'GENERAL',
      currency: 'CNY',
      balance: 3480200,
      available: 3480200,
      frozen: 0,
      status: 'ACTIVE',
      isMain: false,
      entity: '华东制造',
      openedAt: '2019-11-05',
      lastSyncAt: '2026-12-18 08:05'
    },
    {
      id: 'acc_006',
      no: 'ACC-006',
      name: '丰麟华东制造有限公司',
      bank: '中国工商银行',
      branch: '苏州分行工业园区支行',
      accountNo: '1102 **** **** 7731',
      type: 'GENERAL',
      currency: 'CNY',
      balance: 1920600,
      available: 1920600,
      frozen: 0,
      status: 'FROZEN',
      isMain: false,
      entity: '华东制造',
      openedAt: '2020-09-14',
      lastSyncAt: '2026-12-17 18:40'
    },
    {
      id: 'acc_007',
      no: 'ACC-007',
      name: 'Fenglin Cloud (HK) Limited',
      bank: '花旗银行',
      branch: '香港分行',
      accountNo: '0063 **** **** 1188',
      type: 'GENERAL',
      currency: 'USD',
      balance: 860000,
      available: 860000,
      frozen: 0,
      status: 'ACTIVE',
      isMain: false,
      entity: '香港子公司',
      openedAt: '2022-04-08',
      lastSyncAt: '2026-12-18 07:30'
    },
    {
      id: 'acc_008',
      no: 'ACC-008',
      name: '丰麟华南销售有限公司',
      bank: '中国农业银行',
      branch: '广州分行天河支行',
      accountNo: '4400 **** **** 2056',
      type: 'TEMP',
      currency: 'CNY',
      balance: 0,
      available: 0,
      frozen: 0,
      status: 'CLOSED',
      isMain: false,
      entity: '华南销售',
      openedAt: '2024-03-01',
      lastSyncAt: '2026-10-31 17:00'
    }
  ]

  const plans = [
    {
      id: 'tp_202612_01',
      no: 'FP-2026-12-001',
      period: '2026-12',
      entity: '集团本部',
      category: 'OPERATING',
      plannedInflow: 42000000,
      plannedOutflow: 38500000,
      actualInflow: 40200000,
      actualOutflow: 36900000,
      status: 'APPROVED',
      owner: '林清',
      submittedAt: '2026-12-02 10:20'
    },
    {
      id: 'tp_202612_02',
      no: 'FP-2026-12-002',
      period: '2026-12',
      entity: '华东制造',
      category: 'OPERATING',
      plannedInflow: 18600000,
      plannedOutflow: 17200000,
      actualInflow: 16980000,
      actualOutflow: 15860000,
      status: 'SUBMITTED',
      owner: '陈磊',
      submittedAt: '2026-12-03 15:40'
    },
    {
      id: 'tp_202612_03',
      no: 'FP-2026-12-003',
      period: '2026-12',
      entity: '华南销售',
      category: 'OPERATING',
      plannedInflow: 9800000,
      plannedOutflow: 9200000,
      actualInflow: 7200000,
      actualOutflow: 6800000,
      status: 'DRAFT',
      owner: '吴磊',
      submittedAt: ''
    },
    {
      id: 'tp_202612_04',
      no: 'FP-2026-12-004',
      period: '2026-12',
      entity: '集团本部',
      category: 'INVESTING',
      plannedInflow: 1200000,
      plannedOutflow: 8600000,
      actualInflow: 1200000,
      actualOutflow: 5240000,
      status: 'APPROVED',
      owner: '林清',
      submittedAt: '2026-12-02 10:25'
    },
    {
      id: 'tp_202612_05',
      no: 'FP-2026-12-005',
      period: '2026-12',
      entity: '集团本部',
      category: 'FINANCING',
      plannedInflow: 20000000,
      plannedOutflow: 15600000,
      actualInflow: 20000000,
      actualOutflow: 15600000,
      status: 'DRAFT',
      owner: '赵敏',
      submittedAt: ''
    },
    {
      id: 'tp_202612_06',
      no: 'FP-2026-12-006',
      period: '2026-12',
      entity: '数字科技',
      category: 'OPERATING',
      plannedInflow: 8600000,
      plannedOutflow: 7900000,
      actualInflow: 6480000,
      actualOutflow: 6020000,
      status: 'SUBMITTED',
      owner: '孙浩',
      submittedAt: '2026-12-04 09:30'
    }
  ].map(item => ({
    ...item,
    difference: round2((item.actualInflow - item.actualOutflow) - (item.plannedInflow - item.plannedOutflow))
  }))

  const instructions = [
    {
      id: 'ti_001',
      no: 'PI-2026-12-0021',
      type: 'PAYMENT',
      counterparty: '苏州精密机械有限公司',
      accountName: '上海丰麟数字科技股份有限公司',
      accountNo: '1001 **** **** 8821',
      bank: '中国工商银行上海分行营业部',
      amount: 2860000,
      currency: 'CNY',
      method: 'WIRE',
      plannedDate: '2026-12-18',
      status: 'PENDING',
      executedAt: '',
      bankRef: '',
      memo: '12 月机械零部件采购款',
      maker: '林清',
      approver: '赵敏'
    },
    {
      id: 'ti_002',
      no: 'PI-2026-12-0022',
      type: 'PAYMENT',
      counterparty: '宁波金属材料有限公司',
      accountName: '上海丰麟数字科技股份有限公司',
      accountNo: '1219 **** **** 6745',
      bank: '招商银行上海分行陆家嘴支行',
      amount: 1420000,
      currency: 'CNY',
      method: 'WIRE',
      plannedDate: '2026-12-18',
      status: 'PENDING',
      executedAt: '',
      bankRef: '',
      memo: '钢板采购款（合同 HT-2026-1188）',
      maker: '林清',
      approver: '赵敏'
    },
    {
      id: 'ti_003',
      no: 'RI-2026-12-0016',
      type: 'RECEIPT',
      counterparty: '上海云启智能科技有限公司',
      accountName: '上海丰麟数字科技股份有限公司',
      accountNo: '1001 **** **** 8821',
      bank: '中国工商银行上海分行营业部',
      amount: 3600000,
      currency: 'CNY',
      method: 'WIRE',
      plannedDate: '2026-12-19',
      status: 'PENDING',
      executedAt: '',
      bankRef: '',
      memo: '企业协同平台年度订阅回款',
      maker: '王倩',
      approver: '赵敏'
    },
    {
      id: 'ti_004',
      no: 'PI-2026-12-0018',
      type: 'PAYMENT',
      counterparty: '员工工资代发（326 人）',
      accountName: '上海丰麟数字科技股份有限公司（工资专户）',
      accountNo: '4380 **** **** 9902',
      bank: '中国银行上海分行张江支行',
      amount: 12800000,
      currency: 'CNY',
      method: 'BATCH',
      plannedDate: '2026-12-15',
      status: 'EXECUTED',
      executedAt: '2026-12-15 10:02',
      bankRef: 'ICBC20261215000218',
      memo: '2026 年 12 月工资',
      maker: '周敏',
      approver: '赵敏'
    },
    {
      id: 'ti_005',
      no: 'RI-2026-12-0012',
      type: 'RECEIPT',
      counterparty: '深圳前海数字金融科技有限公司',
      accountName: '上海丰麟数字科技股份有限公司',
      accountNo: '3105 **** **** 3102',
      bank: '中国建设银行上海浦东分行',
      amount: 2400000,
      currency: 'CNY',
      method: 'WIRE',
      plannedDate: '2026-12-12',
      status: 'EXECUTED',
      executedAt: '2026-12-12 14:20',
      bankRef: 'CCB20261212000871',
      memo: '风控平台二期服务费',
      maker: '王倩',
      approver: '赵敏'
    },
    {
      id: 'ti_006',
      no: 'PI-2026-12-0023',
      type: 'PAYMENT',
      counterparty: '阿里云计算有限公司',
      accountName: '上海丰麟数字科技股份有限公司',
      accountNo: '3105 **** **** 3102',
      bank: '中国建设银行上海浦东分行',
      amount: 268000,
      currency: 'CNY',
      method: 'WIRE',
      plannedDate: '2026-12-20',
      status: 'DRAFT',
      executedAt: '',
      bankRef: '',
      memo: '云资源服务费',
      maker: '孙浩',
      approver: ''
    },
    {
      id: 'ti_007',
      no: 'PI-2026-12-0020',
      type: 'PAYMENT',
      counterparty: '中国移动通信集团上海有限公司',
      accountName: '丰麟华东制造有限公司',
      accountNo: '1102 **** **** 7731',
      bank: '中国工商银行苏州分行工业园区支行',
      amount: 96000,
      currency: 'CNY',
      method: 'WIRE',
      plannedDate: '2026-12-17',
      status: 'FAILED',
      executedAt: '',
      bankRef: '',
      memo: '专线通信费（账户冻结导致失败）',
      maker: '陈磊',
      approver: '赵敏'
    },
    {
      id: 'ti_008',
      no: 'RI-2026-12-0015',
      type: 'RECEIPT',
      counterparty: '丰麟华东制造有限公司（内部归集）',
      accountName: '上海丰麟数字科技股份有限公司',
      accountNo: '1001 **** **** 8821',
      bank: '中国工商银行上海分行营业部',
      amount: 5000000,
      currency: 'CNY',
      method: 'INTERNAL',
      plannedDate: '2026-12-16',
      status: 'EXECUTED',
      executedAt: '2026-12-16 17:30',
      bankRef: 'INTERNAL-20261216-03',
      memo: '子公司资金上划归集',
      maker: '林清',
      approver: '赵敏'
    }
  ]

  const positions = [
    { id: 'pos_cny', currency: 'CNY', amount: 40230310.8, available: 39360310.8, frozen: 700000, rate: 1, cnyAmount: 40230310.8 },
    { id: 'pos_usd', currency: 'USD', amount: 860000, available: 860000, frozen: 0, rate: 7.18, cnyAmount: 6174800 },
    { id: 'pos_eur', currency: 'EUR', amount: 128000, available: 118000, frozen: 10000, rate: 7.82, cnyAmount: 1000960 },
    { id: 'pos_hkd', currency: 'HKD', amount: 3200000, available: 3200000, frozen: 0, rate: 0.92, cnyAmount: 2944000 }
  ]

  const entityPositions = [
    { id: 'ep_01', entity: '集团本部', balance: 34791510.8, share: 0.68 },
    { id: 'ep_02', entity: '华东制造', balance: 5400800, share: 0.11 },
    { id: 'ep_03', entity: '华南销售', balance: 3280000, share: 0.06 },
    { id: 'ep_04', entity: '数字科技', balance: 3920000, share: 0.08 },
    { id: 'ep_05', entity: '香港子公司', balance: 3284800, share: 0.07 }
  ]

  const forecast = [
    { date: '2026-12-18', inflow: 4200000, outflow: 4280000, balance: 40230310.8 },
    { date: '2026-12-19', inflow: 6800000, outflow: 3120000, balance: 43910310.8 },
    { date: '2026-12-20', inflow: 1200000, outflow: 2860000, balance: 42250310.8 },
    { date: '2026-12-21', inflow: 860000, outflow: 540000, balance: 42570310.8 },
    { date: '2026-12-22', inflow: 2400000, outflow: 6800000, balance: 38180310.8 },
    { date: '2026-12-23', inflow: 3200000, outflow: 2100000, balance: 39280310.8 },
    { date: '2026-12-24', inflow: 5600000, outflow: 4600000, balance: 40280310.8 }
  ]

  const bills = [
    {
      id: 'bill_001',
      no: 'BA-2026-0881',
      type: 'BANK_ACCEPTANCE',
      drawer: '上海云启智能科技有限公司',
      amount: 1800000,
      currency: 'CNY',
      issueDate: '2026-10-18',
      dueDate: '2027-04-18',
      status: 'IN_STOCK',
      bank: '中国工商银行',
      memo: '销售回款票据'
    },
    {
      id: 'bill_002',
      no: 'BA-2026-0902',
      type: 'BANK_ACCEPTANCE',
      drawer: '苏州恒泰精密制造有限公司',
      amount: 960000,
      currency: 'CNY',
      issueDate: '2026-11-02',
      dueDate: '2027-05-02',
      status: 'IN_STOCK',
      bank: '中国建设银行',
      memo: '项目回款票据'
    },
    {
      id: 'bill_003',
      no: 'CA-2026-0451',
      type: 'COMMERCIAL_ACCEPTANCE',
      drawer: '华东制造集团有限公司',
      amount: 2400000,
      currency: 'CNY',
      issueDate: '2026-09-20',
      dueDate: '2027-03-20',
      status: 'DISCOUNTED',
      bank: '招商银行',
      memo: '已贴现，贴现率 2.35%'
    },
    {
      id: 'bill_004',
      no: 'BA-2026-0833',
      type: 'BANK_ACCEPTANCE',
      drawer: '宁波金属材料有限公司',
      amount: 680000,
      currency: 'CNY',
      issueDate: '2026-08-15',
      dueDate: '2026-12-15',
      status: 'MATURED',
      bank: '中国银行',
      memo: '已到期托收'
    },
    {
      id: 'bill_005',
      no: 'LC-2026-0018',
      type: 'LETTER_OF_CREDIT',
      drawer: 'Fenglin Cloud (HK) Limited',
      amount: 420000,
      currency: 'USD',
      issueDate: '2026-11-28',
      dueDate: '2027-02-28',
      status: 'IN_STOCK',
      bank: '花旗银行香港分行',
      memo: '跨境采购信用证'
    },
    {
      id: 'bill_006',
      no: 'BA-2026-0867',
      type: 'BANK_ACCEPTANCE',
      drawer: '杭州青禾医疗科技有限公司',
      amount: 520000,
      currency: 'CNY',
      issueDate: '2026-09-05',
      dueDate: '2027-03-05',
      status: 'ENDORSED',
      bank: '中国工商银行',
      memo: '已背书给苏州精密机械'
    }
  ]

  const sweepGroups = [
    {
      id: 'sg_001',
      name: '工行主账户归集',
      parentAccount: '工商银行 1001 **** 8821',
      rule: '每日 17:00 自动上划，留存 200 万',
      threshold: 2000000,
      balance: 18620450.3,
      children: [
        { entity: '华东制造', account: '浦发银行 9801 **** 4410', balance: 3480200, swept: 1480200 },
        { entity: '数字科技', account: '建设银行 3105 **** 3102', balance: 8240180, swept: 6240180 },
        { entity: '华南销售', account: '招商银行 1219 **** 6745', balance: 5120880.5, swept: 4820880.5 }
      ]
    },
    {
      id: 'sg_002',
      name: '招行票据保证金归集',
      parentAccount: '招商银行 1219 **** 6745',
      rule: '按票据到期日提前 3 日归集',
      threshold: 500000,
      balance: 5120880.5,
      children: [
        { entity: '集团本部', account: '招商银行 1219 **** 6745（票据户）', balance: 1680000, swept: 1680000 }
      ]
    },
    {
      id: 'sg_003',
      name: '跨境资金池',
      parentAccount: '花旗银行 0063 **** 1188（USD）',
      rule: '按周归集，保留 30 万美元备用金',
      threshold: 300000,
      balance: 860000,
      children: [
        { entity: '香港子公司', account: '花旗银行 0063 **** 1188', balance: 860000, swept: 560000 }
      ]
    }
  ]

  const sweepItems = [
    { id: 'sw_01', date: '2026-12-18', type: 'UP', from: '建设银行 3105 **** 3102', to: '工商银行 1001 **** 8821', amount: 6240180, status: 'SUCCESS' },
    { id: 'sw_02', date: '2026-12-18', type: 'UP', from: '浦发银行 9801 **** 4410', to: '工商银行 1001 **** 8821', amount: 1480200, status: 'SUCCESS' },
    { id: 'sw_03', date: '2026-12-18', type: 'UP', from: '招商银行 1219 **** 6745', to: '工商银行 1001 **** 8821', amount: 4820880.5, status: 'SUCCESS' },
    { id: 'sw_04', date: '2026-12-17', type: 'DOWN', from: '工商银行 1001 **** 8821', to: '中国银行 4380 **** 9902', amount: 12800000, status: 'SUCCESS' },
    { id: 'sw_05', date: '2026-12-16', type: 'UP', from: '工商银行 1102 **** 7731', to: '工商银行 1001 **** 8821', amount: 5000000, status: 'SUCCESS' },
    { id: 'sw_06', date: '2026-12-15', type: 'UP', from: '花旗银行 0063 **** 1188', to: '工商银行 1001 **** 8821', amount: 560000, status: 'SUCCESS' },
    { id: 'sw_07', date: '2026-12-18', type: 'DOWN', from: '工商银行 1001 **** 8821', to: '苏州精密机械有限公司', amount: 2860000, status: 'PENDING' },
    { id: 'sw_08', date: '2026-12-18', type: 'UP', from: '招商银行 1219 **** 6745（票据户）', to: '招商银行 1219 **** 6745', amount: 1680000, status: 'FAILED' }
  ]

  return {
    asOfDate: AS_OF_DATE,
    currentPeriod: CURRENT_PERIOD,
    periods: ['2026-10', '2026-11', '2026-12'],
    accounts,
    plans,
    instructions,
    positions,
    entityPositions,
    forecast,
    bills,
    sweepGroups,
    sweepItems
  }
}

export function createTreasuryMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 90
  const state = clone(seed)
  const asOfDate = state.asOfDate || AS_OF_DATE

  function activeAccounts() {
    return state.accounts.filter(item => item.status !== 'CLOSED')
  }

  function totalBalance() {
    return round2(state.positions.reduce((sum, item) => sum + item.cnyAmount, 0))
  }

  function dashboard() {
    const accounts = activeAccounts()
    const today = state.forecast[0] || { inflow: 0, outflow: 0, balance: totalBalance() }
    const billBalance = round2(state.bills
      .filter(item => ['IN_STOCK', 'ENDORSED'].includes(item.status))
      .reduce((sum, item) => sum + (item.currency === 'CNY' ? item.amount : item.amount * 7.18), 0))
    return {
      asOfDate,
      currentPeriod: state.currentPeriod,
      kpis: {
        totalBalance: totalBalance(),
        available: round2(state.positions.reduce((sum, item) => sum + item.available * item.rate, 0)),
        frozen: round2(state.positions.reduce((sum, item) => sum + item.frozen * item.rate, 0)),
        todayInflow: today.inflow,
        todayOutflow: today.outflow,
        pendingInstructions: state.instructions.filter(item => item.status === 'PENDING').length,
        failedInstructions: state.instructions.filter(item => item.status === 'FAILED').length,
        billBalance,
        accountCount: accounts.length
      },
      accounts: accounts.slice(0, 5),
      forecast: state.forecast,
      positions: state.positions,
      alerts: [
        {
          id: 'alert_01',
          level: 'danger',
          title: '账户冻结',
          detail: '工商银行苏州分行工业园区支行（1102 **** 7731）已冻结，1 笔付款指令执行失败。',
          action: 'accounts'
        },
        {
          id: 'alert_02',
          level: 'warn',
          title: '大额付款待执行',
          detail: '苏州精密机械货款 2,860,000.00 元计划今日执行，请确认头寸充足。',
          action: 'instructions'
        },
        {
          id: 'alert_03',
          level: 'warn',
          title: '资金计划待审批',
          detail: '华东制造、数字科技 2026 年 12 月资金计划已提交待审批。',
          action: 'plans'
        },
        {
          id: 'alert_04',
          level: 'info',
          title: '票据到期提醒',
          detail: '银行承兑汇票 BA-2026-0833 已于 2026-12-15 到期，请确认托收结果。',
          action: 'bills'
        }
      ]
    }
  }

  function listAccounts(query) {
    const keyword = String(query.keyword || '').trim().toLowerCase()
    let items = state.accounts.slice()
    if (query.bank && query.bank !== 'ALL') {
      items = items.filter(item => item.bank === query.bank)
    }
    if (keyword) {
      items = items.filter(item => [item.no, item.name, item.bank, item.branch, item.accountNo, item.entity]
        .some(value => String(value).toLowerCase().includes(keyword)))
    }
    const active = state.accounts.filter(item => item.status === 'ACTIVE')
    return {
      items,
      total: items.length,
      summary: {
        active: active.length,
        frozen: state.accounts.filter(item => item.status === 'FROZEN').length,
        balance: round2(state.accounts.reduce((sum, item) => sum + (item.currency === 'CNY' ? item.balance : item.balance * 7.18), 0)),
        available: round2(state.accounts.reduce((sum, item) => sum + (item.currency === 'CNY' ? item.available : item.available * 7.18), 0))
      }
    }
  }

  function listPlans(query) {
    let items = state.plans.slice()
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
        draft: state.plans.filter(item => item.status === 'DRAFT').length,
        submitted: state.plans.filter(item => item.status === 'SUBMITTED').length,
        approved: state.plans.filter(item => item.status === 'APPROVED').length,
        plannedInflow: round2(items.reduce((sum, item) => sum + item.plannedInflow, 0)),
        plannedOutflow: round2(items.reduce((sum, item) => sum + item.plannedOutflow, 0)),
        actualInflow: round2(items.reduce((sum, item) => sum + item.actualInflow, 0)),
        actualOutflow: round2(items.reduce((sum, item) => sum + item.actualOutflow, 0))
      }
    }
  }

  function listInstructions(query) {
    let items = state.instructions.slice()
    if (query.type && query.type !== 'ALL') {
      items = items.filter(item => item.type === query.type)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    return {
      items,
      total: items.length,
      summary: {
        pending: state.instructions.filter(item => item.status === 'PENDING').length,
        executed: state.instructions.filter(item => item.status === 'EXECUTED').length,
        failed: state.instructions.filter(item => item.status === 'FAILED').length,
        pendingAmount: round2(state.instructions
          .filter(item => item.status === 'PENDING')
          .reduce((sum, item) => sum + item.amount, 0)),
        executedAmount: round2(state.instructions
          .filter(item => item.status === 'EXECUTED')
          .reduce((sum, item) => sum + item.amount, 0))
      }
    }
  }

  function findInstruction(id) {
    const record = state.instructions.find(item => item.id === id)
    if (!record) {
      throw fail(404, 'TREASURY_INSTRUCTION_NOT_FOUND', '收付款指令不存在')
    }
    return record
  }

  function findBill(id) {
    const record = state.bills.find(item => item.id === id)
    if (!record) {
      throw fail(404, 'TREASURY_BILL_NOT_FOUND', '票据不存在')
    }
    return record
  }

  async function route(path, { method, body }) {
    const { pathname, query } = splitPath(path)

    if (method === 'GET' && pathname === `${PREFIX}/dashboard`) {
      return dashboard()
    }
    if (method === 'GET' && pathname === `${PREFIX}/accounts`) {
      return listAccounts(query)
    }
    if (method === 'GET' && pathname === `${PREFIX}/plans`) {
      return listPlans(query)
    }
    const planAction = pathname.match(new RegExp(`^${PREFIX}/plans/([^/]+)/submit$`))
    if (method === 'POST' && planAction) {
      const record = state.plans.find(item => item.id === planAction[1])
      if (!record) {
        throw fail(404, 'TREASURY_PLAN_NOT_FOUND', '资金计划不存在')
      }
      if (record.status !== 'DRAFT') {
        throw fail(409, 'TREASURY_PLAN_STATE', '仅编制中的资金计划可提交审批')
      }
      if (record.difference && Math.abs(record.difference) > Math.abs(record.plannedOutflow) * 0.2) {
        throw fail(409, 'TREASURY_PLAN_VARIANCE', '计划与实际偏差超过 20%，请先说明差异再提交')
      }
      record.status = 'SUBMITTED'
      record.submittedAt = `${asOfDate} 10:00`
      return record
    }
    if (method === 'GET' && pathname === `${PREFIX}/instructions`) {
      return listInstructions(query)
    }
    if (method === 'POST' && pathname === `${PREFIX}/instructions`) {
      if (!body?.counterparty || !(Number(body?.amount) > 0)) {
        throw fail(400, 'TREASURY_INSTRUCTION_INVALID', '请填写收款方与大于 0 的指令金额')
      }
      const seq = state.instructions.length + 1
      const type = body.type === 'RECEIPT' ? 'RECEIPT' : 'PAYMENT'
      const created = {
        id: `ti_${String(100 + seq)}`,
        no: `${type === 'RECEIPT' ? 'RI' : 'PI'}-2026-12-${String(seq).padStart(4, '0')}`,
        type,
        counterparty: body.counterparty,
        accountName: body.accountName || '上海丰麟数字科技股份有限公司',
        accountNo: body.accountNo || '1001 **** **** 8821',
        bank: body.bank || '中国工商银行上海分行营业部',
        amount: round2(body.amount),
        currency: body.currency || 'CNY',
        method: body.method || 'WIRE',
        plannedDate: body.plannedDate || asOfDate,
        status: body.submit ? 'PENDING' : 'DRAFT',
        executedAt: '',
        bankRef: '',
        memo: body.memo || '',
        maker: body.actor || DEFAULT_ACTOR,
        approver: body.approver || ''
      }
      state.instructions.unshift(created)
      return created
    }
    const instructionAction = pathname.match(new RegExp(`^${PREFIX}/instructions/([^/]+)/(submit|execute)$`))
    if (method === 'POST' && instructionAction) {
      const record = findInstruction(instructionAction[1])
      if (instructionAction[2] === 'submit') {
        if (record.status !== 'DRAFT') {
          throw fail(409, 'TREASURY_INSTRUCTION_STATE', '仅草稿指令可提交')
        }
        record.status = 'PENDING'
        return record
      }
      if (record.status === 'EXECUTED') {
        throw fail(409, 'TREASURY_INSTRUCTION_STATE', '该指令已执行')
      }
      if (record.status === 'FAILED') {
        throw fail(409, 'TREASURY_INSTRUCTION_STATE', '执行失败，请修改后重新提交')
      }
      if (record.status === 'DRAFT') {
        throw fail(409, 'TREASURY_INSTRUCTION_STATE', '草稿指令需先提交，方可执行')
      }
      record.status = 'EXECUTED'
      record.executedAt = `${asOfDate} 11:20`
      record.bankRef = `BK${asOfDate.replace(/-/g, '')}${String(state.instructions.indexOf(record) + 1).padStart(4, '0')}`
      record.memo = body?.comment ? `${record.memo} · ${body.comment}` : record.memo
      return record
    }
    if (method === 'GET' && pathname === `${PREFIX}/positions`) {
      return {
        asOfDate,
        items: state.positions,
        entities: state.entityPositions,
        forecast: state.forecast,
        total: state.positions.length,
        summary: {
          cnyAmount: totalBalance(),
          available: round2(state.positions.reduce((sum, item) => sum + item.available * item.rate, 0)),
          frozen: round2(state.positions.reduce((sum, item) => sum + item.frozen * item.rate, 0))
        }
      }
    }
    if (method === 'GET' && pathname === `${PREFIX}/bills`) {
      let items = state.bills.slice()
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      return {
        items,
        total: items.length,
        summary: {
          inStock: state.bills.filter(item => item.status === 'IN_STOCK').length,
          discounted: state.bills.filter(item => item.status === 'DISCOUNTED').length,
          endorsed: state.bills.filter(item => item.status === 'ENDORSED').length,
          matured: state.bills.filter(item => item.status === 'MATURED').length,
          inStockAmount: round2(state.bills
            .filter(item => item.status === 'IN_STOCK')
            .reduce((sum, item) => sum + (item.currency === 'CNY' ? item.amount : item.amount * 7.18), 0))
        }
      }
    }
    const billAction = pathname.match(new RegExp(`^${PREFIX}/bills/([^/]+)/endorse$`))
    if (method === 'POST' && billAction) {
      const record = findBill(billAction[1])
      if (record.status !== 'IN_STOCK') {
        throw fail(409, 'TREASURY_BILL_STATE', '仅在库票据可背书')
      }
      if (!body?.endorsedTo) {
        throw fail(400, 'TREASURY_BILL_INVALID', '请填写被背书人')
      }
      record.status = 'ENDORSED'
      record.memo = `${record.memo} · 已背书给 ${body.endorsedTo}`
      record.endorsedTo = body.endorsedTo
      record.endorsedAt = `${asOfDate} 14:00`
      return record
    }
    if (method === 'GET' && pathname === `${PREFIX}/sweep`) {
      return {
        asOfDate,
        groups: state.sweepGroups,
        items: state.sweepItems,
        summary: {
          groups: state.sweepGroups.length,
          children: state.sweepGroups.reduce((sum, item) => sum + item.children.length, 0),
          sweptAmount: round2(state.sweepItems
            .filter(item => item.status === 'SUCCESS')
            .reduce((sum, item) => sum + item.amount, 0)),
          failed: state.sweepItems.filter(item => item.status === 'FAILED').length
        }
      }
    }
    throw fail(404, 'TREASURY_NOT_FOUND', `未实现的资金接口：${method} ${pathname}`)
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

export { createSeed as createTreasurySeed, CURRENT_PERIOD as TREASURY_CURRENT_PERIOD }
