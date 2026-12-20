// 商旅与差旅演示数据与本地传输层：与 /api/fin/travel/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + travel/backend.js 适配
// 说明：fin.yaml 尚未收录商旅端点，这里按 /api/fin/** 资源风格约定设计，后端契约补齐后收敛。

import { TRAVEL_LEVELS } from './constants'

const PREFIX = '/api/fin/travel'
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

function daysBetween(start, end) {
  const from = new Date(`${start}T00:00:00`)
  const to = new Date(`${end}T00:00:00`)
  if (Number.isNaN(from.getTime()) || Number.isNaN(to.getTime())) {
    return 1
  }
  return Math.max(1, Math.round((to - from) / 86400000) + 1)
}

const STANDARD_LIMITS = {
  P1: { A: [1600, 300, 400, 'FIRST'], B: [1400, 260, 350, 'FIRST'], C: [1200, 240, 300, 'BUSINESS'] },
  P2: { A: [1300, 260, 350, 'BUSINESS'], B: [1100, 220, 300, 'BUSINESS'], C: [900, 200, 260, 'BUSINESS'] },
  P3: { A: [1000, 220, 300, 'BUSINESS'], B: [850, 190, 260, 'PREMIUM'], C: [700, 170, 220, 'PREMIUM'] },
  P4: { A: [800, 180, 250, 'PREMIUM'], B: [650, 160, 220, 'ECONOMY'], C: [550, 140, 180, 'ECONOMY'] },
  P5: { A: [650, 150, 200, 'ECONOMY'], B: [550, 130, 170, 'ECONOMY'], C: [450, 120, 150, 'ECONOMY'] },
  P6: { A: [550, 120, 160, 'ECONOMY'], B: [450, 110, 140, 'ECONOMY'], C: [380, 100, 120, 'ECONOMY'] }
}

function buildStandards() {
  const rows = []
  TRAVEL_LEVELS.forEach(level => {
    ;['A', 'B', 'C'].forEach(tier => {
      const [hotelLimit, mealAllowance, localTransport, flightClass] = STANDARD_LIMITS[level.value][tier]
      rows.push({
        id: `std_${level.value}_${tier}`,
        level: level.value,
        cityTier: tier,
        hotelLimit,
        mealAllowance,
        localTransport,
        flightClass,
        effectiveFrom: '2026-01-01'
      })
    })
  })
  return rows
}

function createSeed() {
  const requests = [
    {
      id: 'tr_0018',
      no: 'BT-2026-12-0018',
      applicant: '王倩',
      department: '市场部',
      origin: '上海',
      destination: '北京',
      purpose: '参加行业客户峰会并拜访重点客户',
      startDate: '2026-12-22',
      endDate: '2026-12-24',
      days: 3,
      budget: 8600,
      level: 'P4',
      status: 'SUBMITTED',
      overStandard: false,
      submittedAt: '2026-12-17 09:20',
      approvedBy: '',
      approvedAt: '',
      comment: '',
      tripNo: ''
    },
    {
      id: 'tr_0017',
      no: 'BT-2026-12-0017',
      applicant: '陈磊',
      department: '交付中心',
      origin: '上海',
      destination: '深圳',
      purpose: '智能工厂项目现场实施与验收',
      startDate: '2026-12-19',
      endDate: '2026-12-21',
      days: 3,
      budget: 7200,
      level: 'P3',
      status: 'SUBMITTED',
      overStandard: false,
      submittedAt: '2026-12-16 16:40',
      approvedBy: '',
      approvedAt: '',
      comment: '',
      tripNo: ''
    },
    {
      id: 'tr_0016',
      no: 'BT-2026-12-0016',
      applicant: '林清',
      department: '财务部',
      origin: '上海',
      destination: '杭州',
      purpose: '集团月度资金对账与银行走访',
      startDate: '2026-12-18',
      endDate: '2026-12-19',
      days: 2,
      budget: 3200,
      level: 'P3',
      status: 'APPROVED',
      overStandard: false,
      submittedAt: '2026-12-15 10:10',
      approvedBy: '赵敏',
      approvedAt: '2026-12-15 14:30',
      comment: '按标准执行，注意保留银行回单',
      tripNo: 'TRIP-2026-1218-03'
    },
    {
      id: 'tr_0015',
      no: 'BT-2026-12-0015',
      applicant: '孙浩',
      department: '研发中心',
      origin: '上海',
      destination: '成都',
      purpose: '研发中心季度技术交流',
      startDate: '2026-12-15',
      endDate: '2026-12-18',
      days: 4,
      budget: 9800,
      level: 'P5',
      status: 'REJECTED',
      overStandard: true,
      submittedAt: '2026-12-12 11:05',
      approvedBy: '赵敏',
      approvedAt: '2026-12-12 17:20',
      comment: '机票申请超标准（公务舱），请改经济舱后重新提交',
      tripNo: ''
    },
    {
      id: 'tr_0014',
      no: 'BT-2026-12-0014',
      applicant: '周敏',
      department: '人力资源部',
      origin: '上海',
      destination: '西安',
      purpose: '校园招聘宣讲与面试',
      startDate: '2026-12-10',
      endDate: '2026-12-12',
      days: 3,
      budget: 5600,
      level: 'P4',
      status: 'CLOSED',
      overStandard: false,
      submittedAt: '2026-12-06 09:30',
      approvedBy: '赵敏',
      approvedAt: '2026-12-06 11:00',
      comment: '',
      tripNo: 'TRIP-2026-1210-01'
    },
    {
      id: 'tr_0013',
      no: 'BT-2026-12-0013',
      applicant: '赵敏',
      department: '财务部',
      origin: '上海',
      destination: '北京',
      purpose: '集团合并报表审计沟通',
      startDate: '2026-12-05',
      endDate: '2026-12-07',
      days: 3,
      budget: 9200,
      level: 'P3',
      status: 'CLOSED',
      overStandard: false,
      submittedAt: '2026-12-01 15:20',
      approvedBy: '朱峰',
      approvedAt: '2026-12-02 09:10',
      comment: '',
      tripNo: 'TRIP-2026-1205-02'
    },
    {
      id: 'tr_0012',
      no: 'BT-2026-12-0012',
      applicant: '吴磊',
      department: '销售部',
      origin: '上海',
      destination: '广州',
      purpose: '华南区年度客户答谢与续约洽谈',
      startDate: '2026-12-28',
      endDate: '2026-12-31',
      days: 4,
      budget: 11800,
      level: 'P4',
      status: 'DRAFT',
      overStandard: false,
      submittedAt: '',
      approvedBy: '',
      approvedAt: '',
      comment: '',
      tripNo: ''
    },
    {
      id: 'tr_0011',
      no: 'BT-2026-12-0011',
      applicant: '何静',
      department: '法务部',
      origin: '上海',
      destination: '南京',
      purpose: '合同纠纷案件开庭前证据交换',
      startDate: '2026-12-26',
      endDate: '2026-12-27',
      days: 2,
      budget: 2800,
      level: 'P5',
      status: 'SUBMITTED',
      overStandard: false,
      submittedAt: '2026-12-17 14:05',
      approvedBy: '',
      approvedAt: '',
      comment: '',
      tripNo: ''
    },
    {
      id: 'tr_0010',
      no: 'BT-2026-12-0010',
      applicant: '陈磊',
      department: '交付中心',
      origin: '上海',
      destination: '苏州',
      purpose: '客户现场设备联调',
      startDate: '2026-12-16',
      endDate: '2026-12-20',
      days: 5,
      budget: 6400,
      level: 'P3',
      status: 'APPROVED',
      overStandard: false,
      submittedAt: '2026-12-13 10:00',
      approvedBy: '赵敏',
      approvedAt: '2026-12-13 15:00',
      comment: '',
      tripNo: 'TRIP-2026-1216-04'
    }
  ]

  const bookings = [
    {
      id: 'bk_5001',
      no: 'BK-2026-12-5001',
      type: 'FLIGHT',
      traveler: '林清',
      requestNo: 'BT-2026-12-0016',
      supplier: '中国东方航空 MU5103',
      title: '上海虹桥 → 杭州萧山 · 经济舱',
      route: 'SHA-HGH',
      departDate: '2026-12-18 08:10',
      returnDate: '2026-12-19 19:40',
      amount: 1280,
      status: 'BOOKED',
      policy: 'WITHIN',
      changedFrom: '',
      changeFee: 0,
      reason: '',
      invoiceNo: ''
    },
    {
      id: 'bk_5002',
      no: 'BK-2026-12-5002',
      type: 'HOTEL',
      traveler: '林清',
      requestNo: 'BT-2026-12-0016',
      supplier: '杭州云栖酒店',
      title: '高级大床房 · 2 晚',
      route: 'HGH',
      departDate: '2026-12-18',
      returnDate: '2026-12-19',
      amount: 1560,
      status: 'BOOKED',
      policy: 'WITHIN',
      changedFrom: '',
      changeFee: 0,
      reason: '',
      invoiceNo: ''
    },
    {
      id: 'bk_5003',
      no: 'BK-2026-12-5003',
      type: 'FLIGHT',
      traveler: '陈磊',
      requestNo: 'BT-2026-12-0017',
      supplier: '深圳航空 ZH9552',
      title: '上海浦东 → 深圳宝安 · 经济舱',
      route: 'PVG-SZX',
      departDate: '2026-12-19 09:35',
      returnDate: '2026-12-21 18:20',
      amount: 2260,
      status: 'BOOKED',
      policy: 'WITHIN',
      changedFrom: '',
      changeFee: 0,
      reason: '',
      invoiceNo: ''
    },
    {
      id: 'bk_5004',
      no: 'BK-2026-12-5004',
      type: 'HOTEL',
      traveler: '陈磊',
      requestNo: 'BT-2026-12-0017',
      supplier: '深圳前海智选假日酒店',
      title: '标准双床房 · 3 晚',
      route: 'SZX',
      departDate: '2026-12-19',
      returnDate: '2026-12-21',
      amount: 1980,
      status: 'CHANGED',
      policy: 'WITHIN',
      changedFrom: '2026-12-20 返回',
      changeFee: 160,
      reason: '客户验收会议延期一天',
      invoiceNo: ''
    },
    {
      id: 'bk_5005',
      no: 'BK-2026-12-5005',
      type: 'CAR',
      traveler: '周敏',
      requestNo: 'BT-2026-12-0014',
      supplier: '首汽约车 · 企业版',
      title: '西安咸阳机场 → 西安交大 · 商务车',
      route: 'XIY-市区',
      departDate: '2026-12-10 14:00',
      returnDate: '2026-12-10 15:10',
      amount: 220,
      status: 'USED',
      policy: 'WITHIN',
      changedFrom: '',
      changeFee: 0,
      reason: '',
      invoiceNo: 'INV-2026-1210-8821'
    },
    {
      id: 'bk_5006',
      no: 'BK-2026-12-5006',
      type: 'FLIGHT',
      traveler: '吴磊',
      requestNo: 'BT-2026-12-0012',
      supplier: '中国南方航空 CZ3548',
      title: '上海虹桥 → 广州白云 · 经济舱',
      route: 'SHA-CAN',
      departDate: '2026-12-28 10:20',
      returnDate: '2026-12-31 20:00',
      amount: 3120,
      status: 'CANCELLED',
      policy: 'WITHIN',
      changedFrom: '',
      changeFee: 0,
      reason: '客户行程调整，改为线上会议',
      invoiceNo: ''
    },
    {
      id: 'bk_5007',
      no: 'BK-2026-12-5007',
      type: 'FLIGHT',
      traveler: '孙浩',
      requestNo: 'BT-2026-12-0015',
      supplier: '四川航空 3U8961',
      title: '上海浦东 → 成都天府 · 公务舱',
      route: 'PVG-TFU',
      departDate: '2026-12-15 11:00',
      returnDate: '2026-12-18 17:30',
      amount: 4680,
      status: 'CANCELLED',
      policy: 'OVER',
      changedFrom: '',
      changeFee: 0,
      reason: '申请超标准被驳回，预订同步取消',
      invoiceNo: ''
    },
    {
      id: 'bk_5008',
      no: 'BK-2026-12-5008',
      type: 'HOTEL',
      traveler: '赵敏',
      requestNo: 'BT-2026-12-0013',
      supplier: '北京金融街威斯汀酒店',
      title: '行政大床房 · 3 晚',
      route: 'BJS',
      departDate: '2026-12-05',
      returnDate: '2026-12-07',
      amount: 3600,
      status: 'USED',
      policy: 'OVER',
      changedFrom: '',
      changeFee: 0,
      reason: '',
      invoiceNo: 'INV-2026-1207-6612'
    }
  ]

  const reconciliations = [
    {
      id: 'rc_202612',
      no: 'TRC-2026-12',
      period: '2026-12',
      channel: '丰麟商旅服务平台',
      requestCount: 9,
      bookingCount: 14,
      totalAmount: 48620,
      invoiceCount: 12,
      difference: 320,
      status: 'CONFIRMED',
      expenseReportNo: '',
      confirmedAt: '2026-12-18 09:00',
      writtenBackAt: ''
    },
    {
      id: 'rc_202611',
      no: 'TRC-2026-11',
      period: '2026-11',
      channel: '丰麟商旅服务平台',
      requestCount: 12,
      bookingCount: 21,
      totalAmount: 72640,
      invoiceCount: 20,
      difference: 0,
      status: 'WRITTEN_BACK',
      expenseReportNo: 'EXP-2026-11-0188',
      confirmedAt: '2026-12-02 10:30',
      writtenBackAt: '2026-12-03 15:20'
    },
    {
      id: 'rc_202610',
      no: 'TRC-2026-10',
      period: '2026-10',
      channel: '丰麟商旅服务平台',
      requestCount: 8,
      bookingCount: 15,
      totalAmount: 51280,
      invoiceCount: 15,
      difference: -180,
      status: 'WRITTEN_BACK',
      expenseReportNo: 'EXP-2026-10-0152',
      confirmedAt: '2026-11-03 09:40',
      writtenBackAt: '2026-11-04 11:10'
    }
  ]

  return {
    asOfDate: AS_OF_DATE,
    currentPeriod: CURRENT_PERIOD,
    periods: ['2026-10', '2026-11', '2026-12'],
    requests,
    bookings,
    standards: buildStandards(),
    reconciliations,
    trend: [
      { month: '2026-07', amount: 62800, budget: 70000 },
      { month: '2026-08', amount: 58400, budget: 70000 },
      { month: '2026-09', amount: 76200, budget: 72000 },
      { month: '2026-10', amount: 51280, budget: 72000 },
      { month: '2026-11', amount: 72640, budget: 72000 },
      { month: '2026-12', amount: 48620, budget: 74000 }
    ]
  }
}

export function createTravelMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 90
  const state = clone(seed)
  const asOfDate = state.asOfDate || AS_OF_DATE

  function countByStatus(status) {
    return state.requests.filter(item => item.status === status).length
  }

  function travelDays() {
    return state.requests.filter(item =>
      item.status === 'APPROVED'
      && item.startDate <= asOfDate
      && item.endDate >= asOfDate).length
  }

  function dashboard() {
    const monthAmount = state.bookings
      .filter(item => item.status !== 'CANCELLED')
      .reduce((sum, item) => sum + item.amount, 0)
    const saved = state.requests
      .filter(item => !item.overStandard && ['APPROVED', 'CLOSED'].includes(item.status))
      .reduce((sum, item) => sum + Math.round(item.budget * 0.08), 0)
    return {
      asOfDate,
      currentPeriod: state.currentPeriod,
      kpis: {
        pending: countByStatus('SUBMITTED'),
        traveling: travelDays(),
        approved: countByStatus('APPROVED'),
        monthAmount: round2(monthAmount),
        saved,
        overStandard: state.requests.filter(item => item.overStandard).length,
        writeBackDue: state.reconciliations.filter(item => item.status === 'CONFIRMED').length
      },
      trend: state.trend,
      pending: state.requests.filter(item => item.status === 'SUBMITTED').slice(0, 5),
      upcoming: state.bookings
        .filter(item => ['BOOKED', 'CHANGED'].includes(item.status))
        .slice(0, 5)
    }
  }

  function listRequests(query) {
    const keyword = String(query.keyword || '').trim().toLowerCase()
    let items = state.requests.slice()
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (keyword) {
      items = items.filter(item => [
        item.no, item.applicant, item.department, item.destination, item.purpose
      ].some(value => String(value).toLowerCase().includes(keyword)))
    }
    return {
      items,
      total: items.length,
      summary: {
        draft: countByStatus('DRAFT'),
        pending: countByStatus('SUBMITTED'),
        approved: countByStatus('APPROVED'),
        rejected: countByStatus('REJECTED'),
        budget: round2(state.requests
          .filter(item => !['REJECTED', 'CLOSED'].includes(item.status))
          .reduce((sum, item) => sum + item.budget, 0))
      }
    }
  }

  function listBookings(query) {
    let items = state.bookings.slice()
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
        booked: state.bookings.filter(item => item.status === 'BOOKED').length,
        changed: state.bookings.filter(item => item.status === 'CHANGED').length,
        cancelled: state.bookings.filter(item => item.status === 'CANCELLED').length,
        amount: round2(state.bookings
          .filter(item => item.status !== 'CANCELLED')
          .reduce((sum, item) => sum + item.amount, 0))
      }
    }
  }

  function listReconciliations(query) {
    let items = state.reconciliations.slice()
    if (query.period) {
      items = items.filter(item => item.period === query.period)
    }
    return {
      items,
      total: items.length,
      summary: {
        confirmed: state.reconciliations.filter(item => item.status === 'CONFIRMED').length,
        writtenBack: state.reconciliations.filter(item => item.status === 'WRITTEN_BACK').length,
        amount: round2(state.reconciliations
          .filter(item => item.status !== 'PENDING')
          .reduce((sum, item) => sum + item.totalAmount, 0)),
        invoiceCount: state.reconciliations.reduce((sum, item) => sum + item.invoiceCount, 0)
      }
    }
  }

  function findRequest(id) {
    const record = state.requests.find(item => item.id === id)
    if (!record) {
      throw fail(404, 'TRAVEL_REQUEST_NOT_FOUND', '出差申请不存在')
    }
    return record
  }

  function findBooking(id) {
    const record = state.bookings.find(item => item.id === id)
    if (!record) {
      throw fail(404, 'TRAVEL_BOOKING_NOT_FOUND', '预订记录不存在')
    }
    return record
  }

  async function route(path, { method, body }) {
    const { pathname, query } = splitPath(path)

    if (method === 'GET' && pathname === `${PREFIX}/dashboard`) {
      return dashboard()
    }
    if (method === 'GET' && pathname === `${PREFIX}/requests`) {
      return listRequests(query)
    }
    if (method === 'POST' && pathname === `${PREFIX}/requests`) {
      if (!body?.applicant || !body?.destination) {
        throw fail(400, 'TRAVEL_REQUEST_INVALID', '请填写申请人、出差目的地与起止日期')
      }
      const seq = state.requests.length + 1
      const created = {
        id: `tr_${String(1000 + seq).slice(1)}`,
        no: `BT-2026-12-${String(seq).padStart(4, '0')}`,
        applicant: body.applicant,
        department: body.department || '未分配部门',
        origin: body.origin || '上海',
        destination: body.destination,
        purpose: body.purpose || '',
        startDate: body.startDate,
        endDate: body.endDate,
        days: daysBetween(body.startDate, body.endDate),
        budget: round2(body.budget),
        level: body.level || 'P6',
        status: body.submit ? 'SUBMITTED' : 'DRAFT',
        overStandard: Boolean(body.overStandard),
        submittedAt: body.submit ? `${asOfDate} 10:00` : '',
        approvedBy: '',
        approvedAt: '',
        comment: '',
        tripNo: ''
      }
      state.requests.unshift(created)
      return created
    }
    const requestAction = pathname.match(new RegExp(`^${PREFIX}/requests/([^/]+)/(submit|approve|reject)$`))
    if (method === 'POST' && requestAction) {
      const record = findRequest(requestAction[1])
      const action = requestAction[2]
      if (action === 'submit') {
        if (record.status !== 'DRAFT') {
          throw fail(409, 'TRAVEL_REQUEST_STATE', '仅草稿状态的申请可提交审批')
        }
        record.status = 'SUBMITTED'
        record.submittedAt = `${asOfDate} 10:00`
        return record
      }
      if (record.status !== 'SUBMITTED') {
        throw fail(409, 'TRAVEL_REQUEST_STATE', '仅待审批申请可审批或驳回')
      }
      if (record.applicant === (body?.actor || DEFAULT_ACTOR)) {
        throw fail(403, 'TRAVEL_APPROVAL_SEPARATION', '审批分离：申请人不可审批本人出差申请')
      }
      if (action === 'approve') {
        record.status = 'APPROVED'
        record.approvedBy = body?.actor || DEFAULT_ACTOR
        record.approvedAt = `${asOfDate} 11:00`
        record.comment = body?.comment || ''
        record.tripNo = `TRIP-${record.startDate.replace(/-/g, '')}-${String(state.requests.indexOf(record) + 1).padStart(2, '0')}`
        return record
      }
      record.status = 'REJECTED'
      record.approvedBy = body?.actor || DEFAULT_ACTOR
      record.approvedAt = `${asOfDate} 11:00`
      record.comment = body?.comment || '不符合差旅标准'
      return record
    }
    if (method === 'GET' && pathname === `${PREFIX}/standards`) {
      let items = state.standards.slice()
      if (query.level && query.level !== 'ALL') {
        items = items.filter(item => item.level === query.level)
      }
      if (query.cityTier && query.cityTier !== 'ALL') {
        items = items.filter(item => item.cityTier === query.cityTier)
      }
      return {
        items,
        total: items.length,
        levels: TRAVEL_LEVELS,
        updatedAt: '2026-01-01',
        version: '2026 版差旅费用标准'
      }
    }
    if (method === 'GET' && pathname === `${PREFIX}/bookings`) {
      return listBookings(query)
    }
    const bookingAction = pathname.match(new RegExp(`^${PREFIX}/bookings/([^/]+)/(change|cancel)$`))
    if (method === 'POST' && bookingAction) {
      const record = findBooking(bookingAction[1])
      const action = bookingAction[2]
      if (record.status === 'USED' || record.status === 'CANCELLED') {
        throw fail(409, 'TRAVEL_BOOKING_STATE', '该预订已出行或已取消，无法变更')
      }
      if (action === 'change') {
        const previous = `${record.departDate} → ${record.returnDate}`
        record.status = 'CHANGED'
        record.changedFrom = previous
        record.departDate = body?.departDate || record.departDate
        record.returnDate = body?.returnDate || record.returnDate
        record.changeFee = round2(body?.changeFee ?? 200)
        record.amount = round2(record.amount + record.changeFee)
        record.reason = body?.reason || '行程调整'
        return record
      }
      record.status = 'CANCELLED'
      record.reason = body?.reason || '行程取消'
      record.refund = round2(record.amount * 0.8)
      return record
    }
    if (method === 'GET' && pathname === `${PREFIX}/reconciliations`) {
      return listReconciliations(query)
    }
    const reconAction = pathname.match(new RegExp(`^${PREFIX}/reconciliations/([^/]+)/write-back$`))
    if (method === 'POST' && reconAction) {
      const record = state.reconciliations.find(item => item.id === reconAction[1])
      if (!record) {
        throw fail(404, 'TRAVEL_RECON_NOT_FOUND', '对账单不存在')
      }
      if (record.status === 'WRITTEN_BACK') {
        throw fail(409, 'TRAVEL_RECON_STATE', '该期间对账单已回写报销，不可重复回写')
      }
      if (record.status === 'PENDING') {
        throw fail(409, 'TRAVEL_RECON_STATE', '对账单待确认，请先与商旅平台完成对账')
      }
      if (!body?.expenseReportNo) {
        throw fail(400, 'TRAVEL_RECON_INVALID', '请填写回写的费用报销单号')
      }
      record.status = 'WRITTEN_BACK'
      record.expenseReportNo = body.expenseReportNo
      record.writtenBackAt = `${asOfDate} 16:30`
      return record
    }
    throw fail(404, 'TRAVEL_NOT_FOUND', `未实现的商旅接口：${method} ${pathname}`)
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

export { createSeed as createTravelSeed, CURRENT_PERIOD as TRAVEL_CURRENT_PERIOD, AS_OF_DATE as TRAVEL_AS_OF_DATE }
