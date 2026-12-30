import { isMockEnabled, mockTransport } from './mock'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''

export const USING_MOCK = isMockEnabled()

// 401/令牌版本失效统一出口：由路由层注册处理器，清理会话并回到登录页
let authErrorHandler = null

export function onAuthError(handler) {
  authErrorHandler = handler
}

function isAuthFailure(status, code) {
  return status === 401 || code === 'FL100401' || code === 'FL100403'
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

async function request(path, { method = 'GET', body, token } = {}) {
  if (USING_MOCK) {
    return mockTransport.handle(path, {
      method,
      body,
      headers: token ? { Authorization: `Bearer ${token}` } : {}
    })
  }
  const headers = { 'Content-Type': 'application/json' }
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }
  const response = await fetch(`${BASE}${withApiVersion(path)}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  let payload = null
  try {
    payload = await response.json()
  } catch {
    payload = null
  }
  if (!response.ok) {
    if (isAuthFailure(response.status, payload?.code)) {
      // 令牌过期或账号停用/改密/改角色导致版本失效：立即清理本地会话
      authErrorHandler?.()
    }
    const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
    error.code = payload?.code
    error.status = response.status
    throw error
  }
  return payload?.data
}

export const api = {
  login: (username, password, clientId = 'fl-work') =>
    request('/api/auth/login', { method: 'POST', body: { username, password, clientId } }),
  switchTenant: (tenantId, token) =>
    request('/api/auth/switch-tenant', { method: 'POST', body: { tenantId }, token }),
  me: token => request('/api/auth/me', { token }),
  currentTenant: token => request('/api/tenants/current', { token }),
  // 当前租户权益快照：units 驱动应用中心与行业首页 KPI（04 §2.1.4）
  entitlements: token => request('/api/tenants/current/entitlements', { token }),
  // 计费自助（04 §2.2）：订阅、账单、发票只读视图
  billingSubscription: token => request('/api/billing/subscription', { token }),
  billingBills: (token, params = {}) =>
    request(withQuery('/api/billing/bills', params), { token }),
  billingInvoices: (token, params = {}) =>
    request(withQuery('/api/billing/invoices', params), { token }),
  expenseMeta: token => request('/api/expense/meta', { token }),
  expenseReports: token => request('/api/expense/reports', { token }),
  expenseSummary: token => request('/api/expense/summary', { token }),
  submitExpense: (token, body) =>
    request('/api/expense/reports', { method: 'POST', body, token }),

  workbenchSummary: token => request('/api/workbench/summary', { token }),
  workbenchActivities: (token, limit = 6) =>
    request(withQuery('/api/workbench/activities', { limit }), { token }),

  todos: (token, params = {}) =>
    request(withQuery('/api/workbench/todos', params), { token }),
  todoStats: token => request('/api/workbench/todos/stats', { token }),
  markTodosRead: (token, todoIds) =>
    request('/api/workbench/todos/read', { method: 'POST', body: { todoIds }, token }),
  actOnTodo: (token, todoId, body) =>
    request(`/api/workbench/todos/${todoId}/actions`, { method: 'POST', body, token }),
  todo: (token, todoId) => request(`/api/workbench/todos/${todoId}`, { token }),
  readTodo: (token, todoId) =>
    request(`/api/workbench/todos/${todoId}/read`, { method: 'POST', token }),
  approveTodo: (token, todoId, comment = '') =>
    request(`/api/workbench/todos/${todoId}/approve`, { method: 'POST', body: { comment }, token }),
  rejectTodo: (token, todoId, reason) =>
    request(`/api/workbench/todos/${todoId}/reject`, { method: 'POST', body: { reason }, token }),

  messages: (token, params = {}) =>
    request(withQuery('/api/workbench/messages', params), { token }),
  messageDetail: (token, messageId) =>
    request(`/api/workbench/messages/${messageId}`, { token }),
  archiveMessage: (token, messageId, archived = true) =>
    request(`/api/workbench/messages/${messageId}/archive`, {
      method: archived ? 'POST' : 'DELETE',
      token
    }),
  messagePreferences: token => request('/api/workbench/messages/preferences', { token }),
  saveMessagePreferences: (token, preferences) =>
    request('/api/workbench/messages/preferences', { method: 'PUT', body: preferences, token }),
  readMessage: (token, messageId) =>
    request(`/api/workbench/messages/${messageId}/read`, { method: 'POST', token }),
  readAllMessages: (token, category = 'ALL') =>
    request('/api/workbench/messages/read-all', { method: 'POST', body: { category }, token }),

  // 统一搜索（fl-mid-search，经用户端网关 /api/search）
  search: (token, params = {}) => request(withQuery('/api/search', params), { token }),
  searchSuggest: (token, params = {}) =>
    request(withQuery('/api/search/suggest', params), { token }),
  searchFacets: (token, params = {}) =>
    request(withQuery('/api/search/facets', params), { token }),

  apps: (token, params = {}) =>
    request(withQuery('/api/workbench/apps', params), { token }),
  subscribeApp: (token, appId) =>
    request(`/api/workbench/apps/${appId}/subscribe`, { method: 'POST', token }),
  launchApp: (token, appId) =>
    request(`/api/workbench/apps/${appId}/launch`, { method: 'POST', token })
}
