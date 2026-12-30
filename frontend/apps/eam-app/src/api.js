// 固定资产接口客户端：默认演示数据，显式开关切换真实接口 /api/eam/**
// - 环境变量 VITE_EAM_MOCK=0/1
// - URL ?eamMock=0/1（兼容 ?mock=0/1）
// - 界面右上角开关写入 localStorage fl.eam.mock
// - 未显式指定时：工作台嵌入且已有登录态走真实接口，独立预览无令牌走演示数据
// 路径、动作名与 ecosystem/contracts/openapi/eam.yaml 保持一致。
import { mockTransport } from './mock/transport'
import {
  toAccessPermissions,
  toAccessRecords,
  toActionRequest,
  toAllocationRequest,
  toAsset,
  toAssetDetail,
  toAssetPage,
  toAssetRequest,
  toBooking,
  toBookingPage,
  toBookingRequest,
  toCancelRequest,
  toCategoryRequest,
  toDepreciationPreview,
  toDepreciationRows,
  toDepreciationRun,
  toDepreciationRuns,
  toEnergyAllocations,
  toEnergyMeters,
  toFacilityBuildings,
  toFacilityOverview,
  toInventoryPlan,
  toInventoryPlans,
  toInventoryRequest,
  toLocationRequest,
  toMeetingRooms,
  toMeta,
  toMeterReading,
  toMeterReadingRequest,
  toOverview,
  toSeat,
  toSeatAssignRequest,
  toSeatPage,
  toVisitor,
  toVisitors,
  toVisitorActionRequest,
  toVisitorRequest,
  toWorkOrder,
  toWorkOrders,
  toWorkOrderActionRequest,
  toWorkOrderRequest,
  visitorActionPath
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.eam.mock'

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_EAM_MOCK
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
    const flag = search.get('eamMock') ?? search.get('mock')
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

function listOf(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  return payload?.items || []
}

const ALL_FILTER = 'ALL'

/** 只保留契约声明过的查询参数，下拉占位值「ALL」不作为查询条件 */
function facilityQuery(params = {}, keys = []) {
  const query = {}
  keys.forEach(key => {
    const value = params[key]
    if (value !== undefined && value !== null && value !== '' && value !== ALL_FILTER) {
      query[key] = value
    }
  })
  return query
}

function currentPeriodText() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

/**
 * 演示数据层仍由旧路径实现：仅在命中内置 mock 传输层时把契约路径别名回演示路径，
 * 不改 mock 数据与 mock 传输层本身的行为；真实模式一律走契约路径。
 */
function mockPathOf(path) {
  const [pathname, query = ''] = path.split('?')
  const suffix = query ? `?${query}` : ''
  const aliases = {
    '/api/eam/facility/access-rules': '/api/eam/facility/access/permissions',
    '/api/eam/facility/access-records': '/api/eam/facility/access/records',
    '/api/eam/facility/energy-meters': '/api/eam/facility/energy/meters',
    '/api/eam/facility/energy-readings': '/api/eam/facility/energy/readings',
    '/api/eam/facility/energy-allocations': '/api/eam/facility/energy/allocations'
  }
  if (aliases[pathname]) {
    return `${aliases[pathname]}${suffix}`
  }
  const workstation = pathname.match(
    /^\/api\/eam\/facility\/workstations(\/[^/]+\/(?:assign|release))?$/
  )
  if (workstation) {
    return `/api/eam/facility/seats${workstation[1] || ''}${suffix}`
  }
  const booking = pathname.match(/^\/api\/eam\/facility\/bookings(\/[^/]+\/cancel)?$/)
  if (booking) {
    return `/api/eam/facility/meeting-bookings${booking[1] || ''}${suffix}`
  }
  const visitor = pathname.match(/^\/api\/eam\/facility\/visitors(\/[^/]+)?(\/[a-z-]+)?$/)
  if (visitor) {
    const action = (visitor[2] || '').replace('/register', '/approve')
    return `/api/eam/visitor/appointments${visitor[1] || ''}${action}${suffix}`
  }
  return path
}

export function createApi({ token, apiBase = BASE, mock = isMockEnabled(), transport } = {}) {
  const mockLayer = mock ? transport || mockTransport : null

  /**
   * @param {object} [options.mockBody] 演示数据层使用的表单原始字段（真实接口一律使用契约请求体）
   */
  async function request(path, { method = 'GET', body, mockBody } = {}) {
    if (mockLayer) {
      const useMock = mockLayer === mockTransport
      return mockLayer.handle(useMock ? mockPathOf(path) : path, {
        method,
        body: useMock && mockBody !== undefined ? mockBody : body
      })
    }
    const headers = { 'Content-Type': 'application/json' }
    if (token) {
      headers.Authorization = `Bearer ${token}`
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
      const error = new Error('EAM 接口返回非 JSON 数据，请确认网关与 /api/eam 服务已就绪')
      error.status = response.status
      error.code = 'FL_API_BAD_PAYLOAD'
      throw error
    }
    return unwrap(payload)
  }

  /** 契约之外的可选聚合数据（如演示数据层未实现的房间列表）缺失时按空集处理 */
  async function optionalRequest(path) {
    try {
      return await request(path)
    } catch (error) {
      if (error?.status === 404) {
        return []
      }
      throw error
    }
  }

  return {
    mock: Boolean(mockLayer),

    metaOptions: async () => toMeta(await request('/api/eam/meta/options')),

    overview: async (period = '') => toOverview(await request(withQuery('/api/eam/overview', { period }))),

    assets: async (params = {}) => {
      // 契约中缺省即全部，前端下拉的「全部」占位值不参与查询
      const { status, categoryId, departmentId, locationId, ...rest } = params
      return toAssetPage(
        await request(
          withQuery('/api/eam/assets', {
            ...rest,
            status: status === 'ALL' ? '' : status,
            categoryId,
            departmentId,
            locationId
          })
        )
      )
    },

    asset: async id => toAssetDetail(await request(`/api/eam/assets/${id}`)),

    createAsset: async body =>
      toAsset(await request('/api/eam/assets', { method: 'POST', body: toAssetRequest(body) })),

    assetAction: async (id, action, body = {}) =>
      toAsset(
        await request(`/api/eam/assets/${id}/${action}`, {
          method: 'POST',
          body: toActionRequest(action, body)
        })
      ),

    depreciationPreview: async (period = '') =>
      toDepreciationPreview(
        await request(withQuery('/api/eam/depreciation/preview', { period }))
      ),

    depreciations: async (period = '') =>
      toDepreciationRuns(await request(withQuery('/api/eam/depreciation/runs', { period }))),

    depreciationDetail: async id =>
      toDepreciationRun(await request(`/api/eam/depreciation/runs/${id}`)),

    depreciationDetails: async (params = {}) =>
      toDepreciationRows(await request(withQuery('/api/eam/depreciation/details', params))),

    runDepreciation: async (period, operator = '') =>
      toDepreciationRun(
        await request('/api/eam/depreciation/runs', { method: 'POST', body: { period, remark: operator } })
      ),

    inventories: async () => toInventoryPlans(await request('/api/eam/inventory/plans')),

    inventoryPlan: async id =>
      toInventoryPlan(await request(`/api/eam/inventory/plans/${id}`), { withTasks: true }),

    createInventory: async body =>
      toInventoryPlan(
        await request('/api/eam/inventory/plans', { method: 'POST', body: toInventoryRequest(body) }),
        { withTasks: true }
      ),

    startInventory: async id =>
      toInventoryPlan(await request(`/api/eam/inventory/plans/${id}/start`, { method: 'POST' }), {
        withTasks: true
      }),

    closeInventory: async id =>
      toInventoryPlan(await request(`/api/eam/inventory/plans/${id}/close`, { method: 'POST' }), {
        withTasks: true
      }),

    checkInventoryTask: async (taskId, body = {}) =>
      request(`/api/eam/inventory/tasks/${taskId}/check`, { method: 'POST', body }),

    handleInventoryDifference: async (planId, taskId, body = {}) =>
      request(`/api/eam/inventory/plans/${planId}/differences`, {
        method: 'POST',
        body: { items: [{ taskId, action: body.action, remark: body.remark }] }
      }),

    registerInventorySurplus: async (planId, body = {}) =>
      request(`/api/eam/inventory/plans/${planId}/surplus`, { method: 'POST', body }),

    categories: async () => listOf(await request('/api/eam/categories')),

    createCategory: body =>
      request('/api/eam/categories', { method: 'POST', body: toCategoryRequest(body) }),

    updateCategory: (id, body) =>
      request(`/api/eam/categories/${id}`, { method: 'PUT', body: toCategoryRequest(body) }),

    locations: async () => listOf(await request('/api/eam/locations')),

    createLocation: body =>
      request('/api/eam/locations', { method: 'POST', body: toLocationRequest(body) }),

    updateLocation: (id, body) =>
      request(`/api/eam/locations/${id}`, { method: 'PUT', body: toLocationRequest(body) }),

    /* ---------- 设施与空间 ---------- */

    facilityOverview: async (period = '') =>
      toFacilityOverview(await request(withQuery('/api/eam/facility/overview', { period }))),

    /**
     * 楼宇列表只返回楼宇汇总，楼层/房间需按楼宇取层级（/buildings/{id}）；
     * 房间的工位占用由工位列表按 roomId 汇总回填，保证视图模型 buildings[].floors[].rooms 不变。
     */
    facilityBuildings: async (params = {}) => {
      const summaries = listOf(
        await request(
          withQuery('/api/eam/facility/buildings', facilityQuery(params, ['keyword', 'status']))
        )
      )
      const needDetail = summaries.some(
        item => !Array.isArray(item.floors) && !Array.isArray(item.children)
      )
      const hierarchy = needDetail
        ? await Promise.all(
            summaries.map(async item => {
              const detail = await request(`/api/eam/facility/buildings/${item.id}`)
              // 详情只保证楼层/房间层级，楼宇汇总字段（面积、占用率等）以列表为准
              return { ...detail, building: { ...item, ...(detail?.building || {}) } }
            })
          )
        : summaries
      const workstations = await optionalRequest('/api/eam/facility/workstations')
      return toFacilityBuildings(hierarchy, { seats: listOf(workstations) })
    },

    facilitySeats: async (params = {}) => {
      const [workstations, rooms] = await Promise.all([
        request(
          withQuery(
            '/api/eam/facility/workstations',
            facilityQuery(params, ['buildingId', 'floorId', 'status', 'keyword'])
          )
        ),
        optionalRequest('/api/eam/facility/rooms')
      ])
      return toSeatPage(workstations, { rooms: listOf(rooms) })
    },

    assignSeat: async (id, body = {}) =>
      toSeat(
        await request(`/api/eam/facility/workstations/${id}/assign`, {
          method: 'POST',
          body: toSeatAssignRequest(body),
          mockBody: body
        })
      ),

    releaseSeat: async id =>
      toSeat(await request(`/api/eam/facility/workstations/${id}/release`, { method: 'POST' })),

    meetingRooms: async (params = {}) =>
      toMeetingRooms(
        await request(
          withQuery(
            '/api/eam/facility/meeting-rooms',
            facilityQuery(params, ['keyword', 'buildingId', 'status'])
          )
        )
      ),

    bookings: async (params = {}) =>
      toBookingPage(
        await request(
          withQuery(
            '/api/eam/facility/bookings',
            facilityQuery(params, ['roomId', 'date', 'status', 'page', 'size'])
          )
        ),
        { date: params.date }
      ),

    createBooking: async body =>
      toBooking(
        await request('/api/eam/facility/bookings', {
          method: 'POST',
          body: toBookingRequest(body),
          mockBody: body
        })
      ),

    cancelBooking: async (id, body = {}) =>
      toBooking(
        await request(`/api/eam/facility/bookings/${id}/cancel`, {
          method: 'POST',
          body: toCancelRequest(body),
          mockBody: body
        })
      ),

    accessPermissions: async (params = {}) =>
      toAccessPermissions(
        await request(
          withQuery(
            '/api/eam/facility/access-rules',
            facilityQuery(params, ['subjectId', 'buildingId', 'status'])
          )
        )
      ),

    accessRecords: async (params = {}) =>
      toAccessRecords(
        await request(
          withQuery(
            '/api/eam/facility/access-records',
            facilityQuery(params, ['subjectId', 'buildingId', 'result', 'page', 'size'])
          )
        )
      ),

    /* ---------- 访客 ---------- */

    visitors: async (params = {}) =>
      toVisitors(
        await request(
          withQuery(
            '/api/eam/facility/visitors',
            facilityQuery(params, ['keyword', 'status', 'date', 'page', 'size'])
          )
        )
      ),

    createVisitor: async body =>
      toVisitor(
        await request('/api/eam/facility/visitors', {
          method: 'POST',
          body: toVisitorRequest(body),
          mockBody: body
        })
      ),

    // 视图动作 approve / reject 映射为契约动作 register / cancel
    visitorAction: async (id, action, body = {}) =>
      toVisitor(
        await request(`/api/eam/facility/visitors/${id}/${visitorActionPath(action)}`, {
          method: 'POST',
          body: toVisitorActionRequest(action, body),
          mockBody: body
        })
      ),

    // 表计的上次/本次读数与本期用量来自当期抄表记录（契约表计本身不含读数）
    energyMeters: async (params = {}) => {
      const [meters, readings] = await Promise.all([
        request(
          withQuery(
            '/api/eam/facility/energy-meters',
            facilityQuery(params, ['keyword', 'meterType', 'buildingId'])
          )
        ),
        optionalRequest(
          withQuery('/api/eam/facility/energy-readings', {
            period: params.period || currentPeriodText()
          })
        )
      ])
      return toEnergyMeters(meters, { readings: listOf(readings) })
    },

    energyAllocations: async (period = '') =>
      toEnergyAllocations(
        await request(withQuery('/api/eam/facility/energy-allocations', { period })),
        { period }
      ),

    recordMeterReading: async body =>
      toMeterReading(
        await request('/api/eam/facility/energy-readings', {
          method: 'POST',
          body: toMeterReadingRequest(body),
          mockBody: body
        })
      ),

    runAllocation: async (body = {}) =>
      toEnergyAllocations(
        await request('/api/eam/facility/energy-allocations', {
          method: 'POST',
          body: toAllocationRequest(body)
        }),
        { period: body.period }
      ),

    workOrders: async (params = {}) =>
      toWorkOrders(
        await request(
          withQuery(
            '/api/eam/facility/work-orders',
            facilityQuery(params, ['keyword', 'status', 'orderType', 'buildingId', 'page', 'size'])
          )
        )
      ),

    createWorkOrder: async body =>
      toWorkOrder(
        await request('/api/eam/facility/work-orders', {
          method: 'POST',
          body: toWorkOrderRequest(body),
          mockBody: body
        })
      ),

    workOrderAction: async (id, action, body = {}) => {
      // 契约完工要求 IN_PROGRESS；视图对已受理工单直接给「完成」，此处补一次开工流转
      if (action === 'complete') {
        const page = await request(withQuery('/api/eam/facility/work-orders', { page: 1, size: 100 }))
        const target = (page?.items || []).find(item => item.id === id)
        if (target?.status === 'ACCEPTED') {
          await request(`/api/eam/facility/work-orders/${id}/start`, {
            method: 'POST',
            body: {}
          })
        }
      }
      return toWorkOrder(
        await request(`/api/eam/facility/work-orders/${id}/${action}`, {
          method: 'POST',
          body: toWorkOrderActionRequest(action, body),
          mockBody: body
        })
      )
    }
  }
}
