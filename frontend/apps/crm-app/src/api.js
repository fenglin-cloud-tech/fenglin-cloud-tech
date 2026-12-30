// 客户域应用数据访问：mock 开关、真实接口调用与集中适配层
// mock 默认开启；显式切换：VITE_CRM_MOCK=0、?crmMock=0、界面右上角开关（localStorage fl.crm.mock）
import { createMockTransport } from './mock/transport'
import {
  toAccount,
  toAccountPage,
  toAccountQuery,
  toAccountRequest,
  toActivityRequest,
  toAdvanceRequest,
  toAggregate,
  toAllocationRequest,
  toCampaign,
  toCampaignMember,
  toCampaignMemberRequest,
  toCampaignPage,
  toCampaignRequest,
  toCampaignRoi,
  toChannelInventoryPage,
  toChannelInventoryReport,
  toChannelOrder,
  toChannelOrderPage,
  toChannelPolicy,
  toChannelPortal,
  toContact,
  toContactRequest,
  toContract,
  toContractPage,
  toContractQuery,
  toContractRequest,
  toConvertRequest,
  toCoupon,
  toCouponPage,
  toCouponRequest,
  toDealer,
  toDealerApprovalRequest,
  toDealerCreateRequest,
  toDealerPage,
  toDealerQuery,
  toDealerRequest,
  toDispatchRequest,
  toInvoiceRequest,
  toLead,
  toLeadPage,
  toLeadQuery,
  toLeadRequest,
  toLevelRequest,
  toMember,
  toMemberPage,
  toMemberRequest,
  toMeta,
  toMetricRequest,
  toOpportunity,
  toOpportunityPage,
  toOpportunityQuery,
  toOpportunityRequest,
  toOrder,
  toOrderFromContractRequest,
  toOrderFromQuoteRequest,
  toOrderPage,
  toOrderQuery,
  toOrderRequest,
  toPaymentRequest,
  toPointsEntry,
  toPointsPage,
  toPointsRequest,
  toQuote,
  toQuotePage,
  toQuoteQuery,
  toQuoteRequest,
  toRebateRule,
  toRebateSettleRequest,
  toRebateStatementPage,
  toReceiveRequest,
  toReturnRequest,
  toSegment,
  toSegmentPage,
  toSegmentRequest,
  toServiceContractPage,
  toServiceCreateRequest,
  toServiceCompleteBody,
  toServiceDispatchBody,
  toServiceEngineer,
  toServiceFollowUpBody,
  toServiceFollowUpRequest,
  toServicePart,
  toServicePartBody,
  toServicePartRequest,
  toServicePartUsage,
  toServicePlan,
  toServiceQuery,
  toServiceRecordPage,
  toServiceRequest,
  toServiceRequestDetail,
  toServiceRequestPage,
  toServiceRequestRequest,
  toServiceResolveRequest,
  toShipmentRequest,
  toTimeline
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.crm.mock'

// 后端 /api/crm/meta 未就绪时的兜底选项，与契约枚举一致
const REAL_META = {
  owners: [],
  industries: ['MANUFACTURE', 'IT', 'FINANCE', 'MEDICAL', 'EDUCATION', 'ENERGY', 'RETAIL', 'LOGISTICS', 'REAL_ESTATE', 'GOVERNMENT'],
  taxRates: [0.13, 0.09, 0.06, 0.03]
}

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_CRM_MOCK
  if (env === '0' || env === 'false') {
    return false
  }
  if (env === '1' || env === 'true') {
    return true
  }
  if (typeof window === 'undefined') {
    return true
  }
  try {
    const search = new URLSearchParams(window.location.search)
    const flag = search.get('crmMock') ?? search.get('mock')
    if (flag === '0' || flag === 'false') {
      return false
    }
    if (flag === '1' || flag === 'true') {
      return true
    }
    const stored = window.localStorage.getItem(MOCK_STORAGE_KEY)
    if (stored === '0') {
      return false
    }
    if (stored === '1') {
      return true
    }
  } catch {
    return true
  }
  // 未显式指定时：工作台嵌入且已有登录态 → 真实接口；独立预览无令牌 → 演示数据
  return !hasToken
}

export function persistMockEnabled(enabled) {
  try {
    window.localStorage.setItem(MOCK_STORAGE_KEY, enabled ? '1' : '0')
  } catch {
    // 隐私模式下忽略
  }
}

function withQuery(path, params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '' && value !== 'ALL') {
      search.append(key, value)
    }
  })
  const text = search.toString()
  return text ? `${path}?${text}` : path
}

function unwrap(payload) {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return payload.data
  }
  return payload
}

export function createApi({
  token,
  tenantId,
  userName = '',
  apiBase = BASE,
  mock = isMockEnabled(),
  transport
} = {}) {
  const mockTransport = mock ? (transport || createMockTransport()) : null

  async function request(path, { method = 'GET', body } = {}) {
    if (mockTransport && mockTransport.handles(path)) {
      return mockTransport.handle(path, { method, body, actor: userName })
    }
    const headers = { 'Content-Type': 'application/json' }
    if (token) {
      headers.Authorization = `Bearer ${token}`
    }
    if (tenantId) {
      headers['X-FL-Tenant-Id'] = tenantId
    }
    const response = await fetch(`${apiBase}${withApiVersion(path)}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
    const text = await response.text()
    let payload = null
    try {
      payload = text ? JSON.parse(text) : null
    } catch {
      payload = null
    }
    if (!response.ok) {
      const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
      error.code = payload?.code
      error.status = response.status
      throw error
    }
    if (payload === null && text) {
      throw new Error('客户域接口返回非 JSON 数据，请确认网关与 /api/crm 服务已就绪')
    }
    return unwrap(payload)
  }

  // mock 传输层直接返回视图模型；真实模式统一经 backend.js 适配
  async function call(path, options, adapter) {
    const data = await request(path, options)
    return mock ? data : (adapter ? adapter(data) : data)
  }

  /** 360 聚合：契约未提供 /360 时按 REST 约定回退为四域并行组装 */
  async function realAggregate(accountId) {
    try {
      return toAggregate(await request(`/api/crm/accounts/${accountId}/360`))
    } catch (error) {
      if (![404, 405, 501].includes(error.status)) {
        throw error
      }
    }
    const [opportunities, quotes, contracts] = await Promise.all([
      request(withQuery('/api/crm/opportunities', { accountId, pageSize: 100 })),
      request(withQuery('/api/crm/quotes', { accountId, pageSize: 100 })),
      request(withQuery('/api/crm/contracts', { accountId, pageSize: 100 }))
    ])
    const opportunityList = toOpportunityPage(opportunities).items
    const quoteList = toQuotePage(quotes).items
    const contractList = toContractPage(contracts).items
    const open = opportunityList.filter(item => item.isOpen)
    const round = value => Math.round(value * 100) / 100
    return {
      accountId,
      summary: {
        openOpportunityCount: open.length,
        pipelineAmount: round(open.reduce((total, item) => total + item.amount, 0)),
        weightedAmount: round(open.reduce((total, item) => total + item.weightedAmount, 0)),
        quoteCount: quoteList.length,
        quoteAmount: round(quoteList.reduce((total, item) => total + item.amount, 0)),
        contractCount: contractList.length,
        contractAmount: round(contractList.reduce((total, item) => total + item.amount, 0)),
        invoiceCount: 0,
        invoicedAmount: 0,
        unpaidAmount: 0,
        overdueCount: 0,
        lastActivityAt: ''
      },
      opportunities: opportunityList.slice(0, 6),
      quotes: quoteList.slice(0, 6),
      contracts: contractList.slice(0, 6),
      invoices: []
    }
  }

  // 真实模式：契约无全局活动接口，按客户列表聚合最近活动
  async function realActivities({ limit = 60, type } = {}) {
    const page = toAccountPage(await request(withQuery('/api/crm/accounts', { size: 100 })))
    const batches = await Promise.all(page.items.map(item =>
      request(withQuery(`/api/crm/accounts/${item.id}/activities`, { limit: 20 }))
        .then(payload => toTimeline(payload).map(entry => ({ ...entry, accountName: item.name })))
        .catch(() => [])))
    return batches.flat()
      .filter(entry => !type || type === 'ALL' || entry.type === type)
      .sort((left, right) => String(right.at).localeCompare(String(left.at)))
      .slice(0, limit)
  }

  // ---------------------------------------------------------------- 售后服务与工单（真实模式）

  // 契约无备件目录：优先取 SCM 实时库存（备件引用 SCM 库存），无权限时退化为已领用备件
  async function realServiceParts() {
    const map = new Map()
    try {
      const page = await request(withQuery('/api/scm/stocks', { page: 1, size: 500 }))
      ;(page.items || []).forEach(item => {
        const key = item.materialCode || item.materialId
        if (!key) {
          return
        }
        if (!map.has(key)) {
          map.set(key, {
            id: item.materialId,
            no: key,
            name: item.materialName,
            unit: item.unit,
            warehouse: item.warehouseName,
            unitPrice: item.avgCost,
            stock: 0,
            safetyStock: 0
          })
        }
        map.get(key).stock += Number(item.availableQuantity || 0)
      })
    } catch {
      const page = await request(withQuery('/api/crm/service-requests', { page: 1, size: 50 }))
      ;(page.items || []).forEach(record => (record.parts || []).forEach(part => {
        const key = part.materialCode
        if (key && !map.has(key)) {
          map.set(key, {
            id: part.materialCode,
            no: key,
            name: part.materialName,
            unit: part.unit,
            warehouse: part.warehouseId,
            unitPrice: part.unitPrice,
            stock: 0,
            safetyStock: 0
          })
        }
      }))
    }
    return [...map.values()]
  }

  async function realServicePartUsages(params = {}) {
    const page = await request(withQuery('/api/crm/service-requests', {
      page: 1,
      size: 50,
      keyword: params.keyword
    }))
    const rows = []
    ;(page.items || []).forEach(record => (record.parts || []).forEach(part => rows.push({
      ...part,
      requestNo: record.requestNo,
      operator: record.engineerName || record.createdBy
    })))
    return { items: rows.map(toServicePartUsage), total: rows.length, summary: null }
  }

  async function realServiceRecords(params = {}) {
    const page = await request(withQuery('/api/crm/service-requests', {
      page: 1,
      size: 100,
      status: params.status && params.status !== 'ALL' ? params.status : undefined,
      keyword: params.keyword
    }))
    const rows = (page.items || []).filter(item =>
      ['COMPLETED', 'FOLLOW_UP', 'CLOSED'].includes(item.status))
    return toServiceRecordPage({ items: rows, total: rows.length })
  }

  // ---------------------------------------------------------------- 渠道与经销（真实模式）

  async function realApproveDealer(id, body = {}) {
    const approved = String(body.decision || 'APPROVE').toUpperCase().startsWith('APPROVE')
    const path = `/api/crm/channel/dealers/${id}/${approved ? 'approve' : 'reject'}`
    const payload = approved
      ? { remark: body.comment || '' }
      : { reason: body.comment || '资质不符合准入要求' }
    return toDealer(await request(path, { method: 'POST', body: payload }))
  }

  // 契约按“结算单级”结算：前端批量勾选逐单调用
  async function realSettleRebates(body = {}) {
    const ids = Array.isArray(body.statementIds)
      ? body.statementIds : [body.statementId].filter(Boolean)
    if (!ids.length) {
      throw new Error('请选择待结算的返利结算单')
    }
    const items = []
    for (const id of ids) {
      items.push(await request(`/api/crm/channel/rebate-settlements/${id}/settle`, {
        method: 'POST',
        body: {}
      }))
    }
    return toRebateStatementPage({ items, total: items.length })
  }

  // 契约返回按产品行的库存上报：按经销商 + 上报日期聚合为报表视图
  async function realChannelInventory(params = {}) {
    const rows = await request(withQuery('/api/crm/channel/inventory-reports', {
      dealerId: params.dealerId,
      limit: 200
    }))
    const groups = new Map()
    ;(rows || []).forEach(item => {
      const key = `${item.dealerId}|${item.reportDate}`
      if (!groups.has(key)) {
        groups.set(key, {
          id: item.reportNo || key,
          reportDate: item.reportDate,
          dealerId: item.dealerId,
          dealerName: item.dealerName,
          reportedAt: item.createdAt,
          status: 'SUBMITTED',
          items: []
        })
      }
      groups.get(key).items.push({
        sku: item.productCode,
        name: item.productName,
        quantity: item.quantityOnHand,
        value: 0
      })
    })
    const items = [...groups.values()].map(group => ({
      ...group,
      skuCount: group.items.length,
      totalQuantity: group.items.reduce((total, item) => total + Number(item.quantity || 0), 0),
      totalValue: 0
    }))
    return toChannelInventoryPage({ items, total: items.length })
  }

  // 契约按单个经销商返回门户数据：取首个合作中经销商组装门户视图
  async function realChannelPortal() {
    const page = await request(withQuery('/api/crm/channel/dealers', {
      status: 'ACTIVE',
      page: 1,
      size: 20
    }))
    const dealer = (page.items || [])[0]
    if (!dealer) {
      throw new Error('暂无合作中的经销商')
    }
    const portal = await request(`/api/crm/channel/dealers/${dealer.id}/portal`)
    return toChannelPortal({
      summary: {
        dealers: page.total,
        activeDealers: page.total,
        monthlySales: portal.orderAmount,
        rebatePending: portal.pendingRebate,
        inventoryValue: 0
      },
      dealers: [{
        dealerId: dealer.id,
        dealerName: dealer.name,
        level: dealer.level,
        monthlyOrders: portal.orderCount,
        monthlySales: portal.orderAmount,
        rebatePending: portal.pendingRebate,
        status: dealer.status
      }]
    })
  }

  return {
    mock,

    meta: () => (mock
      ? call('/api/crm/meta', {}, toMeta)
      // 契约未提供 /meta：真实模式直接使用与契约枚举一致的兜底选项
      : Promise.resolve(REAL_META)),

    // 客户 360
    accounts: params => call(
      withQuery('/api/crm/accounts', mock ? params : toAccountQuery(params)),
      {},
      toAccountPage
    ),
    account: id => call(`/api/crm/accounts/${id}`, {}, toAccount),
    createAccount: async body => {
      if (mock) {
        return call('/api/crm/accounts', { method: 'POST', body }, toAccount)
      }
      const created = toAccount(await request('/api/crm/accounts', {
        method: 'POST', body: toAccountRequest(body)
      }))
      // 契约 AccountRequest 不含联系人，建档后按联系人列表补建
      if (created.id && Array.isArray(body.contacts) && body.contacts.length) {
        await Promise.all(body.contacts.map(contact =>
          request(`/api/crm/accounts/${created.id}/contacts`, {
            method: 'POST', body: toContactRequest(contact)
          }).catch(() => null)))
      }
      return created
    },
    updateAccount: (id, body) => call(
      `/api/crm/accounts/${id}`,
      { method: 'PUT', body: mock ? body : toAccountRequest(body) },
      toAccount
    ),
    contacts: accountId => call(
      `/api/crm/accounts/${accountId}/contacts`,
      {},
      payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toContact)
    ),
    createContact: (accountId, body) => call(
      `/api/crm/accounts/${accountId}/contacts`,
      { method: 'POST', body: mock ? body : toContactRequest(body) },
      toContact
    ),
    updateTags: (accountId, tags) => (mock
      ? call(`/api/crm/accounts/${accountId}/tags`, { method: 'PUT', body: { tags } },
        payload => payload || tags)
      : call(`/api/crm/accounts/${accountId}`, { method: 'PUT', body: { tags } }, toAccount)
        .then(account => account.tags || tags)),
    createActivity: (accountId, body) => call(
      `/api/crm/accounts/${accountId}/activities`,
      { method: 'POST', body: mock ? body : toActivityRequest(body) },
      payload => payload
    ),
    timeline: accountId => (mock
      ? call(`/api/crm/accounts/${accountId}/timeline`, {}, toTimeline)
      : call(withQuery(`/api/crm/accounts/${accountId}/activities`, { limit: 50 }), {}, toTimeline)),
    account360: accountId => (mock
      ? call(`/api/crm/accounts/${accountId}/360`, {}, toAggregate)
      : realAggregate(accountId)),
    activities: params => (mock
      ? call(withQuery('/api/crm/activities', params), {}, toTimeline)
      : realActivities(params)),

    // 线索与商机
    leads: params => call(
      withQuery('/api/crm/leads', mock ? params : toLeadQuery(params)),
      {},
      toLeadPage
    ),
    lead: id => call(`/api/crm/leads/${id}`, {}, toLead),
    createLead: body => call(
      '/api/crm/leads',
      { method: 'POST', body: mock ? body : toLeadRequest(body) },
      toLead
    ),
    updateLead: (id, body) => call(
      `/api/crm/leads/${id}`,
      { method: 'PUT', body: mock ? body : toLeadRequest(body) },
      toLead
    ),
    convertLead: (id, body) => call(
      `/api/crm/leads/${id}/convert`,
      { method: 'POST', body: mock ? body : toConvertRequest(body) },
      payload => (payload.lead
        ? { lead: toLead(payload.lead), account: toAccount(payload.account || {}) }
        : {
            // 契约 Conversion：{ leadId, leadNo, leadStatus, account, opportunity }
            lead: toLead({
              id: payload.leadId,
              leadNo: payload.leadNo,
              status: payload.leadStatus
            }),
            account: toAccount(payload.account || {}),
            opportunity: toOpportunity(payload.opportunity || {})
          })
    ),
    closeLead: (id, body) => call(
      mock ? `/api/crm/leads/${id}/close` : `/api/crm/leads/${id}/invalid`,
      { method: 'POST', body },
      toLead
    ),
    opportunities: params => call(
      withQuery('/api/crm/opportunities', mock ? params : toOpportunityQuery(params)),
      {},
      toOpportunityPage
    ),
    opportunity: id => call(`/api/crm/opportunities/${id}`, {}, toOpportunity),
    createOpportunity: body => call(
      '/api/crm/opportunities',
      { method: 'POST', body: mock ? body : toOpportunityRequest(body) },
      toOpportunity
    ),
    updateOpportunity: (id, body) => call(
      `/api/crm/opportunities/${id}`,
      { method: 'PUT', body: mock ? body : toOpportunityRequest(body) },
      toOpportunity
    ),
    advanceOpportunity: (id, body) => call(
      `/api/crm/opportunities/${id}/advance`,
      { method: 'POST', body: mock ? body : toAdvanceRequest(body?.stage) },
      toOpportunity
    ),
    closeOpportunity: (id, body) => {
      if (mock) {
        return call(`/api/crm/opportunities/${id}/close`, { method: 'POST', body }, toOpportunity)
      }
      // 契约以 win / lose 两个动作接口记录赢输原因
      const win = body?.result === 'WON'
      return call(
        `/api/crm/opportunities/${id}/${win ? 'win' : 'lose'}`,
        { method: 'POST', body: win ? { winReason: body.reason } : { lossReason: body.reason } },
        toOpportunity
      )
    },
    addCompetitor: (id, body) => {
      if (mock) {
        return call(`/api/crm/opportunities/${id}/competitors`, { method: 'POST', body }, toOpportunity)
      }
      // 契约仅提供商机 competitor 文本字段，按「名称（威胁）：备注」合并写入
      const text = [body?.name, body?.threat ? `威胁 ${body.threat}` : '', body?.note]
        .filter(Boolean).join(' · ')
      return call(`/api/crm/opportunities/${id}`, { method: 'PUT', body: { competitor: text } },
        toOpportunity)
    },

    // 报价与销售合同
    quotes: params => call(
      withQuery('/api/crm/quotes', mock ? params : toQuoteQuery(params)),
      {},
      toQuotePage
    ),
    quote: id => call(`/api/crm/quotes/${id}`, {}, toQuote),
    createQuote: body => call(
      '/api/crm/quotes',
      { method: 'POST', body: mock ? body : toQuoteRequest(body) },
      toQuote
    ),
    createQuoteVersion: (id, body) => call(
      `/api/crm/quotes/${id}/versions`,
      { method: 'POST', body: mock ? body : undefined },
      toQuote
    ),
    submitQuote: id => call(
      `/api/crm/quotes/${id}/submit`,
      { method: 'POST', body: {} },
      toQuote
    ),
    approveQuote: (id, body) => {
      if (mock) {
        return call(`/api/crm/quotes/${id}/approve`, { method: 'POST', body }, toQuote)
      }
      // 契约以 approve / reject 两个动作接口表达审批结论（视图 decision 为 APPROVE/REJECT）
      const approved = !String(body?.decision || 'APPROVE').toUpperCase().startsWith('REJECT')
      return call(
        `/api/crm/quotes/${id}/${approved ? 'approve' : 'reject'}`,
        { method: 'POST', body: approved ? { comment: body?.comment } : { reason: body?.comment } },
        toQuote
      )
    },
    convertQuote: (id, body) => call(
      `/api/crm/quotes/${id}/convert`,
      { method: 'POST', body: mock ? body : toContractRequest(body) },
      toContract
    ),
    contracts: params => call(
      withQuery('/api/crm/contracts', mock ? params : toContractQuery(params)),
      {},
      toContractPage
    ),
    contract: id => call(`/api/crm/contracts/${id}`, {}, toContract),
    createContract: body => call(
      '/api/crm/contracts',
      { method: 'POST', body: mock ? body : toContractRequest(body) },
      toContract
    ),
    submitContract: id => call(
      `/api/crm/contracts/${id}/submit`,
      { method: 'POST', body: {} },
      toContract
    ),
    signContract: (id, body) => call(
      `/api/crm/contracts/${id}/sign`,
      {
        method: 'POST',
        // 契约签署仅接收备注；客户签署人作为备注内容留痕
        body: mock ? body : (body?.clientSigner ? { comment: `客户签署人：${body.clientSigner}` } : {})
      },
      toContract
    ),
    closeContract: id => {
      if (mock) {
        return call(`/api/crm/contracts/${id}/close`, { method: 'POST', body: {} }, toContract)
      }
      // 契约以 complete（履约完成）/ terminate（提前终止）表达关闭
      return call(`/api/crm/contracts/${id}/complete`, { method: 'POST', body: {} }, toContract)
        .catch(error => {
          if (error.status !== 409) {
            throw error
          }
          return call(`/api/crm/contracts/${id}/terminate`, {
            method: 'POST', body: { reason: '手动关闭合同' }
          }, toContract)
        })
    },

    // 订单与履约
    orders: params => call(
      withQuery('/api/crm/orders', mock ? params : toOrderQuery(params)),
      {},
      toOrderPage
    ),
    order: id => call(`/api/crm/orders/${id}`, {}, toOrder),
    createOrder: body => call(
      '/api/crm/orders',
      { method: 'POST', body: mock ? body : toOrderRequest(body) },
      toOrder
    ),
    // 契约以 POST /orders + quoteId / contractId 表达「报价/合同转入」
    createOrderFromQuote: body => call(
      '/api/crm/orders',
      { method: 'POST', body: mock ? body : toOrderFromQuoteRequest(body) },
      toOrder
    ),
    createOrderFromContract: body => call(
      '/api/crm/orders',
      { method: 'POST', body: mock ? body : toOrderFromContractRequest(body) },
      toOrder
    ),
    confirmOrder: id => call(
      `/api/crm/orders/${id}/confirm`,
      { method: 'POST', body: {} },
      toOrder
    ),
    allocateOrder: (id, body = {}) => call(
      `/api/crm/orders/${id}/allocate`,
      { method: 'POST', body: mock ? body : toAllocationRequest(body) },
      toOrder
    ),
    shipOrder: (id, body) => call(
      `/api/crm/orders/${id}/ship`,
      { method: 'POST', body: mock ? body : toShipmentRequest(body) },
      toOrder
    ),
    receiveOrder: (id, body) => call(
      `/api/crm/orders/${id}/receive`,
      { method: 'POST', body: mock ? body : toReceiveRequest(body) },
      toOrder
    ),
    returnOrder: (id, body) => call(
      `/api/crm/orders/${id}/returns`,
      { method: 'POST', body: mock ? body : toReturnRequest(body) },
      toOrder
    ),
    registerOrderPayment: (id, body) => call(
      `/api/crm/orders/${id}/payments`,
      { method: 'POST', body: mock ? body : toPaymentRequest(body) },
      toOrder
    ),
    // 契约无「候选发票」接口：真实模式直接展示订单已关联发票，新增关联走 /invoices 登记
    orderInvoiceCandidates: async id => {
      if (mock) {
        return call(`/api/crm/orders/${id}/invoice-candidates`, {},
          payload => (Array.isArray(payload) ? payload : (payload?.items || [])))
      }
      const detail = toOrder(await request(`/api/crm/orders/${id}`))
      return detail.invoices
    },
    linkOrderInvoices: (id, invoice) => call(
      `/api/crm/orders/${id}/invoices`,
      { method: 'POST', body: mock ? invoice : toInvoiceRequest(invoice) },
      toOrder
    ),

    // 会员与营销
    memberLevels: () => call('/api/crm/member-levels', {}, payload => (Array.isArray(payload) ? payload : [])),
    members: params => call(
      withQuery('/api/crm/members', mock ? params : {
        ...params,
        levelCode: params?.level && params.level !== 'ALL' ? params.level : undefined
      }),
      {},
      toMemberPage
    ),
    member: id => call(`/api/crm/members/${id}`, {}, toMember),
    createMember: body => call(
      '/api/crm/members',
      { method: 'POST', body: mock ? body : toMemberRequest(body) },
      toMember
    ),
    updateMember: (id, body) => call(
      `/api/crm/members/${id}`,
      { method: 'PUT', body: mock ? body : toMemberRequest(body) },
      toMember
    ),
    adjustMemberPoints: (id, body) => call(
      `/api/crm/members/${id}/points`,
      { method: 'POST', body: mock ? body : toPointsRequest(body) },
      payload => (mock
        ? payload
        : {
            member: toMember(payload),
            entry: null
          })
    ),
    changeMemberLevel: (id, body) => call(
      `/api/crm/members/${id}/level`,
      { method: 'POST', body: mock ? body : toLevelRequest(body) },
      toMember
    ),
    memberPointsLedger: (id, limit = 50) => call(
      withQuery(`/api/crm/members/${id}/points/ledger`, { limit }),
      {},
      payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toPointsEntry)
    ),
    // 契约无全局积分台账：真实模式按会员聚合台账后本地分页
    points: async params => {
      if (mock) {
        return call(withQuery('/api/crm/points', params), {}, toPointsPage)
      }
      const memberPage = toMemberPage(await request(withQuery('/api/crm/members', { page: '1', size: '100' })))
      const batches = await Promise.all(memberPage.items.map(item =>
        request(withQuery(`/api/crm/members/${item.id}/points/ledger`, { limit: 100 }))
          .then(payload => (Array.isArray(payload) ? payload : (payload?.items || []))
            .map(entry => toPointsEntry({ ...entry, memberName: item.name, memberNo: item.no })))
          .catch(() => [])))
      const keyword = String(params?.keyword || '').trim()
      const type = params?.type && params.type !== 'ALL' ? params.type : ''
      const rows = batches.flat()
        .filter(entry => !type || entry.type === type)
        .filter(entry => !keyword
          || `${entry.memberName}${entry.memberNo || ''}${entry.source}${entry.note}`.includes(keyword))
        .sort((left, right) => String(right.at).localeCompare(String(left.at)))
      const page = Number(params?.page || 1)
      const size = Number(params?.size || 10)
      const items = rows.slice((page - 1) * size, page * size)
      return {
        items,
        total: rows.length,
        page,
        size,
        summary: {
          total: rows.length,
          earn: rows.filter(item => item.type === 'EARN').reduce((total, item) => total + Math.abs(item.points), 0),
          redeem: rows.filter(item => item.type === 'REDEEM').reduce((total, item) => total + Math.abs(item.points), 0),
          adjust: rows.filter(item => item.type === 'ADJUST').reduce((total, item) => total + item.points, 0),
          expire: rows.filter(item => item.type === 'EXPIRE').reduce((total, item) => total + Math.abs(item.points), 0),
          net: rows.reduce((total, item) => total + item.points, 0)
        }
      }
    },
    coupons: params => call(
      withQuery('/api/crm/coupons', params),
      {},
      toCouponPage
    ),
    createCoupon: body => call(
      '/api/crm/coupons',
      { method: 'POST', body: mock ? body : toCouponRequest(body) },
      toCoupon
    ),
    redeemCoupon: id => call(`/api/crm/coupons/${id}/redeem`, { method: 'POST', body: {} }, toCoupon),
    campaigns: params => call(
      withQuery('/api/crm/campaigns', params),
      {},
      toCampaignPage
    ),
    campaign: id => call(`/api/crm/campaigns/${id}`, {}, toCampaign),
    createCampaign: body => call(
      '/api/crm/campaigns',
      { method: 'POST', body: mock ? body : toCampaignRequest(body) },
      toCampaign
    ),
    // 契约活动状态机只有 DRAFT → LAUNCHED → COMPLETED / CANCELLED，启动走 /launch
    updateCampaignStatus: (id, status) => call(
      status === 'LAUNCHED'
        ? `/api/crm/campaigns/${id}/launch`
        : `/api/crm/campaigns/${id}/status`,
      { method: 'POST', body: mock ? { status } : {} },
      toCampaign
    ),
    campaignMembers: id => call(
      `/api/crm/campaigns/${id}/members`,
      {},
      payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toCampaignMember)
    ),
    addCampaignMember: (id, body) => call(
      `/api/crm/campaigns/${id}/members`,
      { method: 'POST', body: mock ? body : toCampaignMemberRequest(body) },
      toCampaignMember
    ),
    campaignRoi: id => call(`/api/crm/campaigns/${id}/roi`, {}, toCampaignRoi),
    recordCampaignMetric: (id, body) => call(
      `/api/crm/campaigns/${id}/metrics`,
      { method: 'POST', body: mock ? body : toMetricRequest(body) },
      payload => payload
    ),
    segments: params => call(
      withQuery('/api/crm/segments', params),
      {},
      toSegmentPage
    ),
    segment: id => call(`/api/crm/segments/${id}`, {}, toSegment),
    createSegment: body => call(
      '/api/crm/segments',
      { method: 'POST', body: mock ? body : toSegmentRequest(body) },
      toSegment
    ),

    // 售后服务与工单：真实模式命中契约 /api/crm/service-requests、/service-engineers 等
    serviceRequests: params => call(
      mock
        ? withQuery('/api/crm/service/requests', params)
        : withQuery('/api/crm/service-requests', toServiceQuery(params)),
      {},
      toServiceRequestPage
    ),
    serviceRequest: id => call(
      mock ? `/api/crm/service/requests/${id}` : `/api/crm/service-requests/${id}`,
      {},
      toServiceRequestDetail
    ),
    createServiceRequest: body => call(
      mock ? '/api/crm/service/requests' : '/api/crm/service-requests',
      { method: 'POST', body: mock ? body : toServiceCreateRequest(body) },
      toServiceRequest
    ),
    dispatchServiceRequest: (id, body) => call(
      mock ? `/api/crm/service/requests/${id}/dispatch` : `/api/crm/service-requests/${id}/dispatch`,
      { method: 'POST', body: mock ? body : toServiceDispatchBody(body) },
      toServiceRequest
    ),
    startServiceRequest: id => call(
      mock ? `/api/crm/service/requests/${id}/start` : `/api/crm/service-requests/${id}/start`,
      { method: 'POST', body: {} },
      toServiceRequest
    ),
    resolveServiceRequest: (id, body) => call(
      mock ? `/api/crm/service/requests/${id}/resolve` : `/api/crm/service-requests/${id}/complete`,
      { method: 'POST', body: mock ? body : toServiceCompleteBody(body) },
      toServiceRequest
    ),
    escalateServiceRequest: (id) => call(
      mock ? `/api/crm/service/requests/${id}/escalate` : `/api/crm/service-requests/${id}/escalate`,
      { method: 'POST', body: {} },
      toServiceRequest
    ),
    closeServiceRequest: id => call(
      mock ? `/api/crm/service/requests/${id}/close` : `/api/crm/service-requests/${id}/close`,
      { method: 'POST', body: {} },
      toServiceRequest
    ),
    issueServicePart: (id, body) => call(
      mock ? `/api/crm/service/requests/${id}/parts` : `/api/crm/service-requests/${id}/parts`,
      { method: 'POST', body: mock ? body : toServicePartBody(body) },
      toServiceRequestDetail
    ),
    followUpServiceRequest: (id, body) => call(
      mock ? `/api/crm/service/requests/${id}/follow-ups` : `/api/crm/service-requests/${id}/follow-ups`,
      { method: 'POST', body: mock ? body : toServiceFollowUpBody(body) },
      toServiceRequestDetail
    ),
    serviceEngineers: () => call(
      mock ? '/api/crm/service/engineers' : '/api/crm/service-engineers',
      {},
      payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toServiceEngineer)
    ),
    serviceParts: () => (mock
      ? call('/api/crm/service/parts', {},
        payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toServicePart))
      : realServiceParts().then(rows => rows.map(toServicePart))),
    servicePartUsages: params => (mock
      ? call(withQuery('/api/crm/service/part-usages', params), {},
        payload => {
          const rows = (Array.isArray(payload) ? payload : (payload?.items || [])).map(toServicePartUsage)
          return { items: rows, total: payload?.total ?? rows.length, summary: payload?.summary || null }
        })
      : realServicePartUsages(params)),
    serviceRecords: params => (mock
      ? call(withQuery('/api/crm/service/records', params), {}, toServiceRecordPage)
      : realServiceRecords(params)),
    serviceContracts: params => call(
      mock ? withQuery('/api/crm/service/contracts', params)
        : withQuery('/api/crm/service-contracts', { page: params.page, size: params.size,
          keyword: params.keyword, status: params.status && params.status !== 'ALL' ? params.status : undefined }),
      {},
      toServiceContractPage
    ),
    servicePlans: params => call(
      mock ? withQuery('/api/crm/service/plans', params)
        : withQuery('/api/crm/maintenance-plans', { keyword: params.keyword }),
      {},
      payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toServicePlan)
    ),

    // 渠道与经销：真实模式命中契约 /api/crm/channel/**
    dealers: params => call(
      withQuery('/api/crm/channel/dealers', mock ? params : toDealerQuery(params)),
      {},
      toDealerPage
    ),
    dealer: id => call(`/api/crm/channel/dealers/${id}`, {}, toDealer),
    createDealer: body => call(
      '/api/crm/channel/dealers',
      { method: 'POST', body: mock ? body : toDealerCreateRequest(body) },
      toDealer
    ),
    approveDealer: (id, body) => (mock
      ? call(`/api/crm/channel/dealers/${id}/approve`,
        { method: 'POST', body: mock ? body : toDealerApprovalRequest(body) }, toDealer)
      : realApproveDealer(id, body)),
    channelPolicies: () => call(
      '/api/crm/channel/policies',
      {},
      payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toChannelPolicy)
    ),
    rebateRules: () => call(
      '/api/crm/channel/rebate-rules',
      {},
      payload => (Array.isArray(payload) ? payload : (payload?.items || [])).map(toRebateRule)
    ),
    rebateStatements: params => call(
      withQuery(mock ? '/api/crm/channel/rebates' : '/api/crm/channel/rebate-settlements', {
        keyword: params.keyword,
        status: params.status && params.status !== 'ALL' ? params.status : undefined,
        dealerId: params.dealerId,
        page: params.page,
        size: params.size
      }),
      {},
      toRebateStatementPage
    ),
    settleRebates: body => (mock
      ? call('/api/crm/channel/rebates/settle',
        { method: 'POST', body: mock ? body : toRebateSettleRequest(body) },
        payload => (mock ? payload : toRebateStatementPage(payload)))
      : realSettleRebates(body)),
    channelOrders: params => call(
      withQuery('/api/crm/channel/orders', {
        keyword: params.keyword,
        status: params.status && params.status !== 'ALL' ? params.status : undefined,
        dealerId: params.dealerId,
        page: params.page,
        size: params.size
      }),
      {},
      toChannelOrderPage
    ),
    confirmChannelOrder: id => call(
      `/api/crm/channel/orders/${id}/confirm`,
      { method: 'POST', body: {} },
      toChannelOrder
    ),
    channelInventory: params => (mock
      ? call(withQuery('/api/crm/channel/inventory', params), {}, toChannelInventoryPage)
      : realChannelInventory(params)),
    confirmChannelInventory: id => (mock
      ? call(`/api/crm/channel/inventory/${id}/confirm`, { method: 'POST', body: {} },
        toChannelInventoryReport)
      : Promise.resolve({ id })),
    channelPortal: () => (mock
      ? call('/api/crm/channel/portal', {}, toChannelPortal)
      : realChannelPortal())
  }
}

