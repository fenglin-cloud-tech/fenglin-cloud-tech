// 数据域应用数据访问：mock 开关、真实接口调用与集中适配层
// mock 默认开启；显式切换：VITE_BI_MOCK=0、?biMock=0、界面右上角开关（localStorage fl.bi.mock）
import { createMockTransport } from './mock/transport'
import {
  toAssetPage,
  toDashboardDetail,
  toDashboardPage,
  toDatasetDetail,
  toDatasetList,
  toGlossaryList,
  toMetricDetail,
  toMetricPage,
  toMetricRequest,
  toQualityRuleList,
  toQueryResult,
  toQuerySpec,
  toReport,
  toReportPage,
  toReportRequest,
  toScheduleRequest,
  toSubscription
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.bi.mock'

export function isMockEnabled() {
  const env = import.meta.env.VITE_BI_MOCK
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
    const flag = search.get('biMock') ?? search.get('mock')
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
  // 默认使用演示数据，真实模式必须显式切换
  return true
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
    const textContent = await response.text()
    let payload = null
    try {
      payload = textContent ? JSON.parse(textContent) : null
    } catch {
      payload = null
    }
    if (!response.ok) {
      const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
      error.code = payload?.code
      error.status = response.status
      throw error
    }
    if (payload === null && textContent) {
      const error = new Error('数据域接口返回非 JSON 数据，请确认网关与 /api/bi 服务已就绪')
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

  // 驾驶舱 KPI/图表数值来自 /refresh，详情与刷新合并后再交给视图模型
  async function dashboardWithValues(id, filters = {}, refreshFirst = false) {
    const detailPath = withQuery(`/api/bi/dashboards/${id}`, filters)
    const refreshPath = withQuery(`/api/bi/dashboards/${id}/refresh`, {})
    if (refreshFirst) {
      const refresh = await request(refreshPath, { method: 'POST', body: {} })
      const detail = await request(detailPath)
      return toDashboardDetail(detail, refresh?.widgets || [])
    }
    const detail = await request(detailPath)
    const refresh = await request(refreshPath, { method: 'POST', body: {} })
    return toDashboardDetail(detail, refresh?.widgets || [])
  }

  return {
    mock,
    transport: mockTransport,

    // 经营分析驾驶舱
    dashboards: params => call(
      withQuery('/api/bi/dashboards', {
        keyword: params?.keyword,
        status: params?.status,
        domain: params?.domain,
        page: params?.page,
        size: params?.size
      }),
      {},
      toDashboardPage
    ),
    dashboard: (id, filters = {}) => (mock
      ? call(withQuery(`/api/bi/dashboards/${id}`, filters), {}, toDashboardDetail)
      : dashboardWithValues(id, filters)),
    refreshDashboard: (id, filters = {}) => (mock
      ? call(
        withQuery(`/api/bi/dashboards/${id}/refresh`, filters),
        { method: 'POST', body: {} },
        toDashboardDetail
      )
      : dashboardWithValues(id, filters, true)),
    publishDashboard: id => call(
      `/api/bi/dashboards/${id}/publish`,
      { method: 'POST', body: {} },
      data => toDashboardDetail(data)
    ),

    // 自助分析
    datasets: () => call('/api/bi/datasets', {}, toDatasetList),
    dataset: id => call(`/api/bi/datasets/${id}`, {}, toDatasetDetail),
    query: ({ datasetId, ...query }) => call(
      `/api/bi/datasets/${datasetId}/query`,
      { method: 'POST', body: toQuerySpec(query) },
      toQueryResult
    ),
    reports: async params => {
      const path = withQuery('/api/bi/reports', {
        keyword: params?.keyword,
        page: params?.page,
        size: params?.size
      })
      if (mock) {
        return call(path, {}, toReportPage)
      }
      const [page, schedules] = await Promise.all([
        request(path),
        request('/api/bi/schedules').catch(() => [])
      ])
      return toReportPage(page, Array.isArray(schedules) ? schedules : [])
    },
    saveReport: body => call(
      '/api/bi/reports',
      { method: 'POST', body: toReportRequest(body) },
      toReport
    ),
    subscribeReport: (id, body) => call(
      `/api/bi/reports/${id}/schedules`,
      { method: 'POST', body: toScheduleRequest(body) },
      data => toSubscription(data, body)
    ),
    reportResult: async report => {
      if (mock) {
        return request('/api/bi/query', {
          method: 'POST',
          body: { datasetId: report.datasetId, ...report.query }
        })
      }
      // 已保存报表按契约执行 /run，避免把报表定义当作临时查询提交
      const execution = await request(`/api/bi/reports/${report.id}/run`, {
        method: 'POST',
        body: {}
      })
      return toQueryResult(execution?.result)
    },

    // 指标与数据资产
    metrics: params => call(
      withQuery('/api/bi/metrics', {
        keyword: params?.keyword,
        domain: params?.domain,
        status: params?.status,
        page: params?.page,
        size: params?.size
      }),
      {},
      toMetricPage
    ),
    metric: id => call(`/api/bi/metrics/${id}`, {}, toMetricDetail),
    updateMetric: (id, body) => call(
      `/api/bi/metrics/${id}`,
      { method: 'PUT', body },
      toMetricDetail
    ),
    metricRequest: (metric, body) => toMetricRequest(metric, body),
    assets: params => call(
      withQuery('/api/bi/assets', {
        keyword: params?.keyword,
        // 契约查询参数为 assetType，视图模型的筛选值统一叫 type
        assetType: params?.type,
        page: params?.page,
        size: params?.size
      }),
      {},
      toAssetPage
    ),
    qualityRules: params => call(
      withQuery('/api/bi/quality-rules', { keyword: params?.keyword, status: params?.status }),
      {},
      toQualityRuleList
    ),
    checkQualityRule: id => call(
      `/api/bi/quality-rules/${id}/check`,
      { method: 'POST', body: {} },
      data => data
    ),
    glossary: params => call(
      withQuery('/api/bi/glossary', { keyword: params?.keyword }),
      {},
      toGlossaryList
    )
  }
}
