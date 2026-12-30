// 智能域应用数据访问：mock 开关、真实接口调用与集中适配层
// mock 默认开启；显式切换：VITE_AI_MOCK=0、?aiMock=0、界面右上角开关（localStorage fl.ai.mock）
// 真实模式严格按 ecosystem/contracts/openapi/ai.yaml 调用；契约未提供的聚合（总览、批次、
// 会话）在此按契约端点组合，不虚构后端能力。
import { createMockTransport } from './mock/transport'
import {
  anomalyKey,
  toAnomalyDetail,
  toAnomalyList,
  toAssistantAnswer,
  toAssistantSession,
  toAssistantSessions,
  toAuditBatchResult,
  toAuditOverview,
  toAuditReviewResult,
  toAuditTicketDetail,
  toForecastOverview,
  toForecastRunResult,
  toRiskCustomerDetail,
  toRiskOverview
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.ai.mock'
const REVIEW_ACTION_TO_DECISION = {
  APPROVE: 'CONFIRM',
  RETURN: 'REJECT',
  ESCALATE: 'ESCALATE'
}

export function isMockEnabled() {
  const env = import.meta.env.VITE_AI_MOCK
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
    const flag = search.get('aiMock') ?? search.get('mock')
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

function parseSubject(dimension) {
  const value = String(dimension || '')
  if (!value || value === 'ALL') {
    return { subjectType: '', subjectId: '' }
  }
  const [subjectType, ...rest] = value.split(':')
  return { subjectType, subjectId: rest.join(':') }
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
  // 契约无异常详情端点：列表查询时缓存，详情按 id 回查列表
  const anomalyCache = new Map()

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
      throw new Error('智能域接口返回非 JSON 数据，请确认网关与 /api/ai 服务已就绪')
    }
    return unwrap(payload)
  }

  // mock 传输层直接返回视图模型；真实模式统一经 backend.js 按契约适配
  async function call(path, options, adapter) {
    const data = await request(path, options)
    return mock ? data : (adapter ? adapter(data) : data)
  }

  async function loadForecast(params = {}) {
    const targetType = params.metric === 'cashflow' ? 'CASHFLOW' : 'SALES'
    const subject = parseSubject(params.dimension)
    const [profiles, runPage] = await Promise.all([
      request(withQuery('/api/ai/forecast/models', { targetType })),
      request(withQuery('/api/ai/forecast/runs', {
        targetType,
        subjectId: subject.subjectId,
        page: 1,
        size: 20
      }))
    ])
    const runs = runPage?.items || []
    const wanted = String(params.modelId || '')
    const run = runs.find(item => wanted && (item.modelCode === wanted || item.algorithm === wanted))
      || runs[0]
      || null
    let detail = null
    let accuracy = null
    if (run) {
      ;[detail, accuracy] = await Promise.all([
        request(`/api/ai/forecast/runs/${encodeURIComponent(run.id)}`),
        request(`/api/ai/forecast/runs/${encodeURIComponent(run.id)}/accuracy`)
      ])
    }
    return toForecastOverview({ models: profiles || [], runs, detail, accuracy, query: params })
  }

  async function loadAuditCases() {
    const page = await request('/api/ai/audit/cases?page=1&size=100')
    return page?.items || []
  }

  return {
    mock,
    transport: mockTransport,

    // 经营预测
    forecast: params => (mock
      ? call(
        withQuery('/api/ai/forecast/overview', {
          metric: params?.metric,
          dimension: params?.dimension,
          periods: params?.periods,
          modelId: params?.modelId
        }),
        {},
        toForecastOverview
      )
      : loadForecast(params)),
    runForecast: async body => {
      if (mock) {
        return call('/api/ai/forecast/runs', { method: 'POST', body }, toForecastRunResult)
      }
      const subject = parseSubject(body.dimension)
      const created = await request('/api/ai/forecast/runs', {
        method: 'POST',
        body: {
          targetType: body.metric === 'cashflow' ? 'CASHFLOW' : 'SALES',
          ...(subject.subjectType ? {
            subjectType: subject.subjectType,
            subjectId: subject.subjectId
          } : {}),
          modelCode: body.modelId,
          horizon: Number(body.periods) || 3
        }
      })
      const overview = await loadForecast({
        metric: body.metric,
        dimension: `${created.run.subjectType}:${created.run.subjectId}`,
        periods: created.run.horizon,
        modelId: created.run.modelCode
      })
      return toForecastRunResult({ overview })
    },

    // 风险预警
    riskCustomers: async params => {
      if (mock) {
        return call(
          withQuery('/api/ai/risk/customers', {
            level: params?.level,
            owner: params?.owner,
            keyword: params?.keyword,
            page: params?.page,
            size: params?.size
          }),
          {},
          toRiskOverview
        )
      }
      const [churn, alerts] = await Promise.all([
        request(withQuery('/api/ai/risk/churn', {
          level: params?.level,
          keyword: params?.keyword
        })),
        request('/api/ai/risk/alerts')
      ])
      return toRiskOverview({ churn: churn || [], alerts: alerts || [] })
    },
    riskCustomer: async id => {
      if (mock) {
        return call(`/api/ai/risk/customers/${encodeURIComponent(id)}`, {},
          toRiskCustomerDetail)
      }
      const [churn, alerts] = await Promise.all([
        request(`/api/ai/risk/churn/${encodeURIComponent(id)}`),
        request('/api/ai/risk/alerts')
      ])
      const alert = (alerts || []).find(item => item.subjectId === id
        && item.riskType === 'CHURN') || null
      return toRiskCustomerDetail(churn, alert)
    },
    // 契约未提供跟进记录端点：真实模式下由视图禁用（风险处置在 CRM 客户成功流程内）
    followUpCustomer: async (id, body) => {
      if (mock) {
        return call(`/api/ai/risk/customers/${encodeURIComponent(id)}/follow-ups`,
          { method: 'POST', body }, payload => payload)
      }
      throw new Error('契约未提供风险跟进端点，真实模式下请通过客户成功流程记录跟进')
    },
    anomalies: async params => {
      if (mock) {
        return call(
          withQuery('/api/ai/risk/anomalies', {
            level: params?.level,
            status: params?.status,
            keyword: params?.keyword
          }),
          {},
          toAnomalyList
        )
      }
      const severity = ['HIGH', 'MEDIUM', 'LOW'].includes(params?.level) ? params.level : undefined
      const [points, alerts] = await Promise.all([
        request(withQuery('/api/ai/risk/anomalies', { severity })),
        request('/api/ai/risk/alerts')
      ])
      const overview = toAnomalyList({ items: points || [], alerts: alerts || [] })
      overview.items.forEach(item => anomalyCache.set(item.id, item))
      const keyword = String(params?.keyword || '').trim()
      const status = params?.status && params.status !== 'ALL' ? params.status : ''
      const items = overview.items.filter(item => {
        if (status && item.status !== status) {
          return false
        }
        if (!keyword) {
          return true
        }
        return [item.title, item.metric, item.entity].some(value => String(value).includes(keyword))
      })
      return { ...overview, items, total: items.length }
    },
    anomaly: async id => {
      if (mock) {
        return call(`/api/ai/risk/anomalies/${encodeURIComponent(id)}`, {}, toAnomalyDetail)
      }
      if (!anomalyCache.size) {
        await request('/api/ai/risk/anomalies').then(points => {
          toAnomalyList({ items: points || [], alerts: [] }).items
            .forEach(item => anomalyCache.set(item.id, item))
        })
      }
      const cached = anomalyCache.get(id)
      if (!cached) {
        throw new Error(`异常事件不存在或已过期：${id}`)
      }
      return { ...cached, points: [] }
    },

    // 智能审单
    auditOverview: async params => {
      if (mock) {
        return call(
          withQuery('/api/ai/audit/overview', {
            status: params?.status,
            level: params?.level,
            type: params?.type,
            keyword: params?.keyword
          }),
          {},
          toAuditOverview
        )
      }
      // 契约无汇总端点：一次取回全量单据，按状态 / 风险 / 类型 / 关键词在适配层过滤与汇总
      const allCases = await loadAuditCases()
      const status = params?.status && params.status !== 'ALL' ? params.status : ''
      const level = params?.level && params.level !== 'ALL' ? params.level : ''
      const type = params?.type || ''
      const keyword = String(params?.keyword || '').trim()
      const cases = allCases.filter(item => {
        if (status && item.status !== status) {
          return false
        }
        if (level && item.riskLevel !== level) {
          return false
        }
        if (type && item.docType !== type) {
          return false
        }
        if (!keyword) {
          return true
        }
        return [item.caseNo, item.docNo, item.title, item.applicantName, item.department,
          item.vendorName].some(value => String(value || '').includes(keyword))
      })
      return toAuditOverview({ cases, allCases })
    },
    auditTicket: async id => {
      if (mock) {
        return call(`/api/ai/audit/tickets/${encodeURIComponent(id)}`, {},
          toAuditTicketDetail)
      }
      const detail = await request(`/api/ai/audit/cases/${encodeURIComponent(id)}`)
      return toAuditTicketDetail({
        reviewCase: detail?.reviewCase || null,
        findings: detail?.findings || []
      })
    },
    reviewTicket: async (id, body) => {
      if (mock) {
        return call(`/api/ai/audit/tickets/${encodeURIComponent(id)}/review`,
          { method: 'POST', body }, toAuditReviewResult)
      }
      const decision = REVIEW_ACTION_TO_DECISION[body.action] || 'CONFIRM'
      const updated = await request(`/api/ai/audit/cases/${encodeURIComponent(id)}/review`, {
        method: 'POST',
        body: {
          decision,
          comment: body.comment || undefined
        }
      })
      return toAuditReviewResult({
        reviewCase: updated?.reviewCase || null,
        findings: updated?.findings || []
      })
    },
    batchReview: async body => {
      if (mock) {
        return call('/api/ai/audit/reviews/batch', { method: 'POST', body }, toAuditBatchResult)
      }
      // 契约只提供单笔复核：批量按单笔逐条提交，状态已流转的单据跳过
      const decision = REVIEW_ACTION_TO_DECISION[body.action] || 'CONFIRM'
      const processed = []
      const skipped = []
      for (const id of body.ids || []) {
        try {
          const updated = await request(`/api/ai/audit/cases/${encodeURIComponent(id)}/review`, {
            method: 'POST',
            body: { decision, comment: body.comment || undefined }
          })
          processed.push(updated?.reviewCase || { id })
        } catch (error) {
          skipped.push({ id, reason: error.message })
        }
      }
      return toAuditBatchResult({ processed, skipped })
    },

    // 智能问答
    assistantSessions: async () => {
      if (mock) {
        return call('/api/ai/assistant/sessions', {}, toAssistantSessions)
      }
      const page = await request('/api/ai/assistant/questions?page=1&size=20')
      return toAssistantSessions({ questions: page?.items || [] })
    },
    assistantSession: async id => {
      if (mock) {
        return call(`/api/ai/assistant/sessions/${encodeURIComponent(id)}`, {},
          toAssistantSession)
      }
      const record = await request(`/api/ai/assistant/questions/${encodeURIComponent(id)}`)
      return toAssistantSession({ record })
    },
    ask: async body => {
      if (mock) {
        return call('/api/ai/assistant/ask', { method: 'POST', body }, toAssistantAnswer)
      }
      const record = await request('/api/ai/assistant/questions', {
        method: 'POST',
        body: {
          question: body.question,
          ...(body.category ? { category: body.category } : {})
        }
      })
      return toAssistantAnswer({ record })
    }
  }
}
