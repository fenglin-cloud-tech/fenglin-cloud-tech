// 物流控制塔数据访问：mock 开关、真实接口调用与契约归一化
// mock 默认开启；显式切换：VITE_TMS_MOCK=0、?tmsMock=0、界面右上角开关（localStorage fl.tms.mock）
import { createMockTransport } from './mock/transport'
import { createSeed } from './mock/data'
import {
  normalizeAlert,
  normalizeAlertPage,
  normalizeCalcDetail,
  normalizeCalcPage,
  normalizeDispatchDetail,
  normalizeDispatchPage,
  normalizeGeofence,
  normalizeMeta,
  normalizeOptimizeResult,
  normalizeOrderDetail,
  normalizeOrderPage,
  normalizeReconDetail,
  normalizeReconPage,
  normalizeRule,
  normalizeRuleDetail,
  normalizeShift,
  normalizeTemperature,
  normalizeTrack,
  normalizeVehicle
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.tms.mock'

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_TMS_MOCK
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
    const flag = search.get('tmsMock') ?? search.get('mock')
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
  // 工作台嵌入且已有登录态 → 真实接口；独立预览 → 演示数据
  return !hasToken
}

export function persistMockEnabled(enabled) {
  try {
    window.localStorage.setItem(MOCK_STORAGE_KEY, enabled ? '1' : '0')
  } catch {
    // 隐私模式忽略
  }
}

function withQuery(path, params = {}) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '' && value !== 'ALL') {
      search.append(key, String(value))
    }
  })
  const text = search.toString()
  return text ? `${path}?${text}` : path
}

function unwrap(payload) {
  if (payload && typeof payload === 'object' && 'code' in payload && 'data' in payload) {
    if (payload.code !== 'OK' && payload.code !== '0' && payload.code !== 0) {
      const error = new Error(payload.message || payload.code)
      error.code = payload.code
      error.requestId = payload.requestId
      throw error
    }
    return payload.data
  }
  return payload
}

function idempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `tms-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function isNotFound(error) {
  return error?.status === 404 || error?.code === 'FL404404' || /404|not found/i.test(error?.message || '')
}

export function createApi({
  token,
  tenantId,
  userName = '',
  apiBase = BASE,
  mock = isMockEnabled(),
  latency
} = {}) {
  const transport = mock
    ? createMockTransport(createSeed(), { userName, delay: latency })
    : null

  async function request(method, path, { query, body, headers = {}, raw = false } = {}) {
    if (mock) {
      return transport.request({ method, path, query, body, headers })
    }
    const url = `${apiBase}${withApiVersion(withQuery(path, query))}`
    const init = {
      method,
      headers: {
        Accept: raw ? '*/*' : 'application/json',
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(tenantId ? { 'X-Tenant-Id': tenantId } : {}),
        ...(method !== 'GET' ? { 'Idempotency-Key': idempotencyKey() } : {}),
        ...headers
      }
    }
    if (body !== undefined) {
      init.body = JSON.stringify(body)
    }
    const response = await fetch(url, init)
    if (!response.ok) {
      let detail = null
      try {
        detail = await response.json()
      } catch {
        // 非 JSON 错误体
      }
      const error = new Error(detail?.message || `请求失败（${response.status}）`)
      error.status = response.status
      error.code = detail?.code
      error.requestId = detail?.requestId
      throw error
    }
    if (raw) {
      return response
    }
    const payload = await response.json()
    return unwrap(payload)
  }

  async function ordersList(params = {}) {
    const data = await request('GET', '/api/scm/tms/orders', {
      query: {
        keyword: params.keyword,
        status: params.status,
        siteId: params.siteId,
        customerId: params.customerId,
        sourceType: params.sourceType,
        page: params.page,
        size: params.size
      }
    })
    return normalizeOrderPage(data)
  }

  async function meta() {
    if (mock) {
      return normalizeMeta(await request('GET', '/api/scm/tms/meta'))
    }
    try {
      return normalizeMeta(await request('GET', '/api/scm/tms/meta'))
    } catch (error) {
      if (!(isNotFound(error) || error?.status === 403)) {
        // 主数据聚合接口未就绪时继续走分源加载
      }
    }
    const result = { sites: [], customers: [], carriers: [], lanes: [], vehicles: [], drivers: [], shifts: [] }
    const [carriers, vehicles, orders, drivers, shifts] = await Promise.all([
      request('GET', '/api/scm/carriers').catch(() => []),
      request('GET', '/api/scm/tms/vehicles').catch(() => []),
      ordersList({ size: 100 }).catch(() => ({ items: [] })),
      request('GET', '/api/scm/tms/drivers').catch(() => []),
      request('GET', '/api/scm/tms/driver-shifts').catch(() => [])
    ])
    result.carriers = (carriers || []).map(item => ({
      id: item.id,
      code: item.code,
      name: item.name,
      carrierType: item.carrierType || 'EXTERNAL',
      serviceLevel: item.serviceLevel,
      settlementCycle: item.settlementCycle,
      currency: item.currency || 'CNY',
      status: item.status || 'ACTIVE',
      contactName: item.contactName,
      contactPhone: item.contactPhone
    }))
    result.vehicles = (vehicles || []).map(normalizeVehicle)
    result.drivers = (drivers || []).map(item => ({
      id: item.id,
      name: item.name || item.driverName,
      phone: item.phone,
      licenseType: item.driverLicenseType || item.licenseClass,
      licenseClass: item.licenseClass || item.driverLicenseType,
      licenseValidTo: item.licenseValidTo,
      qualificationValidTo: item.qualificationValidTo,
      siteId: item.siteId
    }))
    result.shifts = (shifts || []).map(normalizeShift)
    const siteMap = new Map()
    const customerMap = new Map()
    ;(orders.items || []).forEach(order => {
      if (order.siteId && !siteMap.has(order.siteId)) {
        siteMap.set(order.siteId, {
          id: order.siteId,
          name: order.siteId,
          city: order.origin?.city || ''
        })
      }
      if (order.customerId && !customerMap.has(order.customerId)) {
        customerMap.set(order.customerId, {
          id: order.customerId,
          name: order.customerName || order.customerId,
          contactName: '',
          contactPhone: '',
          city: order.origin?.city || ''
        })
      }
    })
    result.sites = [...siteMap.values()]
    result.customers = [...customerMap.values()]
    return result
  }

  const api = {
    meta,
    overview: async () => {
      const [orders, alerts, dispatches, calcs, recons] = await Promise.all([
        ordersList({ page: 1, size: 1 }).catch(() => ({ total: 0, statusCounts: {} })),
        request('GET', '/api/scm/tms/alerts', { query: { status: 'OPEN', page: 1, size: 1 } })
          .catch(() => ({ total: 0 })),
        request('GET', '/api/scm/tms/dispatches', { query: { status: 'IN_PROGRESS', page: 1, size: 1 } })
          .catch(() => ({ total: 0 })),
        request('GET', '/api/scm/freight/calcs', { query: { status: 'DRAFT', page: 1, size: 1 } })
          .catch(() => ({ total: 0 })),
        request('GET', '/api/scm/freight/reconciliations', { query: { status: 'CONFIRMING', page: 1, size: 1 } })
          .catch(() => ({ total: 0 }))
      ])
      const counts = orders.statusCounts || {}
      return {
        draft: Number(counts.DRAFT || 0),
        submitted: Number(counts.SUBMITTED || 0),
        confirmed: Number(counts.CONFIRMED || 0),
        inTransit: Number(counts.IN_TRANSIT || 0) + Number(counts.DISPATCHED || 0),
        openAlerts: Number(alerts.total || 0),
        activeDispatches: Number(dispatches.total || 0),
        draftCalcs: Number(calcs.total || 0),
        pendingRecons: Number(recons.total || 0)
      }
    },
    orders: {
      list: ordersList,
      get: async id => normalizeOrderDetail(await request('GET', `/api/scm/tms/orders/${encodeURIComponent(id)}`)),
      create: async body => normalizeOrderDetail(await request('POST', '/api/scm/tms/orders', { body })),
      submit: async (id, version) => normalizeOrderDetail(
        await request('POST', `/api/scm/tms/orders/${encodeURIComponent(id)}/submit`, { body: { version } })),
      confirm: async (id, body) => normalizeOrderDetail(
        await request('POST', `/api/scm/tms/orders/${encodeURIComponent(id)}/confirm`, { body })),
      cancel: async (id, body) => normalizeOrderDetail(
        await request('POST', `/api/scm/tms/orders/${encodeURIComponent(id)}/cancel`, { body })),
      split: async (id, body) => normalizeOrderDetail(
        await request('POST', `/api/scm/tms/orders/${encodeURIComponent(id)}/split`, { body })),
      resync: async id => normalizeOrderDetail(
        await request('POST', `/api/scm/tms/orders/${encodeURIComponent(id)}/resync`))
    },
    dispatches: {
      list: async params => normalizeDispatchPage(await request('GET', '/api/scm/tms/dispatches', {
        query: {
          dispatchDate: params?.dispatchDate,
          siteId: params?.siteId,
          vehicleId: params?.vehicleId,
          driverId: params?.driverId,
          status: params?.status,
          page: params?.page,
          size: params?.size
        }
      })),
      get: async id => normalizeDispatchDetail(
        await request('GET', `/api/scm/tms/dispatches/${encodeURIComponent(id)}`)),
      create: async body => normalizeDispatchDetail(
        await request('POST', '/api/scm/tms/dispatches', { body })),
      assign: async (id, body) => normalizeDispatchDetail(
        await request('POST', `/api/scm/tms/dispatches/${encodeURIComponent(id)}/assign`, { body })),
      reassign: async (id, body) => normalizeDispatchDetail(
        await request('POST', `/api/scm/tms/dispatches/${encodeURIComponent(id)}/reassign`, { body })),
      start: async (id, body) => normalizeDispatchDetail(
        await request('POST', `/api/scm/tms/dispatches/${encodeURIComponent(id)}/start`, { body })),
      complete: async (id, body) => normalizeDispatchDetail(
        await request('POST', `/api/scm/tms/dispatches/${encodeURIComponent(id)}/complete`, { body })),
      adjust: async (id, body) => normalizeDispatchDetail(
        await request('POST', `/api/scm/tms/dispatches/${encodeURIComponent(id)}/adjust`, { body })),
      cancel: async (id, body) => normalizeDispatchDetail(
        await request('POST', `/api/scm/tms/dispatches/${encodeURIComponent(id)}/cancel`, { body })),
      optimize: async body => {
        let data
        try {
          data = await request('POST', '/api/scm/tms/routes/optimize', { body })
        } catch (error) {
          if (!isNotFound(error)) {
            throw error
          }
          // 兼容后端当前挂载路径；契约路径优先
          data = await request('POST', '/api/scm/tms/dispatch/routes/optimize', { body })
        }
        return normalizeOptimizeResult(data)
      }
    },
    vehicles: {
      list: async params => (await request('GET', '/api/scm/tms/vehicles', {
        query: { keyword: params?.keyword, siteId: params?.siteId, status: params?.status }
      })).map(normalizeVehicle),
      create: async body => normalizeVehicle(await request('POST', '/api/scm/tms/vehicles', { body })),
      update: async (id, body) => normalizeVehicle(
        await request('PUT', `/api/scm/tms/vehicles/${encodeURIComponent(id)}`, { body }))
    },
    shifts: {
      list: async params => (await request('GET', '/api/scm/tms/driver-shifts', {
        query: { driverId: params?.driverId, shiftDate: params?.shiftDate }
      })).map(normalizeShift),
      create: async body => normalizeShift(await request('POST', '/api/scm/tms/driver-shifts', { body })),
      close: async (id, body) => normalizeShift(
        await request('POST', `/api/scm/tms/driver-shifts/${encodeURIComponent(id)}/close`, { body }))
    },
    tracking: {
      track: async shipmentId => normalizeTrack(
        await request('GET', `/api/scm/tms/shipments/${encodeURIComponent(shipmentId)}/track`)),
      temperatures: async shipmentId => normalizeTemperature(
        await request('GET', `/api/scm/tms/shipments/${encodeURIComponent(shipmentId)}/temperatures`)),
      exportTemperatures: async shipmentId => {
        if (mock) {
          const csv = await request('GET',
            `/api/scm/tms/shipments/${encodeURIComponent(shipmentId)}/temperatures/export`)
          return { text: csv, filename: `temperature-${shipmentId}.csv` }
        }
        const response = await request('GET',
          `/api/scm/tms/shipments/${encodeURIComponent(shipmentId)}/temperatures/export`, { raw: true })
        return {
          blob: await response.blob(),
          filename: `temperature-${shipmentId}.csv`
        }
      },
      geofences: {
        list: async params => (await request('GET', '/api/scm/tms/geofences', {
          query: { siteId: params?.siteId, purpose: params?.purpose, status: params?.status }
        })).map(normalizeGeofence),
        create: async body => normalizeGeofence(
          await request('POST', '/api/scm/tms/geofences', { body })),
        update: async (id, body) => normalizeGeofence(
          await request('PUT', `/api/scm/tms/geofences/${encodeURIComponent(id)}`, { body })),
        disable: async (id, version) => normalizeGeofence(
          await request('POST', `/api/scm/tms/geofences/${encodeURIComponent(id)}/disable`, {
            body: { version }
          }))
      },
      alerts: {
        list: async params => normalizeAlertPage(await request('GET', '/api/scm/tms/alerts', {
          query: {
            alertType: params?.alertType,
            status: params?.status,
            shipmentId: params?.shipmentId,
            page: params?.page,
            size: params?.size
          }
        })),
        ack: async (id, note) => normalizeAlert(
          await request('POST', `/api/scm/tms/alerts/${encodeURIComponent(id)}/ack`, { body: { note } })),
        close: async (id, note) => normalizeAlert(
          await request('POST', `/api/scm/tms/alerts/${encodeURIComponent(id)}/close`, { body: { note } })),
        escalate: async (id, body) => normalizeAlert(
          await request('POST', `/api/scm/tms/alerts/${encodeURIComponent(id)}/escalate`, { body }))
      }
    },
    freight: {
      rules: {
        list: async params => {
          const data = await request('GET', '/api/scm/freight/rules', {
            query: { direction: params?.direction, partyId: params?.partyId, status: params?.status }
          })
          const items = Array.isArray(data) ? data : (data?.items || [])
          return items.map(normalizeRule)
        },
        get: async id => normalizeRuleDetail(
          await request('GET', `/api/scm/freight/rules/${encodeURIComponent(id)}`)),
        create: async body => normalizeRuleDetail(
          await request('POST', '/api/scm/freight/rules', { body })),
        publish: async id => normalizeRuleDetail(
          await request('POST', `/api/scm/freight/rules/${encodeURIComponent(id)}/publish`)),
        supersede: async (id, replacedByRuleId) => normalizeRuleDetail(
          await request('POST', `/api/scm/freight/rules/${encodeURIComponent(id)}/supersede`, {
            body: { replacedByRuleId }
          }))
      },
      calculate: async body => normalizeCalcDetail(
        await request('POST', '/api/scm/freight/calculate', { body })),
      calcs: {
        list: async params => normalizeCalcPage(await request('GET', '/api/scm/freight/calcs', {
          query: {
            billFrom: params?.billFrom,
            billTo: params?.billTo,
            partyId: params?.partyId,
            status: params?.status,
            page: params?.page,
            size: params?.size
          }
        })),
        get: async id => normalizeCalcDetail(
          await request('GET', `/api/scm/freight/calcs/${encodeURIComponent(id)}`)),
        confirm: async id => normalizeCalcDetail(
          await request('POST', `/api/scm/freight/calcs/${encodeURIComponent(id)}/confirm`)),
        adjust: async (id, body) => normalizeCalcDetail(
          await request('POST', `/api/scm/freight/calcs/${encodeURIComponent(id)}/adjust`, { body })),
        void: async (id, reason) => normalizeCalcDetail(
          await request('POST', `/api/scm/freight/calcs/${encodeURIComponent(id)}/void`, {
            body: { reason }
          }))
      },
      recons: {
        list: async params => normalizeReconPage(await request('GET', '/api/scm/freight/reconciliations', {
          query: {
            direction: params?.direction,
            partyId: params?.partyId,
            status: params?.status,
            page: params?.page,
            size: params?.size
          }
        })),
        get: async id => normalizeReconDetail(
          await request('GET', `/api/scm/freight/reconciliations/${encodeURIComponent(id)}`)),
        create: async body => normalizeReconDetail(
          await request('POST', '/api/scm/freight/reconciliations', { body })),
        resolve: async (id, lineId, body) => normalizeReconDetail(
          await request('POST',
            `/api/scm/freight/reconciliations/${encodeURIComponent(id)}/lines/${encodeURIComponent(lineId)}/resolve`,
            { body })),
        confirm: async (id, body) => normalizeReconDetail(
          await request('POST', `/api/scm/freight/reconciliations/${encodeURIComponent(id)}/confirm`, { body }))
      }
    }
  }
  return api
}
