import { createMockTransport } from './mock/transport'
import { createArMockTransport } from './ar/mock'
import { createApMockTransport } from './ap/mock'
import { createBudgetMockTransport } from './budget/mock'
import { createTaxMockTransport } from './tax/mock'
import { createTravelMockTransport } from './travel/mock'
import {
  toTravelBooking,
  toTravelBookings,
  toTravelDashboard,
  toTravelReconciliation,
  toTravelReconciliations,
  toTravelRequest,
  toTravelRequestCreate,
  toTravelRequests,
  toTravelStandards
} from './travel/backend'
import { createTreasuryMockTransport } from './treasury/mock'
import {
  toTreasuryAccounts,
  toTreasuryBill,
  toTreasuryBills,
  toTreasuryDashboard,
  toTreasuryInstruction,
  toTreasuryInstructionCreate,
  toTreasuryInstructions,
  toTreasuryPlan,
  toTreasuryPlans,
  toTreasuryPositions,
  toTreasurySweep
} from './treasury/backend'
import { createConsolidationMockTransport } from './consolidation/mock'
import {
  toConsolidationStructure,
  toDisclosureFromRun,
  toEliminationEntries,
  toIntercompanyTransaction,
  toIntercompanyTransactions,
  toRunEliminations,
  toStatementsFromRun
} from './consolidation/backend'
import {
  budgetCurrentIds,
  toBudgetChecksFromReport,
  toBudgetDashboardFromBudgets,
  toBudgetModelFromBudgets,
  toBudgetModelsFromBudgets,
  toBudgetVersionDetail,
  toBudgetVersionsFromBudgets,
  toBudgetVarianceFromReport,
  toBudgetLinesRequest
} from './budget/backend'
import {
  taxInvoiceSummary,
  toTaxCitFrom,
  toTaxDashboardFrom,
  toTaxInvoice,
  toTaxInvoices,
  toTaxInvoiceRequest,
  toTaxLedgerReport,
  toTaxPayment,
  toTaxPaymentCreateRequest,
  toTaxPaymentsFromPage,
  toTaxPeriods,
  toTaxRate,
  toTaxRates,
  toTaxRateRequest,
  toTaxSummaries,
  toTaxSummaryView,
  toTaxSurtaxFrom,
  toTaxVatSummaryFrom
} from './tax/backend'
import {
  toAging as toArAging,
  toCollectionList as toArCollectionList,
  toCustomer as toArCustomer,
  toCustomerPage as toArCustomerPage,
  toCustomerRequest as toArCustomerRequest,
  toCustomerUpdate as toArCustomerUpdate,
  toDashboard as toArDashboard,
  toDunningRequest as toArDunningRequest,
  toInvoice as toArInvoice,
  toInvoiceDetail as toArInvoiceDetail,
  toInvoicePage as toArInvoicePage,
  toInvoiceQuery as toArInvoiceQuery,
  toInvoiceRequest as toArInvoiceRequest,
  toPartnerQuery as toArPartnerQuery,
  toReceipt as toArReceipt,
  toReceiptPage as toArReceiptPage,
  toReceiptQuery as toArReceiptQuery,
  toReceiptRequest as toArReceiptRequest,
  toWriteOffRequest as toArWriteOffRequest
} from './ar/backend'
import {
  toAging as toApAging,
  toDashboard as toApDashboard,
  toInvoice as toApInvoice,
  toInvoiceDetail as toApInvoiceDetail,
  toInvoicePage as toApInvoicePage,
  toInvoiceQuery as toApInvoiceQuery,
  toInvoiceRequest as toApInvoiceRequest,
  toPartnerQuery as toApPartnerQuery,
  toPayment as toApPayment,
  toPaymentPage as toApPaymentPage,
  toPaymentQuery as toApPaymentQuery,
  toPaymentRequest as toApPaymentRequest,
  toPrepayment as toApPrepayment,
  toPrepaymentPage as toApPrepaymentPage,
  toPrepaymentRequest as toApPrepaymentRequest,
  toSupplier as toApSupplier,
  toSupplierPage as toApSupplierPage,
  toSupplierRequest as toApSupplierRequest,
  toSupplierUpdate as toApSupplierUpdate,
  toWriteOffRequest as toApWriteOffRequest
} from './ap/backend'
import {
  toAccountList,
  toAccountRequest,
  toAccountTree,
  toAccountUpdate,
  toBalanceSheet,
  toCashFlow,
  toIncomeStatement,
  toJournal,
  toLedger,
  toMetaOptions,
  toPeriods,
  toVoucher,
  toVoucherPage,
  toVoucherRequest
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.fin.mock'

/**
 * mock 开关（默认开启，显式切换）：
 * - 环境变量 VITE_FIN_MOCK=0 关闭
 * - URL ?finMock=0 / ?mock=0 关闭，=1 开启
 * - 界面右上角「演示数据 / 真实接口」写入 localStorage
 */
export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_FIN_MOCK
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
    const flag = search.get('finMock') ?? search.get('mock')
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
    if (value !== undefined && value !== null && value !== '') {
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

function flattenTree(roots = []) {
  const result = []
  const walk = nodes => {
    nodes.forEach(node => {
      result.push(node)
      if (node.children?.length) {
        walk(node.children)
      }
    })
  }
  walk(roots)
  return result
}

export function createApi({
  token,
  tenantId,
  userName = '',
  apiBase = BASE,
  mock = isMockEnabled(),
  transport,
  arTransport,
  apTransport,
  budgetTransport,
  taxTransport,
  travelTransport,
  treasuryTransport,
  consolidationTransport
} = {}) {
  const mockTransport = mock ? (transport || createMockTransport()) : null
  const arMock = mock ? (arTransport || createArMockTransport()) : null
  const apMock = mock ? (apTransport || createApMockTransport()) : null
  const budgetMock = mock ? (budgetTransport || createBudgetMockTransport()) : null
  const taxMock = mock ? (taxTransport || createTaxMockTransport()) : null
  const travelMock = mock ? (travelTransport || createTravelMockTransport()) : null
  const treasuryMock = mock ? (treasuryTransport || createTreasuryMockTransport()) : null
  const consolidationMock = mock ? (consolidationTransport || createConsolidationMockTransport()) : null

  async function request(path, { method = 'GET', body } = {}) {
    if (consolidationMock && consolidationMock.handles(path)) {
      return consolidationMock.handle(path, { method, body, actor: userName })
    }
    if (treasuryMock && treasuryMock.handles(path)) {
      return treasuryMock.handle(path, { method, body, actor: userName })
    }
    if (travelMock && travelMock.handles(path)) {
      return travelMock.handle(path, { method, body, actor: userName })
    }
    if (budgetMock && budgetMock.handles(path)) {
      return budgetMock.handle(path, { method, body, actor: userName })
    }
    if (taxMock && taxMock.handles(path)) {
      return taxMock.handle(path, { method, body, actor: userName })
    }
    if (arMock && arMock.handles(path)) {
      return arMock.handle(path, { method, body, actor: userName })
    }
    if (apMock && apMock.handles(path)) {
      return apMock.handle(path, { method, body, actor: userName })
    }
    if (mockTransport) {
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
      throw new Error('财务会计接口返回非 JSON 数据，请确认网关与 /api/fin 服务已就绪')
    }
    return unwrap(payload)
  }

  if (mockTransport) {
    return {
      mock: true,
      accountsTree: params => request(withQuery('/api/fin/accounts/tree', params)),
      accounts: params => request(withQuery('/api/fin/accounts', params)),
      createAccount: body => request('/api/fin/accounts', { method: 'POST', body }),
      updateAccount: (id, body) => request(`/api/fin/accounts/${id}`, { method: 'PUT', body }),
      periods: () => request('/api/fin/periods'),
      closePeriod: (id, remark) =>
        request(`/api/fin/periods/${id}/close`, { method: 'POST', body: { comment: remark } }),
      reopenPeriod: id => request(`/api/fin/periods/${id}/reopen`, { method: 'POST', body: {} }),
      vouchers: params => request(withQuery('/api/fin/vouchers', params)),
      voucher: id => request(`/api/fin/vouchers/${id}`),
      createVoucher: body => request('/api/fin/vouchers', { method: 'POST', body }),
      updateVoucher: (id, body) => request(`/api/fin/vouchers/${id}`, { method: 'PUT', body }),
      submitVoucher: id => request(`/api/fin/vouchers/${id}/submit`, { method: 'POST', body: {} }),
      reviewVoucher: id => request(`/api/fin/vouchers/${id}/review`, { method: 'POST', body: {} }),
      postVoucher: id => request(`/api/fin/vouchers/${id}/post`, { method: 'POST', body: {} }),
      reverseVoucher: id => request(`/api/fin/vouchers/${id}/reverse`, { method: 'POST', body: {} }),
      balanceSheet: period => request(withQuery('/api/fin/reports/balance-sheet', { period })),
      profitLoss: period => request(withQuery('/api/fin/reports/profit-loss', { period })),
      cashFlow: period => request(withQuery('/api/fin/reports/cash-flow', { period })),
      ledger: params => request(withQuery('/api/fin/reports/ledger', params)),
      journal: params => request(withQuery('/api/fin/reports/ledger', params)),
      metaOptions: params => request(withQuery('/api/fin/meta/options', params)),
      // 应收与收入（mock 传输层直接返回视图模型）
      arDashboard: () => request('/api/fin/ar/dashboard'),
      arCustomers: params => request(withQuery('/api/fin/ar/customers', params)),
      createArCustomer: body => request('/api/fin/ar/customers', { method: 'POST', body }),
      updateArCustomer: (id, body) => request(`/api/fin/ar/customers/${id}`, { method: 'PUT', body }),
      arInvoices: params => request(withQuery('/api/fin/ar/invoices', params)),
      arInvoice: id => request(`/api/fin/ar/invoices/${id}`),
      createArInvoice: body => request('/api/fin/ar/invoices', { method: 'POST', body }),
      issueArInvoice: id => request(`/api/fin/ar/invoices/${id}/issue`, { method: 'POST', body: {} }),
      arReceipts: params => request(withQuery('/api/fin/ar/receipts', params)),
      createArReceipt: body => request('/api/fin/ar/receipts', { method: 'POST', body }),
      writeOffArReceipt: (id, body) =>
        request(`/api/fin/ar/receipts/${id}/write-off`, { method: 'POST', body }),
      arAging: () => request('/api/fin/ar/aging'),
      arCollections: params => request(withQuery('/api/fin/ar/collections', params)),
      remindArCollection: (id, body) =>
        request(`/api/fin/ar/collections/${id}/remind`, { method: 'POST', body }),
      // 应付与结算
      apDashboard: () => request('/api/fin/ap/dashboard'),
      apSuppliers: params => request(withQuery('/api/fin/ap/suppliers', params)),
      createApSupplier: body => request('/api/fin/ap/suppliers', { method: 'POST', body }),
      updateApSupplier: (id, body) => request(`/api/fin/ap/suppliers/${id}`, { method: 'PUT', body }),
      apInvoices: params => request(withQuery('/api/fin/ap/invoices', params)),
      apInvoice: id => request(`/api/fin/ap/invoices/${id}`),
      createApInvoice: body => request('/api/fin/ap/invoices', { method: 'POST', body }),
      registerApInvoice: id => request(`/api/fin/ap/invoices/${id}/register`, { method: 'POST', body: {} }),
      apPayments: params => request(withQuery('/api/fin/ap/payments', params)),
      createApPayment: body => request('/api/fin/ap/payments', { method: 'POST', body }),
      writeOffApPayment: (id, body) =>
        request(`/api/fin/ap/payments/${id}/write-off`, { method: 'POST', body }),
      apPrepayments: params => request(withQuery('/api/fin/ap/prepayments', params)),
      createApPrepayment: body => request('/api/fin/ap/prepayments', { method: 'POST', body }),
      applyApPrepayment: (id, body) =>
        request(`/api/fin/ap/prepayments/${id}/apply`, { method: 'POST', body }),
      apAging: () => request('/api/fin/ap/aging'),
      // 全面预算（mock 传输层直接返回视图模型）
      budgetDashboard: () => request('/api/fin/budget/dashboard'),
      budgetModels: params => request(withQuery('/api/fin/budget/models', params)),
      budgetModel: id => request(`/api/fin/budget/models/${id}`),
      budgetVersions: params => request(withQuery('/api/fin/budget/versions', params)),
      budgetVersion: id => request(`/api/fin/budget/versions/${id}`),
      saveBudgetLines: (id, body) =>
        request(`/api/fin/budget/versions/${id}/lines`, { method: 'PUT', body }),
      submitBudgetVersion: id =>
        request(`/api/fin/budget/versions/${id}/submit`, { method: 'POST', body: {} }),
      approveBudgetVersion: id =>
        request(`/api/fin/budget/versions/${id}/approve`, { method: 'POST', body: {} }),
      rejectBudgetVersion: (id, body) =>
        request(`/api/fin/budget/versions/${id}/reject`, { method: 'POST', body }),
      lockBudgetVersion: id =>
        request(`/api/fin/budget/versions/${id}/lock`, { method: 'POST', body: {} }),
      budgetVariance: id => request(`/api/fin/budget/versions/${id}/variance`),
      budgetChecks: id => request(`/api/fin/budget/versions/${id}/checks`),
      // 税务与发票
      taxDashboard: () => request('/api/fin/tax/dashboard'),
      taxPeriods: () => request('/api/fin/tax/periods'),
      taxRates: params => request(withQuery('/api/fin/tax/rates', params)),
      createTaxRate: body => request('/api/fin/tax/rates', { method: 'POST', body }),
      updateTaxRate: (id, body) => request(`/api/fin/tax/rates/${id}`, { method: 'PUT', body }),
      taxInvoices: params => request(withQuery('/api/fin/tax/invoices', params)),
      verifyTaxInvoice: body => request('/api/fin/tax/invoices/verify', { method: 'POST', body }),
      recheckTaxInvoice: id =>
        request(`/api/fin/tax/invoices/${id}/verify`, { method: 'POST', body: {} }),
      registerTaxInvoice: id =>
        request(`/api/fin/tax/invoices/${id}/register`, { method: 'POST', body: {} }),
      taxVatSummary: params => request(withQuery('/api/fin/tax/vat-summary', params)),
      taxSurtax: params => request(withQuery('/api/fin/tax/surtax', params)),
      taxCit: params => request(withQuery('/api/fin/tax/cit', params)),
      taxPayments: params => request(withQuery('/api/fin/tax/payments', params)),
      payTax: (id, body) =>
        request(`/api/fin/tax/payments/${id}/pay`, { method: 'POST', body }),
      taxLedger: params => request(withQuery('/api/fin/tax/ledger', params)),
      // 商旅与差旅（mock 传输层直接返回视图模型）
      travelDashboard: () => request('/api/fin/travel/dashboard'),
      travelRequests: params => request(withQuery('/api/fin/travel/requests', params)),
      createTravelRequest: body => request('/api/fin/travel/requests', { method: 'POST', body }),
      submitTravelRequest: id =>
        request(`/api/fin/travel/requests/${id}/submit`, { method: 'POST', body: {} }),
      approveTravelRequest: (id, body) =>
        request(`/api/fin/travel/requests/${id}/approve`, { method: 'POST', body }),
      rejectTravelRequest: (id, body) =>
        request(`/api/fin/travel/requests/${id}/reject`, { method: 'POST', body }),
      travelStandards: params => request(withQuery('/api/fin/travel/standards', params)),
      travelBookings: params => request(withQuery('/api/fin/travel/bookings', params)),
      changeTravelBooking: (id, body) =>
        request(`/api/fin/travel/bookings/${id}/change`, { method: 'POST', body }),
      cancelTravelBooking: (id, body) =>
        request(`/api/fin/travel/bookings/${id}/cancel`, { method: 'POST', body }),
      travelReconciliations: params => request(withQuery('/api/fin/travel/reconciliations', params)),
      writeBackTravelReconciliation: (id, body) =>
        request(`/api/fin/travel/reconciliations/${id}/write-back`, { method: 'POST', body }),
      // 资金与银企（mock 传输层直接返回视图模型）
      treasuryDashboard: () => request('/api/fin/treasury/dashboard'),
      treasuryAccounts: params => request(withQuery('/api/fin/treasury/accounts', params)),
      treasuryPlans: params => request(withQuery('/api/fin/treasury/plans', params)),
      submitTreasuryPlan: id =>
        request(`/api/fin/treasury/plans/${id}/submit`, { method: 'POST', body: {} }),
      treasuryInstructions: params => request(withQuery('/api/fin/treasury/instructions', params)),
      createTreasuryInstruction: body =>
        request('/api/fin/treasury/instructions', { method: 'POST', body }),
      submitTreasuryInstruction: id =>
        request(`/api/fin/treasury/instructions/${id}/submit`, { method: 'POST', body: {} }),
      executeTreasuryInstruction: (id, body) =>
        request(`/api/fin/treasury/instructions/${id}/execute`, { method: 'POST', body }),
      treasuryPositions: () => request('/api/fin/treasury/positions'),
      treasuryBills: params => request(withQuery('/api/fin/treasury/bills', params)),
      endorseTreasuryBill: (id, body) =>
        request(`/api/fin/treasury/bills/${id}/endorse`, { method: 'POST', body }),
      treasurySweep: () => request('/api/fin/treasury/sweep'),
      // 集团合并（mock 传输层直接返回视图模型）
      consolidationStructure: () => request('/api/fin/consolidation/structure'),
      intercompanyTransactions: params =>
        request(withQuery('/api/fin/consolidation/intercompany', params)),
      matchIntercompany: (id, body) =>
        request(`/api/fin/consolidation/intercompany/${id}/match`, { method: 'POST', body }),
      eliminations: params => request(withQuery('/api/fin/consolidation/eliminations', params)),
      createElimination: body =>
        request('/api/fin/consolidation/eliminations', { method: 'POST', body }),
      postElimination: (id, body) =>
        request(`/api/fin/consolidation/eliminations/${id}/post`, { method: 'POST', body }),
      consolidatedStatements: params =>
        request(withQuery('/api/fin/consolidation/statements', params)),
      consolidationDisclosure: params =>
        request(withQuery('/api/fin/consolidation/disclosure', params))
    }
  }

  // 真实接口：出入参经 backend.js 适配到统一视图模型
  // 契约中会计期间查询参数为 periodId（界面内部统一用期间 ID），这里统一翻译。
  const voucherQuery = params => withQuery('/api/fin/vouchers', {
    periodId: params?.period,
    status: params?.status && params.status !== 'ALL' ? params.status : undefined,
    keyword: params?.keyword,
    page: params?.page,
    size: params?.size
  })

  // 科目筛选：契约仅支持 keyword/type/status，界面额外的类型/方向/辅助核算在本地过滤
  const accountFilters = params => {
    const { category, direction, auxiliary, ...rest } = params || {}
    const typeMap = { ASSET: 'ASSET', LIABILITY: 'LIABILITY', EQUITY: 'EQUITY', COST: 'COST' }
    const query = withQuery('/api/fin/accounts/tree', {
      keyword: rest.keyword,
      type: typeMap[category]
    })
    return { query, category, direction, auxiliary }
  }

  const filterAccounts = (nodes, { category, direction, auxiliary }) => (nodes || [])
    .map(node => ({ ...node, children: filterAccounts(node.children, { category, direction, auxiliary }) }))
    .filter(node => {
      const categoryOk = !category || category === 'ALL' || node.category === category
      const directionOk = !direction || direction === 'ALL' || node.direction === direction
      const auxiliaryOk = !auxiliary || auxiliary === 'ALL'
        || (node.auxiliary || []).includes(auxiliary)
      const parentOk = node.children.length > 0
      return (categoryOk && directionOk && auxiliaryOk) || parentOk
    })

  // 契约分页上限为 100，看板/主数据等聚合视图按页取全量（最多 maxRows 条）
  const pageItems = payload => {
    if (Array.isArray(payload)) {
      return payload
    }
    return Array.isArray(payload?.items) ? payload.items : []
  }

  async function fetchAll(path, params = {}, maxRows = 500) {
    const size = 100
    const rows = []
    let page = 1
    let total = 0
    while (rows.length < maxRows) {
      const payload = await request(withQuery(path, { ...params, page, size }))
      const items = pageItems(payload)
      rows.push(...items)
      total = Number(payload?.total) || rows.length
      if (items.length < size || rows.length >= total) {
        break
      }
      page += 1
    }
    return { items: rows.slice(0, maxRows), total }
  }

  /** 最近一个已完成的合并批次（契约把抵消分录与合并三表挂在批次快照上） */
  async function latestRun(periodNo) {
    const page = await request(withQuery('/api/fin/consolidation/runs', {
      periodNo: periodNo || undefined,
      status: 'COMPLETED'
    }))
    const items = page?.items || []
    if (!items.length) {
      throw new Error(periodNo
        ? `${periodNo} 期间尚未执行合并批次，请先运行合并`
        : '尚未执行合并批次，请先运行合并')
    }
    return request(`/api/fin/consolidation/runs/${items[0].id}`)
  }

  return {
    mock: false,
    accountsTree: async params => {
      const filters = accountFilters(params)
      let data = toAccountTree(await request(filters.query))
      if (filters.category && filters.category !== 'ALL'
          || (filters.direction && filters.direction !== 'ALL')
          || (filters.auxiliary && filters.auxiliary !== 'ALL')) {
        data = { ...data, roots: filterAccounts(data.roots, filters) }
      }
      const items = data.items.length ? data.items : flattenTree(data.roots)
      return { ...data, items }
    },
    accounts: async params => toAccountList(await request(withQuery('/api/fin/accounts', {
      keyword: params?.keyword,
      type: params?.category && params.category !== 'ALL' && params.category !== 'PROFIT_LOSS'
        ? params.category : undefined,
      status: params?.status
    }))),
    createAccount: body => request('/api/fin/accounts', { method: 'POST', body: toAccountRequest(body) }),
    updateAccount: (id, body) =>
      request(`/api/fin/accounts/${id}`, { method: 'PUT', body: toAccountUpdate(body) }),
    periods: async () => toPeriods(await request('/api/fin/periods')),
    closePeriod: (id, remark) =>
      request(`/api/fin/periods/${id}/close`, { method: 'POST', body: { comment: remark } }),
    reopenPeriod: id =>
      request(`/api/fin/periods/${id}/reopen`, { method: 'POST', body: {} }),
    vouchers: async params => toVoucherPage(await request(voucherQuery(params))),
    voucher: async id => toVoucher(await request(`/api/fin/vouchers/${id}`)),
    createVoucher: async body =>
      toVoucher(await request('/api/fin/vouchers', { method: 'POST', body: toVoucherRequest(body) })),
    updateVoucher: async (id, body) =>
      toVoucher(await request(`/api/fin/vouchers/${id}`, { method: 'PUT', body: toVoucherRequest(body) })),
    submitVoucher: async id => toVoucher(await request(`/api/fin/vouchers/${id}/submit`, { method: 'POST', body: {} })),
    reviewVoucher: async id => toVoucher(await request(`/api/fin/vouchers/${id}/review`, { method: 'POST', body: {} })),
    postVoucher: async id => toVoucher(await request(`/api/fin/vouchers/${id}/post`, { method: 'POST', body: {} })),
    reverseVoucher: async id => toVoucher(await request(`/api/fin/vouchers/${id}/reverse`, { method: 'POST', body: {} })),
    balanceSheet: async period =>
      toBalanceSheet(await request(withQuery('/api/fin/reports/balance-sheet', { periodId: period }))),
    profitLoss: async period =>
      toIncomeStatement(await request(withQuery('/api/fin/reports/profit-loss', { periodId: period }))),
    cashFlow: async period =>
      toCashFlow(await request(withQuery('/api/fin/reports/cash-flow', { periodId: period }))),
    ledger: async params => toLedger(await request(withQuery('/api/fin/reports/ledger', {
      periodId: params?.period,
      accountId: params?.accountId
    }))),
    journal: async params => toJournal(await request(withQuery('/api/fin/reports/ledger', {
      periodId: params?.period,
      accountId: params?.accountId
    }))),
    metaOptions: async params => {
      const periods = toPeriods(await request('/api/fin/periods')).items
      const [meta, accounts] = await Promise.all([
        request(withQuery('/api/fin/meta/options', params)).catch(() => null),
        request(withQuery('/api/fin/accounts', {})).catch(() => null)
      ])
      return toMetaOptions(meta, periods, toAccountList(accounts).items)
    },
    // 应收与收入：真实模式按 /api/fin/ar/** 与 /api/fin/partners 调用，经 ar/backend.js 适配
    arDashboard: async () => {
      const [invoices, receipts, aging, dunning, partners] = await Promise.all([
        fetchAll('/api/fin/ar/invoices'),
        fetchAll('/api/fin/ar/receipts'),
        request('/api/fin/ar/aging'),
        request('/api/fin/ar/dunning'),
        fetchAll('/api/fin/partners', { type: 'CUSTOMER' })
      ])
      return toArDashboard({ invoices, receipts, aging, dunning, partners })
    },
    arCustomers: async params => {
      const [partners, invoices] = await Promise.all([
        fetchAll('/api/fin/partners', toArPartnerQuery(params)),
        fetchAll('/api/fin/ar/invoices')
      ])
      const page = toArCustomerPage({ partners, invoices })
      if (params?.level && params.level !== 'ALL') {
        const items = page.items.filter(item => item.level === params.level)
        return { ...page, items, total: items.length }
      }
      return page
    },
    createArCustomer: async body =>
      toArCustomer(await request('/api/fin/partners', {
        method: 'POST',
        body: toArCustomerRequest(body)
      })),
    updateArCustomer: async (id, body) =>
      toArCustomer(await request(`/api/fin/partners/${id}`, {
        method: 'PUT',
        body: toArCustomerUpdate(body)
      })),
    arInvoices: async params => {
      if (params?.status === 'OVERDUE') {
        // 契约以到期日推导逾期，没有 OVERDUE 状态；这里按全量未结发票在前端过滤
        const all = await fetchAll('/api/fin/ar/invoices', { ...toArInvoiceQuery(params), status: undefined })
        const page = toArInvoicePage(all)
        const items = page.items.filter(item => item.overdue)
        return { ...page, items, total: items.length }
      }
      return toArInvoicePage(await request(withQuery('/api/fin/ar/invoices', toArInvoiceQuery(params))))
    },
    arInvoice: async id => {
      const invoice = await request(`/api/fin/ar/invoices/${id}`)
      const [partner, receiptPage, invoices] = await Promise.all([
        request(`/api/fin/partners/${invoice.customerId}`).catch(() => null),
        fetchAll('/api/fin/ar/receipts', { customerId: invoice.customerId }),
        fetchAll('/api/fin/ar/invoices', { customerId: invoice.customerId })
      ])
      // 收款单列表不含核销明细，按详情接口补齐（最多 30 张，覆盖单客户往来）
      const receipts = {
        items: await Promise.all(receiptPage.items.slice(0, 30).map(row =>
          request(`/api/fin/ar/receipts/${row.id}`).catch(() => row)))
      }
      return toArInvoiceDetail({ invoice, partner, receipts, invoices })
    },
    createArInvoice: async body =>
      toArInvoice(await request('/api/fin/ar/invoices', {
        method: 'POST',
        body: toArInvoiceRequest(body)
      })),
    issueArInvoice: async id =>
      toArInvoice(await request(`/api/fin/ar/invoices/${id}/issue`, { method: 'POST', body: {} })),
    arReceipts: async params =>
      toArReceiptPage(await request(withQuery('/api/fin/ar/receipts', toArReceiptQuery(params)))),
    // 契约把“登记收款”拆为 建单 → 登记(CONFIRMED) → 核销(allocations) 三步，这里按序编排
    createArReceipt: async body => {
      const payload = toArReceiptRequest(body)
      const { allocations, ...receiptPayload } = payload
      const created = await request('/api/fin/ar/receipts', { method: 'POST', body: receiptPayload })
      const confirmed = await request(`/api/fin/ar/receipts/${created.id}/confirm`, {
        method: 'POST',
        body: {}
      })
      if (!(allocations || []).length) {
        return toArReceipt(confirmed)
      }
      return toArReceipt(await request(`/api/fin/ar/receipts/${created.id}/allocations`, {
        method: 'POST',
        body: toArWriteOffRequest(body)
      }))
    },
    writeOffArReceipt: async (id, body) =>
      toArReceipt(await request(`/api/fin/ar/receipts/${id}/allocations`, {
        method: 'POST',
        body: toArWriteOffRequest(body)
      })),
    arAging: async () => {
      const [aging, invoices] = await Promise.all([
        request('/api/fin/ar/aging'),
        fetchAll('/api/fin/ar/invoices')
      ])
      return toArAging({ aging, invoices })
    },
    arCollections: async () => toArCollectionList(await request('/api/fin/ar/dunning')),
    // 催收记录登记在发票维度：/api/fin/ar/invoices/{invoiceId}/dunning
    remindArCollection: async (id, body) =>
      request(`/api/fin/ar/invoices/${id}/dunning`, {
        method: 'POST',
        body: toArDunningRequest(body)
      }),
    // 应付与结算：真实模式按 /api/fin/ap/** 与 /api/fin/partners 调用，经 ap/backend.js 适配
    apDashboard: async () => {
      const [invoices, payments, aging, partners] = await Promise.all([
        fetchAll('/api/fin/ap/invoices'),
        fetchAll('/api/fin/ap/payments'),
        request('/api/fin/ap/aging'),
        fetchAll('/api/fin/partners', { type: 'SUPPLIER' })
      ])
      return toApDashboard({ invoices, payments, aging, partners })
    },
    apSuppliers: async params => {
      const [partners, invoices, payments] = await Promise.all([
        fetchAll('/api/fin/partners', toApPartnerQuery(params)),
        fetchAll('/api/fin/ap/invoices'),
        fetchAll('/api/fin/ap/payments')
      ])
      return toApSupplierPage({ partners, invoices, payments })
    },
    createApSupplier: async body =>
      toApSupplier(await request('/api/fin/partners', {
        method: 'POST',
        body: toApSupplierRequest(body)
      })),
    updateApSupplier: async (id, body) =>
      toApSupplier(await request(`/api/fin/partners/${id}`, {
        method: 'PUT',
        body: toApSupplierUpdate(body)
      })),
    apInvoices: async params => {
      if (params?.status === 'OVERDUE') {
        const all = await fetchAll('/api/fin/ap/invoices', { ...toApInvoiceQuery(params), status: undefined })
        const page = toApInvoicePage(all)
        const items = page.items.filter(item => item.overdue)
        return { ...page, total: items.length, items }
      }
      return toApInvoicePage(await request(withQuery('/api/fin/ap/invoices', toApInvoiceQuery(params))))
    },
    apInvoice: async id => {
      const invoice = await request(`/api/fin/ap/invoices/${id}`)
      const [partner, paymentPage] = await Promise.all([
        request(`/api/fin/partners/${invoice.supplierId}`).catch(() => null),
        fetchAll('/api/fin/ap/payments', { supplierId: invoice.supplierId })
      ])
      // 付款单列表不含核销明细，按详情接口补齐（最多 30 张）
      const payments = {
        items: await Promise.all(paymentPage.items.slice(0, 30).map(row =>
          request(`/api/fin/ap/payments/${row.id}`).catch(() => row)))
      }
      return toApInvoiceDetail({ invoice, partner, payments })
    },
    createApInvoice: async body =>
      toApInvoice(await request('/api/fin/ap/invoices', {
        method: 'POST',
        body: toApInvoiceRequest(body)
      })),
    registerApInvoice: async id =>
      toApInvoice(await request(`/api/fin/ap/invoices/${id}/register`, { method: 'POST', body: {} })),
    apPayments: async params =>
      toApPaymentPage(await request(withQuery('/api/fin/ap/payments', toApPaymentQuery(params)))),
    // 契约把“登记付款”拆为 建单 → 确认(CONFIRMED) → 核销(allocations) 三步，这里按序编排
    createApPayment: async body => {
      const payload = toApPaymentRequest(body)
      const { allocations, ...paymentPayload } = payload
      const created = await request('/api/fin/ap/payments', { method: 'POST', body: paymentPayload })
      const confirmed = await request(`/api/fin/ap/payments/${created.id}/confirm`, {
        method: 'POST',
        body: {}
      })
      if (!(allocations || []).length) {
        return toApPayment(confirmed)
      }
      return toApPayment(await request(`/api/fin/ap/payments/${created.id}/allocations`, {
        method: 'POST',
        body: toApWriteOffRequest(body)
      }))
    },
    writeOffApPayment: async (id, body) =>
      toApPayment(await request(`/api/fin/ap/payments/${id}/allocations`, {
        method: 'POST',
        body: toApWriteOffRequest(body)
      })),
    apPrepayments: async params =>
      toApPrepaymentPage(await fetchAll('/api/fin/ap/payments'), params),
    createApPrepayment: async body => {
      const created = await request('/api/fin/ap/payments', {
        method: 'POST',
        body: toApPrepaymentRequest(body)
      })
      return toApPrepayment(await request(`/api/fin/ap/payments/${created.id}/confirm`, {
        method: 'POST',
        body: {}
      }))
    },
    applyApPrepayment: async (id, body) =>
      toApPrepayment(await request(`/api/fin/ap/payments/${id}/allocations`, {
        method: 'POST',
        body: toApWriteOffRequest(body)
      })),
    apAging: async () => {
      const [aging, invoices] = await Promise.all([
        request('/api/fin/ap/aging'),
        fetchAll('/api/fin/ap/invoices')
      ])
      return toApAging({ aging, invoices })
    },
    // 全面预算：真实模式按契约 /api/fin/budget/** 调用
    // 后端资源是「预算版本」（budgetNo + versionNo），模型与看板由版本聚合而来。
    budgetDashboard: async () => {
      const budgets = await fetchAll('/api/fin/budget/budgets', {}, 500)
      const currentIds = budgetCurrentIds(budgets)
      const reports = {}
      await Promise.all(Object.values(currentIds).map(async budgetId => {
        reports[budgetId] = await request(`/api/fin/budget/budgets/${budgetId}/variance`)
          .catch(() => null)
      }))
      Object.keys(reports).forEach(key => {
        if (!reports[key]) {
          delete reports[key]
        }
      })
      return toBudgetDashboardFromBudgets(budgets, reports)
    },
    budgetModels: async params => {
      const budgets = await fetchAll('/api/fin/budget/budgets', { keyword: params?.keyword }, 500)
      const page = toBudgetModelsFromBudgets(budgets)
      if (params?.status && params.status !== 'ALL') {
        const items = page.items.filter(item => item.status === params.status)
        return { ...page, items, total: items.length }
      }
      return page
    },
    budgetModel: async id => {
      const budgets = await fetchAll('/api/fin/budget/budgets', { keyword: id }, 200)
      return toBudgetModelFromBudgets(budgets, id)
    },
    // 以当前版本为底稿新建草稿版本（契约 POST /budget/budgets，budgetNo 复用即 versionNo+1）
    createBudgetVersion: async id => {
      const budgets = await fetchAll('/api/fin/budget/budgets', { keyword: id }, 200)
      const currentId = budgetCurrentIds(budgets)[id] || budgets.items[0]?.id
      const current = await request(`/api/fin/budget/budgets/${currentId}`)
      const created = await request('/api/fin/budget/budgets', {
        method: 'POST',
        body: {
          budgetNo: current.budgetNo,
          name: current.name,
          fiscalYear: current.fiscalYear,
          periodType: current.periodType,
          periodNo: current.periodNo,
          currency: current.currency,
          description: current.description,
          items: (current.items || []).map(item => ({
            accountCode: item.accountCode,
            legalEntity: item.legalEntity,
            department: item.department,
            costCenter: item.costCenter,
            project: item.project,
            periodNo: item.periodNo,
            amount: item.amount
          }))
        }
      })
      return toBudgetVersionDetail(created)
    },
    budgetVersions: async params =>
      toBudgetVersionsFromBudgets(await fetchAll('/api/fin/budget/budgets', {
        fiscalYear: params?.year,
        status: params?.status && params.status !== 'ALL' ? params.status : undefined,
        keyword: params?.keyword
      }, 500)),
    budgetVersion: async id => {
      const budget = await request(`/api/fin/budget/budgets/${id}`)
      const [report, group] = await Promise.all([
        request(`/api/fin/budget/budgets/${id}/variance`).catch(() => null),
        fetchAll('/api/fin/budget/budgets', { keyword: budget.budgetNo }, 200).catch(() => ({ items: [] }))
      ])
      return toBudgetVersionDetail(budget, report || {}, group.items)
    },
    saveBudgetLines: async (id, body) =>
      toBudgetVersionDetail(await request(`/api/fin/budget/budgets/${id}`, {
        method: 'PUT',
        body: toBudgetLinesRequest(body)
      })),
    submitBudgetVersion: async id =>
      toBudgetVersionDetail(await request(`/api/fin/budget/budgets/${id}/submit`, {
        method: 'POST',
        body: {}
      })),
    approveBudgetVersion: async id =>
      toBudgetVersionDetail(await request(`/api/fin/budget/budgets/${id}/approve`, {
        method: 'POST',
        body: {}
      })),
    // 契约只定义 DRAFT→SUBMITTED→APPROVED→LOCKED，没有驳回端点
    rejectBudgetVersion: async () => {
      throw new Error('fin.yaml 未定义预算驳回接口（仅 submit/approve/lock），真实模式不可驳回')
    },
    lockBudgetVersion: async id =>
      toBudgetVersionDetail(await request(`/api/fin/budget/budgets/${id}/lock`, {
        method: 'POST',
        body: {}
      })),
    recordBudgetExecution: async (id, body) =>
      request(`/api/fin/budget/budgets/${id}/executions`, { method: 'POST', body }),
    budgetVariance: async id =>
      toBudgetVarianceFromReport(await request(`/api/fin/budget/budgets/${id}/variance`)),
    budgetChecks: async id => {
      const [budget, report] = await Promise.all([
        request(`/api/fin/budget/budgets/${id}`),
        request(`/api/fin/budget/budgets/${id}/variance`)
      ])
      return toBudgetChecksFromReport(budget, report)
    },
    // 税务与发票：真实模式按契约 /api/fin/tax/** 调用
    taxDashboard: async () => {
      const [invoices, summaries, payments, ledger] = await Promise.all([
        fetchAll('/api/fin/tax/invoices', {}, 500),
        request('/api/fin/tax/summaries'),
        fetchAll('/api/fin/tax/payments', {}, 500),
        request('/api/fin/tax/ledger').catch(() => null)
      ])
      const summaryViews = toTaxSummaries(summaries).items
      const paymentViews = toTaxPaymentsFromPage(payments).items
      return toTaxDashboardFrom({
        invoices: toTaxInvoices(invoices).items,
        summaries: summaryViews,
        payments: paymentViews,
        ledger,
        vouchers: voucherIndex(summaryViews, paymentViews)
      })
    },
    taxPeriods: async () => {
      const [invoices, summaries] = await Promise.all([
        fetchAll('/api/fin/tax/invoices', {}, 500),
        request('/api/fin/tax/summaries').catch(() => ({ items: [] }))
      ])
      return toTaxPeriods(
        toTaxInvoices(invoices).items,
        toTaxSummaries(summaries).items
      )
    },
    taxRates: async () => toTaxRates(await request('/api/fin/tax/rates')),
    taxSummaries: async () => toTaxSummaries(await request('/api/fin/tax/summaries')),
    createTaxRate: async body =>
      toTaxRate(await request('/api/fin/tax/rates', { method: 'POST', body: toTaxRateRequest(body) })),
    // 契约没有 PUT /tax/rates/{id}
    updateTaxRate: async () => {
      throw new Error('fin.yaml 未定义税率修改接口（仅 GET/POST /tax/rates），真实模式请新增税码')
    },
    taxInvoices: async params => {
      const invoices = await fetchAll('/api/fin/tax/invoices', {
        direction: params?.direction && params.direction !== 'ALL' ? params.direction : undefined,
        period: params?.period
      }, 500)
      let items = toTaxInvoices(invoices).items
      if (params?.status && params.status !== 'ALL') {
        items = items.filter(item => item.status === params.status)
      }
      if (params?.keyword) {
        const keyword = String(params.keyword).trim().toLowerCase()
        items = items.filter(item =>
          String(item.no).toLowerCase().includes(keyword)
          || String(item.code).toLowerCase().includes(keyword)
          || String(item.counterparty).toLowerCase().includes(keyword))
      }
      return { items, total: items.length, summary: taxInvoiceSummary(items) }
    },
    // 契约：POST /tax/invoices 登记发票（直接 REGISTERED）+ POST /invoices/{id}/verify 查验
    verifyTaxInvoice: async body => {
      const created = await request('/api/fin/tax/invoices', {
        method: 'POST',
        body: toTaxInvoiceRequest(body)
      })
      const verification = await request(`/api/fin/tax/invoices/${created.id}/verify`, {
        method: 'POST',
        body: { result: 'PASS' }
      })
      return toTaxInvoice({
        ...created,
        verificationStatus: verification.result === 'PASS' ? 'VERIFIED' : 'FAILED'
      })
    },
    recheckTaxInvoice: async id => {
      await request(`/api/fin/tax/invoices/${id}/verify`, { method: 'POST', body: {} })
      return toTaxInvoice(await request(`/api/fin/tax/invoices/${id}`))
    },
    // 契约在登记发票时即写入 REGISTERED，没有独立「入账」动作
    registerTaxInvoice: async () => {
      throw new Error('fin.yaml 未定义发票入账接口：登记发票时已为 REGISTERED')
    },
    taxVatSummary: async params => {
      const [invoices, summaries] = await Promise.all([
        fetchAll('/api/fin/tax/invoices', { period: params?.period }, 500),
        request('/api/fin/tax/summaries')
      ])
      const rows = toTaxInvoices(invoices).items
      const summary = toTaxSummaries(summaries).items
        .find(item => !params?.period || item.period === params.period) || null
      return toTaxVatSummaryFrom(rows, summary)
    },
    taxSurtax: async params => {
      const summaries = toTaxSummaries(await request('/api/fin/tax/summaries')).items
      const summary = summaries.find(item => !params?.period || item.period === params.period)
      return toTaxSurtaxFrom(summary || null)
    },
    taxCit: async params => {
      const summaries = toTaxSummaries(await request('/api/fin/tax/summaries')).items
      const summary = summaries.find(item => !params?.period || item.period === params.period)
      return toTaxCitFrom(summary || null)
    },
    taxPayments: async params =>
      toTaxPaymentsFromPage(await request(withQuery('/api/fin/tax/payments', {
        period: params?.period,
        status: PAYMENT_STATUS_QUERY[params?.status] || undefined,
        page: params?.page,
        size: params?.size
      }))),
    // 契约：POST /payments 建缴款单（DRAFT）→ POST /payments/{id}/confirm 确认缴款
    createTaxPayment: async body =>
      toTaxPayment(await request('/api/fin/tax/payments', {
        method: 'POST',
        body: toTaxPaymentCreateRequest(body)
      })),
    payTax: async (id, body) => {
      await request(`/api/fin/tax/payments/${id}/confirm`, {
        method: 'POST',
        body: { comment: body?.remark || null }
      })
      return toTaxPayment(await request(`/api/fin/tax/payments/${id}`))
    },
    generateTaxSummary: async body =>
      toTaxSummaryView(await request('/api/fin/tax/summaries', { method: 'POST', body })),
    fileTaxSummary: async (id, body) =>
      toTaxSummaryView(await request(`/api/fin/tax/summaries/${id}/file`, {
        method: 'POST',
        body: body || {}
      })),
    taxLedger: async params => {
      const [ledger, summaries, payments] = await Promise.all([
        request(withQuery('/api/fin/tax/ledger', {
          period: params?.period,
          taxType: params?.taxType && params.taxType !== 'ALL' ? params.taxType : undefined
        })),
        request('/api/fin/tax/summaries').catch(() => ({ items: [] })),
        fetchAll('/api/fin/tax/payments', {}, 500).catch(() => ({ items: [] }))
      ])
      const summaryViews = toTaxSummaries(summaries).items
      const paymentViews = toTaxPaymentsFromPage(payments).items
      return toTaxLedgerReport(ledger, voucherIndex(summaryViews, paymentViews))
    },
    // 商旅与差旅：真实模式按 fin.yaml 契约调用 /api/fin/travel/**，经 travel/backend.js 适配
    travelDashboard: async () => {
      const [requests, bookings, statements] = await Promise.all([
        fetchAll('/api/fin/travel/requests', {}, 500),
        fetchAll('/api/fin/travel/bookings', {}, 500),
        request('/api/fin/travel/statements').catch(() => ({ items: [] }))
      ])
      return toTravelDashboard({
        requests: requests.items,
        bookings: bookings.items,
        reconciliations: statements?.items || []
      })
    },
    travelRequests: async params =>
      toTravelRequests(await request(withQuery('/api/fin/travel/requests', {
        status: params?.status && params.status !== 'ALL' ? params.status : undefined,
        keyword: params?.keyword,
        page: params?.page,
        size: params?.size
      }))),
    createTravelRequest: async body => {
      const created = toTravelRequest(await request('/api/fin/travel/requests', {
        method: 'POST',
        body: toTravelRequestCreate(body)
      }))
      // 契约建单恒为草稿，「保存并提交」需追加提交动作
      if (body?.submit === true && created.id) {
        return toTravelRequest(await request(`/api/fin/travel/requests/${created.id}/submit`, {
          method: 'POST',
          body: {}
        }))
      }
      return created
    },
    submitTravelRequest: async id =>
      toTravelRequest(await request(`/api/fin/travel/requests/${id}/submit`, { method: 'POST', body: {} })),
    approveTravelRequest: async (id, body) =>
      toTravelRequest(await request(`/api/fin/travel/requests/${id}/approve`, {
        method: 'POST',
        body: { comment: body?.comment || null }
      })),
    rejectTravelRequest: async (id, body) =>
      toTravelRequest(await request(`/api/fin/travel/requests/${id}/reject`, {
        method: 'POST',
        body: { comment: body?.comment || null }
      })),
    travelStandards: async params =>
      toTravelStandards(await request(withQuery('/api/fin/travel/standards', {
        grade: params?.level && params.level !== 'ALL' ? params.level : undefined,
        cityTier: params?.cityTier && params.cityTier !== 'ALL'
          ? { A: 'T1', B: 'T2', C: 'T3' }[params.cityTier] || params.cityTier
          : undefined
      }))),
    travelBookings: async params =>
      toTravelBookings(await request(withQuery('/api/fin/travel/bookings', {
        bookingType: params?.type && params.type !== 'ALL' ? params.type : undefined,
        status: params?.status && params.status !== 'ALL' ? params.status : undefined
      }))),
    // 契约改签仅支持调整数量与原因，日期变更需重新预订
    changeTravelBooking: async (id, body) =>
      toTravelBooking(await request(`/api/fin/travel/bookings/${id}/change`, {
        method: 'POST',
        body: { quantity: body?.quantity || 1, reason: body?.reason || null }
      })),
    cancelTravelBooking: async (id, body) =>
      toTravelBooking(await request(`/api/fin/travel/bookings/${id}/cancel`, {
        method: 'POST',
        body: { reason: body?.reason || null }
      })),
    travelReconciliations: async params =>
      toTravelReconciliations(await request(withQuery('/api/fin/travel/statements', {
        periodNo: params?.period
      }))),
    // 契约「确认对账单」即生成待报销单（回写），重复确认幂等
    writeBackTravelReconciliation: async id =>
      toTravelReconciliation(await request(`/api/fin/travel/statements/${id}/confirm`, {
        method: 'POST',
        body: {}
      })),
    // 资金与银企：真实模式按 fin.yaml 契约调用 /api/fin/treasury/**，经 treasury/backend.js 适配
    treasuryDashboard: async () => {
      const [accounts, instructions, plans, positions, bills] = await Promise.all([
        fetchAll('/api/fin/treasury/accounts', {}, 200),
        fetchAll('/api/fin/treasury/payments', {}, 300),
        fetchAll('/api/fin/treasury/plans', {}, 200),
        request('/api/fin/treasury/positions').catch(() => null),
        fetchAll('/api/fin/treasury/bills', {}, 200).catch(() => ({ items: [] }))
      ])
      return toTreasuryDashboard({
        accounts: accounts.items,
        instructions: instructions.items,
        plans: plans.items,
        positions,
        bills: bills.items
      })
    },
    treasuryAccounts: async params =>
      toTreasuryAccounts(await request(withQuery('/api/fin/treasury/accounts', {
        keyword: params?.keyword
      }))),
    treasuryPlans: async params =>
      toTreasuryPlans(await request(withQuery('/api/fin/treasury/plans', {
        periodNo: params?.period,
        status: params?.status && params.status !== 'ALL' ? params.status : undefined
      }))),
    submitTreasuryPlan: async id =>
      toTreasuryPlan(await request(`/api/fin/treasury/plans/${id}/submit`, { method: 'POST', body: {} })),
    treasuryInstructions: async params =>
      toTreasuryInstructions(await request(withQuery('/api/fin/treasury/payments', {
        direction: params?.type && params.type !== 'ALL' ? params.type : undefined,
        status: params?.status && params.status !== 'ALL' ? params.status : undefined
      }))),
    // 契约指令必须绑定银行账户 id：优先按账号匹配，未匹配取首个可用账户
    createTreasuryInstruction: async body => {
      const accounts = await fetchAll('/api/fin/treasury/accounts', {}, 200)
      const digits = String(body?.accountNo || '').replace(/\D/g, '')
      const account = (accounts.items || []).find(item =>
        (digits && String(item.accountNo || '').endsWith(digits.slice(-4)))
        || String(item.accountName || '') === String(body?.accountName || ''))
        || (accounts.items || []).find(item => item.status === 'ACTIVE')
        || (accounts.items || [])[0]
      if (!account) {
        throw new Error('未找到可用银行账户，无法新建收付款指令')
      }
      return toTreasuryInstruction(await request('/api/fin/treasury/payments', {
        method: 'POST',
        body: toTreasuryInstructionCreate({
          ...body,
          accountId: account.id,
          accountNo: account.accountNo,
          currency: account.currency || body?.currency
        })
      }))
    },
    // 契约收付款指令为「一次确认执行」，无独立提交态：提交动作以查询代替，执行前状态保持待执行
    submitTreasuryInstruction: async id =>
      toTreasuryInstruction(await request(`/api/fin/treasury/payments/${id}`)),
    executeTreasuryInstruction: async (id, body) =>
      toTreasuryInstruction(await request(`/api/fin/treasury/payments/${id}/execute`, {
        method: 'POST',
        body: { method: body?.method || undefined }
      })),
    treasuryPositions: async () =>
      toTreasuryPositions(await request('/api/fin/treasury/positions')),
    treasuryBills: async params =>
      toTreasuryBills(await request(withQuery('/api/fin/treasury/bills', {
        status: params?.status && params.status !== 'ALL' ? params.status : undefined
      }))),
    // 契约票据背书走状态变更接口（ENDORSED），被背书人写入备注
    endorseTreasuryBill: async (id, body) =>
      toTreasuryBill(await request(`/api/fin/treasury/bills/${id}/status`, {
        method: 'PUT',
        body: { status: 'ENDORSED', remark: body?.endorsedTo ? `背书给 ${body.endorsedTo}` : null }
      })),
    // 资金归集：契约以资金池 + 手动上划（POST /pools/{id}/sweep）表达
    treasurySweep: async () => toTreasurySweep(await request('/api/fin/treasury/pools')),
    // 集团合并：真实模式按 fin.yaml 契约调用 /api/fin/consolidation/**，经 consolidation/backend.js 适配
    consolidationStructure: async () =>
      toConsolidationStructure({
        entities: (await request('/api/fin/consolidation/entities'))?.items || []
      }),
    intercompanyTransactions: async params =>
      toIntercompanyTransactions(await request(withQuery(
        '/api/fin/consolidation/internal-transactions', {
          periodNo: params?.period,
          status: params?.status && params.status !== 'ALL'
            ? { MATCHED: 'MATCHED', DIFF: 'DIFFERENT', UNMATCHED: 'OPEN' }[params.status] || params.status
            : undefined
        }))),
    // 契约按期间整体对账（POST /internal-transactions/reconcile），无单笔登记接口：
    // 先按 id 定位交易所属期间，执行期间对账后回读该笔交易最新状态
    matchIntercompany: async id => {
      const before = await request('/api/fin/consolidation/internal-transactions')
      const target = (before?.items || []).find(item => item.id === id) || before?.items?.[0]
      if (!target) {
        throw new Error('未找到内部交易，无法对账')
      }
      await request(withQuery('/api/fin/consolidation/internal-transactions/reconcile',
        { periodNo: target.periodNo }), { method: 'POST', body: {} })
      const after = await request('/api/fin/consolidation/internal-transactions')
      return toIntercompanyTransaction((after?.items || []).find(item => item.id === id) || target)
    },
    // 抵消分录由合并批次生成，契约无独立分录资源：读取最近批次的分录
    eliminations: async params => {
      const run = await latestRun(params?.period)
      return toEliminationEntries({ items: toRunEliminations(run), total: run?.eliminationCount || 0 })
    },
    createElimination: async () => {
      throw new Error('真实模式不支持手工抵消分录，请执行合并批次由系统生成抵消分录')
    },
    postElimination: async () => {
      throw new Error('真实模式抵消分录随合并批次一次性过账，无需单独过账')
    },
    consolidatedStatements: async params => {
      const run = await latestRun(params?.period)
      return toStatementsFromRun(run, params?.standard)
    },
    consolidationDisclosure: async params => {
      const run = await latestRun(params?.period)
      return toDisclosureFromRun(run, params?.scope)
    }
  }
}

/** 查询参数：界面状态 → 契约缴款单状态（DRAFT/CONFIRMED） */
const PAYMENT_STATUS_QUERY = { PENDING: 'DRAFT', PAID: 'CONFIRMED' }

/** 台账 sourceType:sourceRef → 凭证号（申报与缴款自动生成凭证） */
function voucherIndex(summaries = [], payments = []) {
  const index = {}
  ;(summaries || []).forEach(item => {
    if (item.id) {
      index[`TAX_SUMMARY:${item.id}`] = { voucherId: item.voucherId, voucherNo: item.voucherNo }
    }
  })
  ;(payments || []).forEach(item => {
    if (item.id) {
      index[`TAX_PAYMENT:${item.id}`] = { voucherId: item.voucherId, voucherNo: item.voucherNo }
    }
  })
  return index
}
