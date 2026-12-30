// 供应链应用数据访问：mock 开关、真实接口调用与集中适配层
// mock 默认开启；显式切换：VITE_SCM_MOCK=0、?scmMock=0、界面右上角开关（localStorage fl.scm.mock）
import { createMockTransport } from './mock/transport'
import {
  toAlerts,
  toCarrier,
  toCarrierLaneRequest,
  toCarrierPage,
  toCarrierRequest,
  toClaimRequest,
  toDeliverRequest,
  toDepartRequest,
  toEvaluation,
  toEvaluationPage,
  toEvaluationRequest,
  toExceptionRequest,
  toForecastPage,
  toFreightPage,
  toFreightStatement,
  toInventoryPolicy,
  toInventoryPolicyPage,
  toLane,
  toLaneList,
  toLogisticsException,
  toLogisticsExceptionPage,
  toMaterial,
  toMaterialPage,
  toMeta,
  toMovementPage,
  toPlanCreateRequest,
  toPolicyRequest,
  toPolicyUpdateRequest,
  toPriceHistory,
  toPricePage,
  toPurchaseOrder,
  toPurchaseOrderPage,
  toPurchaseOrderRequest,
  toRealStatus,
  toReceiptPage,
  toReceiptRequest,
  toReconcileRequest,
  toRequisition,
  toRequisitionPage,
  toRequisitionRequest,
  toReservation,
  toReservationPage,
  toReservationRequest,
  toReviewRequest,
  toRfq,
  toRfqPage,
  toShortagePage,
  toStockPage,
  toStocktake,
  toStocktakePage,
  toSuggestion,
  toSuggestionPage,
  toSuggestionRequest,
  toSupplier,
  toSupplierPage,
  toSupplierRequest,
  toTransportPlan,
  toTransportPlanDetail,
  toTransportPlanPage,
  toTransportPlanRequest,
  toValuation,
  toWarehouseList,
  toWaybill,
  toWaybillDetail,
  toWaybillPage
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.scm.mock'

// 后端未提供 /meta 聚合接口，真实模式使用与契约示例一致的静态选项
const REAL_META = {
  departments: ['采购部', '研发部', '生产部', '财务部', '行政部'],
  buyers: [],
  taxRates: [0.13, 0.09, 0.06, 0.03],
  units: ['个', '件', '台', '套', '千克', '米'],
  sources: ['RFQ', 'ORDER']
}

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_SCM_MOCK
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
    const flag = search.get('scmMock') ?? search.get('mock')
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

function pageSlice(items, params = {}, fallbackSize = 20) {
  const page = Math.max(1, Number(params.page) || 1)
  const size = Math.max(1, Number(params.size) || fallbackSize)
  return {
    items: items.slice((page - 1) * size, page * size),
    total: items.length,
    page,
    size
  }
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
      throw new Error('供应链接口返回非 JSON 数据，请确认网关与 /api/scm 服务已就绪')
    }
    return unwrap(payload)
  }

  // mock 传输层直接返回视图模型；真实模式统一经 backend.js 适配
  async function call(path, options, adapter) {
    const data = await request(path, options)
    return mock ? data : (adapter ? adapter(data) : data)
  }

  function real(path, demo) {
    return mock ? demo : path
  }

  function supplierQuery(params = {}) {
    return {
      keyword: params.keyword,
      categoryId: params.categoryId,
      status: toRealStatus('supplier', params.status),
      level: params.level,
      page: params.page,
      size: params.size
    }
  }

  async function realEvaluations(params = {}) {
    const supplierPage = await request(withQuery('/api/scm/suppliers', {
      status: 'APPROVED',
      page: 1,
      size: 100
    }))
    const suppliers = supplierPage.items || []
    const rows = []
    await Promise.all(suppliers.map(async supplier => {
      const evaluations = await request(`/api/scm/suppliers/${supplier.id}/evaluations`)
      ;(evaluations || []).forEach(item => rows.push({ ...item, supplierName: supplier.name }))
    }))
    let filtered = rows
    if (params.keyword) {
      const keyword = String(params.keyword).toLowerCase()
      filtered = filtered.filter(item => [item.supplierName, item.periodNo, item.evaluator]
        .some(value => String(value || '').toLowerCase().includes(keyword)))
    }
    if (params.level && params.level !== 'ALL') {
      filtered = filtered.filter(item => item.grade === params.level)
    }
    return toEvaluationPage(pageSlice(filtered, params, 10))
  }

  async function realWarehouses() {
    const list = await request('/api/scm/warehouses')
    const withLocations = await Promise.all((list || []).map(async warehouse => ({
      ...warehouse,
      locations: await request(`/api/scm/warehouses/${warehouse.id}/locations`)
    })))
    return toWarehouseList(withLocations)
  }

  async function realOrder(orderId) {
    const [order, receipts] = await Promise.all([
      request(`/api/scm/orders/${orderId}`),
      request(withQuery('/api/scm/receipts', { orderId, page: 1, size: 100 }))
    ])
    return toPurchaseOrder({ ...order, receipts: receipts.items || [] })
  }

  async function realStocktake(id) {
    return toStocktake(await request(`/api/scm/stocktakes/${id}`))
  }

  // ---------------------------------------------------------------- 物流与运输（真实模式）

  async function realCarrier(id) {
    const rows = await request('/api/scm/carriers')
    const item = (rows || []).find(row => row.id === id)
    if (!item) {
      throw new Error('承运商不存在')
    }
    return toCarrier(item)
  }

  async function realUpdateCarrierStatus(carrierId, status) {
    const rows = await request('/api/scm/carriers')
    const row = (rows || []).find(item => item.id === carrierId)
    if (!row) {
      throw new Error('承运商不存在')
    }
    const updated = await request(`/api/scm/carriers/${carrierId}`, {
      method: 'PUT',
      body: {
        code: row.code,
        name: row.name,
        carrierType: row.carrierType,
        serviceLevel: row.serviceLevel,
        contactName: row.contactName,
        contactPhone: row.contactPhone,
        settlementCycle: row.settlementCycle,
        status,
        remark: row.remark
      }
    })
    return toCarrier(updated)
  }

  // 契约要求线路 ID 与起运/目的仓库 ID：由前端线路编码、城市名解析后组包
  async function realCreatePlan(body = {}) {
    const lanes = body.carrierId ? await request(`/api/scm/carriers/${body.carrierId}/lanes`) : []
    const lane = (lanes || []).find(item => item.laneCode === body.laneCode || item.id === body.laneId)
    const warehouses = await request('/api/scm/warehouses')
    const byName = name => (warehouses || []).find(item => item.name === name
      || String(item.name || '').includes(String(name || '').replace(/市$/, '')))
    const origin = body.originWarehouseId || byName(body.from)?.id || (warehouses || [])[0]?.id
    const destination = body.destinationWarehouseId || byName(body.to)?.id
      || (warehouses || [])[1]?.id || origin
    const created = await request('/api/scm/transport-plans', {
      method: 'POST',
      body: toPlanCreateRequest({
        ...body,
        laneId: lane?.id,
        originWarehouseId: origin,
        destinationWarehouseId: destination
      })
    })
    return toTransportPlanDetail(created)
  }

  // 界面“确认对账”等价于按系统计费核对一致：先对账（差异清零）再确认
  async function realConfirmFreight(id) {
    const detail = await request(`/api/scm/freight-settlements/${id}`)
    const lines = (detail.lines || []).map(line => ({
      shipmentId: line.shipmentId,
      carrierAmount: Number(line.freightAmount || 0) - Number(line.deductionAmount || 0),
      remark: '按系统计费核对一致'
    }))
    await request(`/api/scm/freight-settlements/${id}/reconcile`, {
      method: 'POST',
      body: { lines, remark: '按系统计费核对一致' }
    })
    return toFreightStatement(await request(`/api/scm/freight-settlements/${id}/confirm`, {
      method: 'POST',
      body: {}
    }))
  }

  async function realCreateException(body = {}) {
    let shipmentId = body.shipmentId
    if (!shipmentId && body.waybillNo) {
      const page = await request(withQuery('/api/scm/shipments', {
        keyword: body.waybillNo,
        page: 1,
        size: 50
      }))
      shipmentId = (page.items || []).find(item => item.shipmentNo === body.waybillNo)?.id
    }
    if (!shipmentId) {
      throw new Error('请选择运输异常关联的运单')
    }
    const created = await request('/api/scm/transport-exceptions', {
      method: 'POST',
      body: {
        shipmentId,
        exceptionType: body.type || body.exceptionType,
        severity: body.level || body.severity || 'MEDIUM',
        occurredAt: body.occurredAt,
        description: body.description,
        claimAmount: body.claimAmount
      }
    })
    return toLogisticsException(created)
  }

  // ---------------------------------------------------------------- 需求计划与补货（真实模式）

  // 契约按“预测单 + 行”建模，界面按“物料序列”呈现：按物料合并历史与预测行
  async function realForecasts(params = {}) {
    const [page, history] = await Promise.all([
      request(withQuery('/api/scm/demand-forecasts', { page: 1, size: 20 })),
      request('/api/scm/demand-history')
    ])
    const details = await Promise.all((page.items || []).map(item => (
      request(`/api/scm/demand-forecasts/${item.id}`)
    )))
    const rows = []
    details.forEach(detail => {
      const header = detail.forecast || {}
      ;(detail.lines || []).forEach(line => {
        const actuals = (history || []).filter(row => row.materialId === line.materialId
            && (!line.warehouseId || row.warehouseId === line.warehouseId))
          .sort((left, right) => String(left.periodNo).localeCompare(String(right.periodNo)))
        rows.push({
          ...line,
          method: header.method,
          warehouseName: header.warehouseName,
          accuracy: line.accuracyRate,
          bias: line.biasRate,
          history: actuals.map(row => ({ period: row.periodNo, qty: row.demandQty })),
          forecast: [{ period: header.periodNo, qty: line.forecastQty }]
        })
      })
    })
    const keyword = String(params.keyword || '').toLowerCase()
    const filtered = rows.filter(row => (!keyword
        || `${row.materialCode}${row.materialName}`.toLowerCase().includes(keyword))
      && (!params.abcClass || params.abcClass === 'ALL' || row.abcClass === params.abcClass))
    const accuracyOf = row => (Number(row.accuracy || 0) > 1
      ? Number(row.accuracy) / 100 : Number(row.accuracy || 0))
    return toForecastPage({
      ...pageSlice(filtered, params, 10),
      summary: {
        total: filtered.length,
        avgAccuracy: filtered.length
          ? filtered.reduce((total, row) => total + accuracyOf(row), 0) / filtered.length : 0,
        belowTarget: filtered.filter(row => accuracyOf(row) < 0.9).length,
        good: filtered.filter(row => accuracyOf(row) >= 0.9).length,
        nextPeriodQty: filtered.reduce((total, row) => total + Number(row.forecastQty || 0), 0)
      }
    })
  }

  // 库存余额已分页（默认 20 / 上限 100）：需要全量做聚合的界面按页拉取，最多 50 页（5000 行）
  async function fetchAllStocks(params = {}) {
    const pageSize = 100
    const first = await request(withQuery('/api/scm/stocks', { ...params, page: 1, size: pageSize }))
    const rows = [...(first.items || [])]
    const pages = Math.min(Number(first.pages || 0), 50)
    for (let page = 2; page <= pages; page += 1) {
      const next = await request(withQuery('/api/scm/stocks', {
        ...params, page, size: pageSize
      }))
      rows.push(...(next.items || []))
    }
    return rows
  }

  // 安全库存策略 + 补货策略 + 现有库存：界面安全库存页需要同时展示库存水位与补货参数
  async function realInventoryPolicies(params = {}) {
    const [safety, policies, stocks, history] = await Promise.all([
      request('/api/scm/safety-stock-policies'),
      request('/api/scm/replenishment-policies'),
      fetchAllStocks(),
      request('/api/scm/demand-history')
    ])
    const rows = (safety || []).map(row => {
      const policy = (policies || []).find(item => item.materialId === row.materialId
        && item.warehouseId === row.warehouseId)
      const stock = (stocks || []).filter(item => item.materialId === row.materialId
        && item.warehouseId === row.warehouseId)
      const available = stock.reduce((total, item) => total + Number(item.availableQuantity || 0), 0)
      const onHand = stock.reduce((total, item) => total + Number(item.quantity || 0), 0)
      const periods = (history || []).filter(item => item.materialId === row.materialId
          && item.warehouseId === row.warehouseId)
        .slice(-3)
      const totalDemand = periods.reduce((total, item) => total + Number(item.demandQty || 0), 0)
      return {
        ...row,
        policy: policy?.policyType,
        minStock: policy?.minQty,
        maxStock: policy?.maxQty,
        onHand,
        available,
        avgDailyDemand: periods.length ? totalDemand / (periods.length * 30) : 0
      }
    })
    const keyword = String(params.keyword || '').toLowerCase()
    const filtered = rows.filter(row => (!keyword
        || `${row.materialCode}${row.materialName}`.toLowerCase().includes(keyword))
      && (!params.abcClass || params.abcClass === 'ALL' || row.abcClass === params.abcClass))
    return toInventoryPolicyPage({
      ...pageSlice(filtered, params, 10),
      summary: {
        total: filtered.length,
        critical: filtered.filter(row => row.available < Number(row.safetyStock || 0)).length,
        high: filtered.filter(row => row.available >= Number(row.safetyStock || 0)
          && row.available < Number(row.reorderPoint || 0)).length,
        avgServiceLevel: filtered.length
          ? filtered.reduce((total, row) => total + Number(row.serviceLevel || 0), 0) / filtered.length : 0,
        safetyStockValue: 0
      }
    })
  }

  async function realUpdateInventoryPolicy(id, body = {}) {
    const safety = await request('/api/scm/safety-stock-policies')
    const row = (safety || []).find(item => item.id === id)
    if (!row) {
      throw new Error('安全库存策略不存在')
    }
    const updated = await request(`/api/scm/safety-stock-policies/${id}`, {
      method: 'PUT',
      body: toPolicyUpdateRequest({
        ...body,
        materialId: row.materialId,
        warehouseId: row.warehouseId,
        status: row.status
      })
    })
    if (body.maxStock !== undefined && body.maxStock !== null && body.maxStock !== '') {
      const policies = await request('/api/scm/replenishment-policies')
      const target = (policies || []).find(item => item.materialId === row.materialId
        && item.warehouseId === row.warehouseId)
      if (target) {
        await request(`/api/scm/replenishment-policies/${target.id}`, {
          method: 'PUT',
          body: {
            materialId: target.materialId,
            warehouseId: target.warehouseId,
            policyType: target.policyType,
            minQty: target.minQty,
            maxQty: body.maxStock,
            reorderPoint: target.reorderPoint,
            orderQty: target.orderQty,
            leadTimeDays: target.leadTimeDays,
            safetyStock: target.safetyStock,
            status: target.status,
            remark: target.remark
          }
        })
      }
    }
    return toInventoryPolicy(updated)
  }

  // 契约无“手工新增建议”，以后端补货计算入口生成当前周期建议
  async function realReplenishRun(body = {}) {
    const periodNo = body.periodNo || String(body.requiredAt || '').slice(0, 7)
      || new Date().toISOString().slice(0, 7)
    const result = await request('/api/scm/replenishment/run', {
      method: 'POST',
      body: { periodNo }
    })
    const first = (result.items || [])[0]
    if (!first) {
      throw new Error('当前周期没有生成补货建议')
    }
    return toSuggestion(first)
  }

  // 契约只有缺料/齐套预警行：按来源单号聚合为齐套卡片 + 预警明细
  async function realShortages(params = {}) {
    const alerts = await request(withQuery('/api/scm/shortage-alerts', {
      status: params.status && params.status !== 'ALL' ? params.status : undefined,
      type: params.type && params.type !== 'ALL' ? params.type : undefined
    }))
    const keyword = String(params.keyword || '').toLowerCase()
    const filtered = (alerts || []).filter(item => !keyword
      || `${item.materialCode}${item.materialName}${item.sourceRef}`.toLowerCase().includes(keyword))
    const groups = new Map()
    filtered.forEach(alert => {
      const key = alert.sourceRef || alert.id
      if (!groups.has(key)) {
        groups.set(key, {
          id: key,
          no: key,
          warehouseId: alert.warehouseId,
          warehouseName: alert.warehouseName,
          status: alert.status === 'CLOSED' ? 'READY' : 'PARTIAL',
          requiredQty: 0,
          shortageQty: 0,
          lines: []
        })
      }
      const group = groups.get(key)
      group.lines.push(alert)
      group.requiredQty += Number(alert.requiredQty || 0)
      group.shortageQty += Number(alert.shortageQty || 0)
    })
    const items = [...groups.values()].map(group => ({
      ...group,
      readiness: group.requiredQty
        ? Math.max(0, Math.round((1 - group.shortageQty / group.requiredQty) * 100)) : 100
    }))
    return toShortagePage({ items, alerts: filtered, total: items.length })
  }

  return {
    mock,
    meta: () => (mock
      ? call('/api/scm/meta', {}, toMeta)
      : Promise.resolve(REAL_META)),

    // 供应商管理
    suppliers: params => call(
      real(withQuery('/api/scm/suppliers', supplierQuery(params)), withQuery('/api/scm/suppliers', params)),
      {},
      toSupplierPage
    ),
    supplier: id => call(real(`/api/scm/suppliers/${id}`, `/api/scm/suppliers/${id}`), {}, toSupplier),
    createSupplier: body => call(
      real('/api/scm/suppliers', '/api/scm/suppliers'),
      { method: 'POST', body: toSupplierRequest(body) },
      toSupplier
    ),
    updateSupplier: (id, body) => call(
      real(`/api/scm/suppliers/${id}`, `/api/scm/suppliers/${id}`),
      { method: 'PUT', body: toSupplierRequest(body) },
      toSupplier
    ),
    submitSupplier: id => call(
      real(`/api/scm/suppliers/${id}/submit`, `/api/scm/suppliers/${id}/submit`),
      { method: 'POST', body: {} },
      toSupplier
    ),
    reviewSupplier: (id, body) => {
      if (mock) {
        return call(`/api/scm/suppliers/${id}/review`, {
          method: 'POST',
          body: toReviewRequest(body)
        }, toSupplier)
      }
      const action = body?.decision === 'REJECT' ? 'reject' : 'approve'
      return call(`/api/scm/suppliers/${id}/${action}`, {
        method: 'POST',
        body: toReviewRequest(body)
      }, toSupplier)
    },
    freezeSupplier: (id, body) => call(
      real(`/api/scm/suppliers/${id}/freeze`, `/api/scm/suppliers/${id}/freeze`),
      { method: 'POST', body },
      toSupplier
    ),
    unfreezeSupplier: id => call(
      real(`/api/scm/suppliers/${id}/unfreeze`, `/api/scm/suppliers/${id}/unfreeze`),
      { method: 'POST', body: {} },
      toSupplier
    ),
    blacklistSupplier: (id, body) => call(
      real(`/api/scm/suppliers/${id}/blacklist`, `/api/scm/suppliers/${id}/blacklist`),
      { method: 'POST', body },
      toSupplier
    ),
    supplierEvaluations: (id, params) => call(
      real(withQuery(`/api/scm/suppliers/${id}/evaluations`, params), withQuery(`/api/scm/suppliers/${id}/evaluations`, params)),
      {},
      toEvaluationPage
    ),
    evaluations: params => (mock
      ? call(withQuery('/api/scm/suppliers/evaluations', params), {}, toEvaluationPage)
      : realEvaluations(params)),
    evaluateSupplier: (id, body) => call(
      real(`/api/scm/suppliers/${id}/evaluations`, `/api/scm/suppliers/${id}/evaluations`),
      { method: 'POST', body: toEvaluationRequest(body) },
      toEvaluation
    ),

    // 采购：请购单
    requisitions: params => call(
      real(withQuery('/api/scm/requisitions', {
        keyword: params.keyword,
        status: toRealStatus('requisition', params.status),
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/purchase/requisitions', params)),
      {},
      toRequisitionPage
    ),
    requisition: id => call(
      real(`/api/scm/requisitions/${id}`, `/api/scm/purchase/requisitions/${id}`),
      {},
      toRequisition
    ),
    createRequisition: body => call(
      real('/api/scm/requisitions', '/api/scm/purchase/requisitions'),
      { method: 'POST', body: toRequisitionRequest(body) },
      toRequisition
    ),
    submitRequisition: id => call(
      real(`/api/scm/requisitions/${id}/submit`, `/api/scm/purchase/requisitions/${id}/submit`),
      { method: 'POST', body: {} },
      toRequisition
    ),
    approveRequisition: (id, body) => {
      if (mock) {
        return call(`/api/scm/purchase/requisitions/${id}/approve`, { method: 'POST', body }, toRequisition)
      }
      const action = body?.decision === 'REJECT' ? 'reject' : 'approve'
      return call(`/api/scm/requisitions/${id}/${action}`, { method: 'POST', body }, toRequisition)
    },
    convertRequisition: id => {
      if (mock) {
        return call(`/api/scm/purchase/requisitions/${id}/convert`, { method: 'POST', body: {} }, toRequisition)
      }
      return call(`/api/scm/requisitions/${id}/close`, { method: 'POST', body: {} }, toRequisition)
    },

    // 采购：询价比价
    rfqs: params => call(
      real(withQuery('/api/scm/rfqs', {
        keyword: params.keyword,
        status: toRealStatus('rfq', params.status),
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/purchase/rfqs', params)),
      {},
      toRfqPage
    ),
    rfq: id => call(real(`/api/scm/rfqs/${id}`, `/api/scm/purchase/rfqs/${id}`), {}, toRfq),
    createRfq: body => call(
      real('/api/scm/rfqs', '/api/scm/purchase/rfqs'),
      { method: 'POST', body },
      toRfq
    ),
    addRfqQuote: async (id, body) => {
      if (mock) {
        return call(`/api/scm/purchase/rfqs/${id}/quotes`, { method: 'POST', body }, quote => quote)
      }
      const detail = await request(`/api/scm/rfqs/${id}`)
      const rfq = detail.rfq || detail
      let lines = body.lines
      if (!lines?.length && rfq.requisitionId) {
        const requisition = await request(`/api/scm/requisitions/${rfq.requisitionId}`)
        lines = requisition.lines || []
      }
      const payload = {
        supplierId: body.supplierId,
        quoteNo: body.quoteNo,
        leadDays: body.leadTimeDays,
        validUntil: body.validUntil,
        remark: body.remark,
        lines: (lines || []).map(line => ({
          materialId: line.materialId,
          materialCode: line.materialCode,
          materialName: line.materialName,
          unit: line.unit,
          quantity: line.quantity,
          unitPrice: body.unitPrice ?? line.unitPrice
        }))
      }
      return call(`/api/scm/rfqs/${id}/quotes`, { method: 'POST', body: payload }, quote => quote)
    },
    compareRfq: id => (mock
      ? call(`/api/scm/purchase/rfqs/${id}/compare`, { method: 'POST', body: {} }, toRfq)
      : call(`/api/scm/rfqs/${id}`, {}, toRfq)),
    awardRfq: async (id, body) => {
      if (mock) {
        return call(`/api/scm/purchase/rfqs/${id}/award`, { method: 'POST', body }, toRfq)
      }
      await request(`/api/scm/rfqs/${id}/award`, {
        method: 'POST',
        body: { quoteId: body.quoteId, remark: body.reason || body.remark }
      })
      return call(`/api/scm/rfqs/${id}`, {}, toRfq)
    },

    // 采购：订单
    purchaseOrders: params => call(
      real(withQuery('/api/scm/orders', {
        keyword: params.keyword,
        status: toRealStatus('order', params.status),
        supplierId: params.supplierId,
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/purchase/orders', params)),
      {},
      toPurchaseOrderPage
    ),
    purchaseOrder: id => (mock
      ? call(`/api/scm/purchase/orders/${id}`, {}, toPurchaseOrder)
      : realOrder(id)),
    createPurchaseOrder: body => call(
      real('/api/scm/orders', '/api/scm/purchase/orders'),
      { method: 'POST', body: toPurchaseOrderRequest(body) },
      toPurchaseOrder
    ),
    submitPurchaseOrder: id => call(
      real(`/api/scm/orders/${id}/submit`, `/api/scm/purchase/orders/${id}/submit`),
      { method: 'POST', body: {} },
      toPurchaseOrder
    ),
    approvePurchaseOrder: (id, body) => {
      if (mock) {
        return call(`/api/scm/purchase/orders/${id}/approve`, { method: 'POST', body }, toPurchaseOrder)
      }
      if (body?.decision === 'REJECT') {
        return call(`/api/scm/orders/${id}/cancel`, {
          method: 'POST',
          body: { reason: body?.comment || '审批驳回' }
        }, toPurchaseOrder)
      }
      return call(`/api/scm/orders/${id}/approve`, { method: 'POST', body }, toPurchaseOrder)
    },
    receivePurchaseOrder: (id, body) => {
      if (mock) {
        return call(`/api/scm/purchase/orders/${id}/receipts`, {
          method: 'POST',
          body: toReceiptRequest({ ...body, type: 'RECEIPT' })
        }, toPurchaseOrder)
      }
      return (async () => {
        const receipt = await request(`/api/scm/orders/${id}/receipts`, {
          method: 'POST',
          body: toReceiptRequest({ ...body, type: 'RECEIPT' })
        })
        await request(`/api/scm/receipts/${receipt.id}/confirm`, { method: 'POST', body: {} })
        return realOrder(id)
      })()
    },
    returnPurchaseOrder: (id, body) => {
      if (mock) {
        return call(`/api/scm/purchase/orders/${id}/returns`, {
          method: 'POST',
          body: toReceiptRequest({ ...body, type: 'RETURN' })
        }, toPurchaseOrder)
      }
      return (async () => {
        const receipt = await request(`/api/scm/orders/${id}/receipts`, {
          method: 'POST',
          body: toReceiptRequest({ ...body, type: 'RETURN' })
        })
        await request(`/api/scm/receipts/${receipt.id}/confirm`, { method: 'POST', body: {} })
        return realOrder(id)
      })()
    },
    receipts: params => call(
      real(withQuery('/api/scm/receipts', {
        orderId: params.orderId,
        type: params.type,
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/purchase/receipts', params)),
      {},
      toReceiptPage
    ),
    priceLibrary: params => call(
      real(withQuery('/api/scm/prices', {
        materialId: params.materialId,
        materialCode: params.materialCode
      }), withQuery('/api/scm/purchase/price-library', params)),
      {},
      data => (mock ? data : toPricePage({ items: data || [] }))
    ),
    priceHistory: materialId => call(
      real(withQuery('/api/scm/prices', { materialId }), withQuery('/api/scm/purchase/price-history', { materialId })),
      {},
      payload => toPriceHistory(payload, materialId)
    ),

    // 库存与仓储
    warehouses: () => (mock
      ? call('/api/scm/inventory/warehouses', {}, toWarehouseList)
      : realWarehouses()),
    createWarehouse: body => call(
      real('/api/scm/warehouses', '/api/scm/inventory/warehouses'),
      { method: 'POST', body },
      item => toWarehouseList({ items: [item] }).items[0]
    ),
    addLocation: (warehouseId, body) => call(
      real(`/api/scm/warehouses/${warehouseId}/locations`, `/api/scm/inventory/warehouses/${warehouseId}/locations`),
      { method: 'POST', body },
      item => ({
        id: item.id,
        code: item.code,
        name: item.name,
        zone: item.zone || '',
        type: item.type || '',
        capacity: Number(item.capacity) || 0,
        used: Number(item.used) || 0,
        status: item.status || 'ACTIVE'
      })
    ),
    materials: params => call(
      real(withQuery('/api/scm/materials', {
        keyword: params.keyword,
        category: params.category,
        status: params.status
      }), withQuery('/api/scm/inventory/materials', params)),
      {},
      toMaterialPage
    ),
    createMaterial: body => call(
      real('/api/scm/materials', '/api/scm/inventory/materials'),
      {
        method: 'POST',
        body: {
          sku: body.code,
          name: body.name,
          spec: body.spec,
          unit: body.unit,
          category: body.category,
          batchManaged: Boolean(body.batchManaged),
          safetyStock: body.safetyStock,
          status: body.status || 'ACTIVE'
        }
      },
      toMaterial
    ),
    stock: params => call(
      real(withQuery('/api/scm/stocks', {
        warehouseId: params.warehouseId,
        materialId: params.materialId,
        keyword: params.keyword,
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/inventory/stock', params)),
      {},
      payload => (mock ? payload : toStockPage(payload))
    ),
    movements: params => call(
      real(withQuery('/api/scm/stock-movements', {
        warehouseId: params.warehouseId,
        materialId: params.materialId,
        limit: params.size
      }), withQuery('/api/scm/inventory/movements', params)),
      {},
      payload => (mock ? payload : toMovementPage(payload))
    ),
    createMovement: body => {
      if (mock) {
        return call('/api/scm/inventory/movements', { method: 'POST', body: toMovementRequest(body) })
      }
      if (body.type === 'TRANSFER') {
        return request('/api/scm/stocks/transfer', {
          method: 'POST',
          body: {
            materialId: body.materialId,
            fromWarehouseId: body.warehouseId,
            fromLocationId: body.locationId,
            batchNo: body.batchNo,
            toWarehouseId: body.targetWarehouseId,
            toLocationId: body.targetLocationId,
            quantity: body.quantity,
            remark: body.remark
          }
        })
      }
      if (body.type === 'OUTBOUND') {
        return request('/api/scm/stocks/issue', {
          method: 'POST',
          body: {
            materialId: body.materialId,
            warehouseId: body.warehouseId,
            locationId: body.locationId,
            batchNo: body.batchNo,
            quantity: body.quantity,
            sourceType: body.sourceType || 'MANUAL',
            sourceRef: body.sourceNo,
            remark: body.remark
          }
        })
      }
      return Promise.reject(new Error('契约未提供手工入库接口，请通过采购收货办理入库'))
    },
    stocktakes: params => call(
      real(withQuery('/api/scm/stocktakes', {
        status: toRealStatus('stocktake', params.status),
        keyword: params.keyword,
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/inventory/stocktakes', params)),
      {},
      toStocktakePage
    ),
    stocktake: id => call(
      real(`/api/scm/stocktakes/${id}`, `/api/scm/inventory/stocktakes/${id}`),
      {},
      toStocktake
    ),
    createStocktake: body => call(
      real('/api/scm/stocktakes', '/api/scm/inventory/stocktakes'),
      {
        method: 'POST',
        body: {
          warehouseId: body.warehouseId,
          name: body.name || body.owner,
          plannedDate: body.plannedAt || body.plannedDate,
          remark: body.remark
        }
      },
      toStocktake
    ),
    countStocktake: async (id, body) => {
      if (mock) {
        return call(`/api/scm/inventory/stocktakes/${id}/count`, { method: 'POST', body }, toStocktake)
      }
      const detail = await request(`/api/scm/stocktakes/${id}`)
      if (detail.status === 'DRAFT') {
        await request(`/api/scm/stocktakes/${id}/start`, { method: 'POST', body: {} })
      }
      for (const line of body.lines || []) {
        await request(`/api/scm/stocktakes/${id}/lines/${line.lineId}/count`, {
          method: 'POST',
          body: { countedQuantity: line.countedQty }
        })
      }
      return realStocktake(id)
    },
    closeStocktake: async id => {
      if (mock) {
        return call(`/api/scm/inventory/stocktakes/${id}/close`, { method: 'POST', body: {} }, toStocktake)
      }
      const detail = await request(`/api/scm/stocktakes/${id}`)
      if (detail.status === 'DRAFT') {
        await request(`/api/scm/stocktakes/${id}/start`, { method: 'POST', body: {} })
      }
      if (detail.status === 'COUNTING' || detail.status === 'DRAFT') {
        await request(`/api/scm/stocktakes/${id}/complete`, { method: 'POST', body: {} })
      }
      await request(`/api/scm/stocktakes/${id}/adjust`, { method: 'POST', body: {} })
      return realStocktake(id)
    },
    reservations: params => call(
      real(withQuery('/api/scm/reservations', {
        materialId: params.materialId,
        status: params.status
      }), withQuery('/api/scm/inventory/reservations', params)),
      {},
      toReservationPage
    ),
    createReservation: body => call(
      real('/api/scm/stocks/reserve', '/api/scm/inventory/reservations'),
      { method: 'POST', body: toReservationRequest(body) },
      toReservation
    ),
    releaseReservation: id => call(
      real(`/api/scm/reservations/${id}/release`, `/api/scm/inventory/reservations/${id}/release`),
      { method: 'POST', body: {} },
      toReservation
    ),
    alerts: () => {
      if (mock) {
        return call('/api/scm/inventory/alerts', {}, toAlerts)
      }
      return Promise.all([
        request('/api/scm/alerts'),
        fetchAllStocks()
      ]).then(([alerts, stocks]) => {
        const costByMaterial = new Map((stocks || []).map(item => [item.materialId, item.avgCost]))
        return toAlerts((alerts || []).map(item => ({
          ...item,
          avgCost: costByMaterial.get(item.materialId)
        })))
      })
    },
    valuation: () => (mock
      ? call('/api/scm/inventory/valuation', {}, toValuation)
      : fetchAllStocks().then(data => toValuation(data || []))),

    // 物流与运输：真实模式命中契约 /api/scm/**，mock 沿用 /api/scm/logistics/** 演示路由
    carriers: params => call(
      real(withQuery('/api/scm/carriers', {
        keyword: params.keyword,
        status: params.status && params.status !== 'ALL' ? params.status : undefined
      }), withQuery('/api/scm/logistics/carriers', params)),
      {},
      toCarrierPage
    ),
    carrier: id => (mock
      ? call(`/api/scm/logistics/carriers/${id}`, {}, toCarrier)
      : realCarrier(id)),
    carrierLanes: carrierId => call(
      real(`/api/scm/carriers/${carrierId}/lanes`,
        `/api/scm/logistics/carriers/${carrierId}/lanes`),
      {},
      toLaneList
    ),
    createCarrierLane: (carrierId, body) => call(
      real(`/api/scm/carriers/${carrierId}/lanes`,
        `/api/scm/logistics/carriers/${carrierId}/lanes`),
      { method: 'POST', body: mock ? body : toCarrierLaneRequest(body) },
      toLane
    ),
    updateCarrierStatus: (carrierId, status) => (mock
      ? call(`/api/scm/logistics/carriers/${carrierId}/status`,
        { method: 'PUT', body: { status } }, toCarrier)
      : realUpdateCarrierStatus(carrierId, status)),
    transportPlans: params => call(
      real(withQuery('/api/scm/transport-plans', {
        keyword: params.keyword,
        status: params.status && params.status !== 'ALL' ? toRealStatus('plan', params.status) : undefined,
        carrierId: params.carrierId,
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/logistics/plans', params)),
      {},
      toTransportPlanPage
    ),
    transportPlan: id => (mock
      ? call(`/api/scm/logistics/plans/${id}`, {}, toTransportPlan)
      : request(`/api/scm/transport-plans/${id}`).then(toTransportPlanDetail)),
    createTransportPlan: body => (mock
      ? call('/api/scm/logistics/plans',
        { method: 'POST', body: toTransportPlanRequest(body) }, toTransportPlan)
      : realCreatePlan(body)),
    dispatchTransportPlan: id => (mock
      ? call(`/api/scm/logistics/plans/${id}/dispatch`,
        { method: 'POST', body: {} }, toTransportPlan)
      : request(`/api/scm/transport-plans/${id}/dispatch`, { method: 'POST', body: {} })
        .then(() => request(`/api/scm/transport-plans/${id}`))
        .then(toTransportPlanDetail)),
    waybills: params => call(
      real(withQuery('/api/scm/shipments', {
        keyword: params.keyword,
        status: params.status && params.status !== 'ALL' ? toRealStatus('waybill', params.status) : undefined,
        carrierId: params.carrierId,
        page: params.page,
        size: params.size
      }), withQuery('/api/scm/logistics/waybills', params)),
      {},
      toWaybillPage
    ),
    waybill: id => (mock
      ? call(`/api/scm/logistics/waybills/${id}`, {}, toWaybill)
      : request(`/api/scm/shipments/${id}`).then(toWaybillDetail)),
    advanceWaybill: (id, body = {}) => (mock
      ? call(`/api/scm/logistics/waybills/${id}/advance`, { method: 'POST', body }, toWaybill)
      : request(`/api/scm/shipments/${id}/depart`,
        { method: 'POST', body: toDepartRequest(body) })
        .then(() => request(`/api/scm/shipments/${id}`))
        .then(toWaybillDetail)),
    signWaybill: (id, body = {}) => (mock
      ? call(`/api/scm/logistics/waybills/${id}/sign`, { method: 'POST', body }, toWaybill)
      : request(`/api/scm/shipments/${id}/deliver`,
        { method: 'POST', body: toDeliverRequest(body) })
        .then(() => request(`/api/scm/shipments/${id}`))
        .then(toWaybillDetail)),
    freightStatements: params => call(
      real(withQuery('/api/scm/freight-settlements', {
        status: params.status && params.status !== 'ALL' ? toRealStatus('freight', params.status) : undefined,
        carrierId: params.carrierId,
        periodNo: params.period && params.period !== 'ALL' ? params.period : undefined
      }), withQuery('/api/scm/logistics/freight-statements', params)),
      {},
      toFreightPage
    ),
    confirmFreightStatement: id => (mock
      ? call(`/api/scm/logistics/freight-statements/${id}/confirm`,
        { method: 'POST', body: {} },
        payload => toFreightPage({ items: [payload] }).items[0])
      : realConfirmFreight(id)),
    disputeFreightStatement: (id, body = {}) => (mock
      ? call(`/api/scm/logistics/freight-statements/${id}/dispute`,
        { method: 'POST', body },
        payload => toFreightPage({ items: [payload] }).items[0])
      : request(`/api/scm/freight-settlements/${id}/reconcile`,
        { method: 'POST', body: toReconcileRequest(body) }).then(toFreightStatement)),
    logisticsExceptions: params => call(
      real(withQuery('/api/scm/transport-exceptions', {
        status: params.status && params.status !== 'ALL'
          ? toRealStatus('exception', params.status) : undefined,
        type: params.type && params.type !== 'ALL' ? params.type : undefined,
        shipmentId: params.shipmentId
      }), withQuery('/api/scm/logistics/exceptions', params)),
      {},
      toLogisticsExceptionPage
    ),
    createLogisticsException: body => (mock
      ? call('/api/scm/logistics/exceptions',
        { method: 'POST', body: toExceptionRequest(body) }, toLogisticsException)
      : realCreateException(body)),
    handleLogisticsException: (id, body = {}) => (mock
      ? call(`/api/scm/logistics/exceptions/${id}/handle`,
        { method: 'POST', body }, toLogisticsException)
      : request(`/api/scm/transport-exceptions/${id}/close`, { method: 'POST', body: {} })
        .then(toLogisticsException)),
    claimLogisticsException: (id, body = {}) => (mock
      ? call(`/api/scm/logistics/exceptions/${id}/claim`,
        { method: 'POST', body }, toLogisticsException)
      : request(`/api/scm/transport-exceptions/${id}/claim`,
        { method: 'POST', body: toClaimRequest(body) }).then(toLogisticsException)),

    // 需求计划与补货：真实模式按契约组包，mock 沿用 /api/scm/replenishment/** 演示路由
    forecasts: params => (mock
      ? call(withQuery('/api/scm/replenishment/forecast', params), {}, toForecastPage)
      : realForecasts(params)),
    inventoryPolicies: params => (mock
      ? call(withQuery('/api/scm/replenishment/policies', params), {}, toInventoryPolicyPage)
      : realInventoryPolicies(params)),
    updateInventoryPolicy: (id, body) => (mock
      ? call(`/api/scm/replenishment/policies/${id}`,
        { method: 'PUT', body: toPolicyRequest(body) }, toInventoryPolicy)
      : realUpdateInventoryPolicy(id, body)),
    replenishSuggestions: params => call(
      real(withQuery('/api/scm/replenishment-suggestions', {
        periodNo: params.period && params.period !== 'ALL' ? params.period : undefined,
        type: params.type && params.type !== 'ALL' ? params.type : undefined,
        status: params.status && params.status !== 'ALL'
          ? toRealStatus('suggestion', params.status) : undefined
      }), withQuery('/api/scm/replenishment/suggestions', params)),
      {},
      toSuggestionPage
    ),
    createReplenishSuggestion: body => (mock
      ? call('/api/scm/replenishment/suggestions',
        { method: 'POST', body: toSuggestionRequest(body) }, toSuggestion)
      : realReplenishRun(body)),
    approveReplenishSuggestion: id => call(
      real(`/api/scm/replenishment-suggestions/${id}/accept`,
        `/api/scm/replenishment/suggestions/${id}/approve`),
      { method: 'POST', body: {} },
      toSuggestion
    ),
    executeReplenishSuggestion: id => call(
      real(`/api/scm/replenishment-suggestions/${id}/execute`,
        `/api/scm/replenishment/suggestions/${id}/execute`),
      { method: 'POST', body: {} },
      toSuggestion
    ),
    dismissReplenishSuggestion: (id, body = {}) => call(
      real(`/api/scm/replenishment-suggestions/${id}/reject`,
        `/api/scm/replenishment/suggestions/${id}/dismiss`),
      { method: 'POST', body: mock ? body : { reason: body.reason } },
      toSuggestion
    ),
    shortages: params => (mock
      ? call(withQuery('/api/scm/replenishment/shortages', params), {}, toShortagePage)
      : realShortages(params))
  }
}
