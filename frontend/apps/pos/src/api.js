// 零售 POS 数据访问：mock 开关、真实接口调用与集中适配
// mock 默认开启；显式切换：VITE_POS_MOCK=0、?posMock=0、界面右上角开关（localStorage fl.pos.mock）
import { createMockTransport } from './mock/service'
import {
  toCatalogItem,
  toDayclose,
  toInventoryRecon,
  toOmniChannel,
  toOmniChannelRequest,
  toOmniOrder,
  toOmniOrderRequest,
  toOmniRouteRequest,
  toOmniSplitRequest,
  toPosOrder,
  toPosOrderPage,
  toPosOrderRequest,
  toPaymentInput,
  toPromotion,
  toPromotionRequest,
  toReconRequest,
  toRefundRequest,
  toRegister,
  toRegisterRequest,
  toRetailStock,
  toShift,
  toShiftCloseRequest,
  toShiftRequest,
  toShipRequest,
  toStockRequest,
  toStore,
  toStoreRequest,
  toDaycloseRequest
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.pos.mock'

// 后端按 ISO-8601 Instant 解析（需带时区），请求体里的本地时间统一转成带偏移的 ISO 串
function toInstant(value) {
  if (!value) {
    return undefined
  }
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toISOString()
}

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_POS_MOCK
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
    const flag = search.get('posMock') ?? search.get('mock')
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

function asArray(payload) {
  return Array.isArray(payload) ? payload : (payload?.items || [])
}

export function createApi({
  token,
  tenantId,
  userName = '',
  apiBase = BASE,
  mock = isMockEnabled(),
  transport,
  onAuthError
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
      if (response.status === 401 || payload?.code === 'FL100401') {
        // 令牌过期或 token_version 失效：通知壳层清理会话并收起收银台操作入口
        onAuthError?.()
      }
      const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
      error.code = payload?.code
      error.status = response.status
      throw error
    }
    if (payload === null && text) {
      const error = new Error('零售 POS 接口返回非 JSON 数据，请确认网关与 /api/crm 服务已就绪')
      error.status = response.status
      error.code = 'FL_API_BAD_PAYLOAD'
      throw error
    }
    return unwrap(payload)
  }

  // mock 传输层直接返回视图模型；真实模式统一经 backend.js 适配
  async function call(path, options, adapter) {
    const data = await request(path, options)
    return mock ? data : (adapter ? adapter(data) : data)
  }

  /**
   * 商品主数据不在 crm-retail 契约内：优先尝试 SCM 商品主数据（含售价），
   * 不可用时回退门店库存 SKU（价格为空，由收银员录入），门店与商品均不写死。
   */
  async function realCatalog(params = {}) {
    const rows = []
    try {
      const payload = await request(withQuery('/api/scm/products', {
        keyword: params.keyword,
        page: 1,
        size: 200
      }))
      rows.push(...asArray(payload))
    } catch {
      // SCM 未开通或无权限时回退库存 SKU
    }
    if (!rows.length) {
      const stocks = await request(withQuery('/api/crm/retail/inventory', {
        storeId: params.storeId,
        skuCode: params.keyword
      }))
      rows.push(...asArray(stocks))
    }
    const keyword = String(params.keyword || '').trim().toLowerCase()
    return rows
      .map(toCatalogItem)
      .filter(item => item.skuCode && item.skuName)
      .filter(item => !keyword
        || `${item.skuCode}${item.skuName}${item.barcode}`.toLowerCase().includes(keyword))
  }

  return {
    mock,

    // 门店与收银台
    catalog: params => (mock
      ? call(withQuery('/api/crm/retail/catalog', params), {}, asArray)
      : realCatalog(params)),
    stores: params => call(withQuery('/api/crm/retail/stores', params), {}, payload => asArray(payload).map(toStore)),
    createStore: body => call(
      '/api/crm/retail/stores',
      { method: 'POST', body: mock ? body : toStoreRequest(body) },
      toStore
    ),
    registers: storeId => call(
      `/api/crm/retail/stores/${storeId}/registers`,
      {},
      payload => asArray(payload).map(toRegister)
    ),
    createRegister: (storeId, body) => call(
      `/api/crm/retail/stores/${storeId}/registers`,
      { method: 'POST', body: mock ? body : toRegisterRequest(body) },
      toRegister
    ),

    // 班次与日结
    shifts: params => call(withQuery('/api/crm/retail/shifts', params), {}, payload => asArray(payload).map(toShift)),
    openShift: body => call(
      '/api/crm/retail/shifts',
      { method: 'POST', body: mock ? body : toShiftRequest(body) },
      toShift
    ),
    closeShift: body => call(
      '/api/crm/pos/shifts/close',
      { method: 'POST', body: mock ? body : toShiftCloseRequest(body) },
      toShift
    ),
    dayclose: body => call(
      '/api/crm/pos/dayclose',
      { method: 'POST', body: mock ? body : toDaycloseRequest(body) },
      toDayclose
    ),

    // POS 订单、支付与退货
    orders: params => call(withQuery('/api/crm/pos/orders', params), {}, toPosOrderPage),
    order: id => call(`/api/crm/pos/orders/${id}`, {}, toPosOrder),
    createOrder: body => call(
      '/api/crm/pos/orders',
      {
        method: 'POST',
        body: mock ? body : { ...toPosOrderRequest(body), occurredAt: toInstant(body.occurredAt) }
      },
      toPosOrder
    ),
    checkout: (id, payments) => call(
      `/api/crm/pos/orders/${id}/checkout`,
      { method: 'POST', body: mock ? payments : payments.map(toPaymentInput) },
      toPosOrder
    ),
    refund: (id, body) => call(
      `/api/crm/pos/orders/${id}/refunds`,
      { method: 'POST', body: mock ? body : toRefundRequest(body) },
      toPosOrder
    ),

    // 促销与价格试算
    promotions: params => call(withQuery('/api/crm/promotions', params), {}, payload => asArray(payload).map(toPromotion)),
    promotion: id => call(`/api/crm/promotions/${id}`, {}, toPromotion),
    createPromotion: body => call(
      '/api/crm/promotions',
      {
        method: 'POST',
        body: mock ? body : {
          ...toPromotionRequest(body),
          startAt: toInstant(body.startAt),
          endAt: toInstant(body.endAt)
        }
      },
      toPromotion
    ),
    publishPromotion: id => call(
      `/api/crm/promotions/${id}/publish`,
      { method: 'POST', body: {} },
      toPromotion
    ),
    priceCalc: body => call(
      '/api/crm/pricing/calculate',
      { method: 'POST', body: mock ? body : { ...body, at: toInstant(body.at) } },
      payload => payload
    ),

    // 全渠道履约
    omniChannels: () => call('/api/crm/omni/channels', {}, payload => asArray(payload).map(toOmniChannel)),
    createOmniChannel: body => call(
      '/api/crm/omni/channels',
      { method: 'POST', body: mock ? body : toOmniChannelRequest(body) },
      toOmniChannel
    ),
    omniOrders: params => call(withQuery('/api/crm/omni/orders', params), {}, payload => asArray(payload).map(toOmniOrder)),
    omniOrder: id => call(`/api/crm/omni/orders/${id}`, {}, toOmniOrder),
    acceptOmniOrder: body => call(
      '/api/crm/omni/orders',
      { method: 'POST', body: mock ? body : toOmniOrderRequest(body) },
      toOmniOrder
    ),
    routeOmniOrder: (id, body) => call(
      `/api/crm/omni/orders/${id}/route`,
      { method: 'POST', body: mock ? body : toOmniRouteRequest(body || {}) },
      toOmniOrder
    ),
    splitOmniOrder: (id, body) => call(
      `/api/crm/omni/orders/${id}/split`,
      { method: 'POST', body: mock ? body : toOmniSplitRequest(body) },
      toOmniOrder
    ),
    shipFulfillment: (id, body) => call(
      `/api/crm/omni/fulfillments/${id}/ship`,
      { method: 'POST', body: mock ? body : toShipRequest(body || {}) },
      toOmniOrder
    ),
    readyPickup: id => call(
      `/api/crm/omni/fulfillments/${id}/ready-pickup`,
      { method: 'POST', body: {} },
      toOmniOrder
    ),
    verifyPickup: code => call(
      `/api/crm/omni/pickup/${encodeURIComponent(code)}/verify`,
      { method: 'POST', body: {} },
      toOmniOrder
    ),

    // 门店库存与渠道对账
    stocks: params => call(withQuery('/api/crm/retail/inventory', params), {}, payload => asArray(payload).map(toRetailStock)),
    stock: (storeId, skuCode) => call(
      `/api/crm/retail/inventory/${storeId}/${encodeURIComponent(skuCode)}`,
      {},
      toRetailStock
    ),
    upsertStock: body => call(
      '/api/crm/retail/inventory',
      { method: 'POST', body: mock ? body : toStockRequest(body) },
      toRetailStock
    ),
    reconcile: body => call(
      '/api/crm/retail/inventory/reconcile',
      { method: 'POST', body: mock ? body : toReconRequest(body) },
      toInventoryRecon
    ),
    recons: params => call(withQuery('/api/crm/retail/inventory/reconciliations', params), {}, payload => asArray(payload).map(toInventoryRecon)),
    recon: id => call(`/api/crm/retail/inventory/reconciliations/${id}`, {}, toInventoryRecon),
    confirmRecon: id => call(
      `/api/crm/retail/inventory/reconciliations/${id}/confirm`,
      { method: 'POST', body: {} },
      toInventoryRecon
    )
  }
}
