import { isMockEnabled, mockTransport } from './mock'

const BASE = import.meta.env.VITE_API_BASE || ''

export const USING_MOCK = isMockEnabled()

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
  const response = await fetch(`${BASE}${path}`, {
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
  todo: (token, todoId) => request(`/api/workbench/todos/${todoId}`, { token }),
  readTodo: (token, todoId) =>
    request(`/api/workbench/todos/${todoId}/read`, { method: 'POST', token }),
  approveTodo: (token, todoId, comment = '') =>
    request(`/api/workbench/todos/${todoId}/approve`, { method: 'POST', body: { comment }, token }),
  rejectTodo: (token, todoId, reason) =>
    request(`/api/workbench/todos/${todoId}/reject`, { method: 'POST', body: { reason }, token }),

  messages: (token, params = {}) =>
    request(withQuery('/api/workbench/messages', params), { token }),
  readMessage: (token, messageId) =>
    request(`/api/workbench/messages/${messageId}/read`, { method: 'POST', token }),
  readAllMessages: (token, category = 'ALL') =>
    request('/api/workbench/messages/read-all', { method: 'POST', body: { category }, token }),

  apps: (token, params = {}) =>
    request(withQuery('/api/workbench/apps', params), { token }),
  subscribeApp: (token, appId) =>
    request(`/api/workbench/apps/${appId}/subscribe`, { method: 'POST', token }),
  launchApp: (token, appId) =>
    request(`/api/workbench/apps/${appId}/launch`, { method: 'POST', token })
}
