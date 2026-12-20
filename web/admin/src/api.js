import { isMockEnabled, mockTransport } from './mock'

const BASE = import.meta.env.VITE_API_BASE || ''

export const USING_MOCK = isMockEnabled()

function queryString(params = {}) {
  const query = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      query.set(key, value)
    }
  })
  return query.toString()
}

// 管理端写操作统一带 Idempotency-Key（04 §1「所有管理端写操作要求 Idempotency-Key 头」），
// mock 模式下请求头同时透传给本地传输层，便于演示同键重复请求返回同一实例。
export function createIdempotencyKey() {
  if (globalThis.crypto?.randomUUID) {
    return globalThis.crypto.randomUUID()
  }
  return `idem-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

async function request(path, { method = 'GET', body, token, headers = {}, idempotencyKey } = {}) {
  const finalHeaders = { 'Content-Type': 'application/json', ...headers }
  if (token) {
    finalHeaders.Authorization = `Bearer ${token}`
  }
  if (idempotencyKey) {
    finalHeaders['Idempotency-Key'] = idempotencyKey
  }

  if (USING_MOCK) {
    return mockTransport.handle(path, { method, body, headers: finalHeaders })
  }

  const response = await fetch(`${BASE}${path}`, {
    method,
    headers: finalHeaders,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  const payload = await response.json().catch(() => null)
  if (!response.ok) {
    const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
    error.code = payload?.code
    error.status = response.status
    error.details = payload?.data ?? null
    throw error
  }
  return payload?.data
}

function write(path, { token, body = {}, idempotencyKey = createIdempotencyKey() } = {}) {
  return request(path, { method: 'POST', token, body, idempotencyKey })
}

export const api = {
  login: (username, password) =>
    request('/api/auth/login', { method: 'POST', body: { username, password, clientId: 'fl-admin' } }),
  mfaEnroll: (token, mfaToken) =>
    request('/api/auth/mfa/enroll', { method: 'POST', token, body: { mfaToken } }),
  mfaActivate: (token, mfaToken, code) =>
    request('/api/auth/mfa/activate', { method: 'POST', token, body: { mfaToken, code } }),
  mfaVerify: (token, mfaToken, code) =>
    request('/api/auth/mfa/verify', { method: 'POST', token, body: { mfaToken, code } }),
  changePassword: (passwordChangeToken, oldPassword, newPassword) =>
    request('/api/auth/password/change', {
      method: 'POST',
      body: { passwordChangeToken, oldPassword, newPassword }
    }),
  tenants: token => request('/api/admin/tenants', { token }),
  consoleEntry: token => request('/api/admin/console/entry', { token }),
  platformUsers: (token, keyword) =>
    request(`/api/admin/console/users?${queryString({ keyword })}`, { token }),
  createPlatformUser: (token, body) =>
    request('/api/admin/console/users', { method: 'POST', token, body }),
  assignRoles: (token, userId, roles) =>
    request(`/api/admin/console/users/${userId}/roles`, { method: 'POST', token, body: { roles } }),
  disablePlatformUser: (token, userId, reason) =>
    request(`/api/admin/console/users/${userId}/disable`, {
      method: 'POST',
      token,
      body: { reason }
    }),
  securityPolicies: token => request('/api/admin/console/security/policies', { token }),
  updateSecurityPolicy: (token, body) =>
    request('/api/admin/console/security/policies', { method: 'PUT', token, body }),
  securityKeys: token => request('/api/admin/console/security/keys', { token }),
  rotateSecurityKey: (token, reason) =>
    request('/api/admin/console/security/keys/rotate', { method: 'POST', token, body: { reason } }),
  auditEvents: (token, limit = 50) => request(`/api/audit/events?limit=${limit}`, { token }),
  auditSummary: token => request('/api/audit/summary', { token }),
  auditSearch: (token, params = {}) =>
    request(`/api/audit/search?${queryString(params)}`, { token }),
  consoleAuditSearch: (token, params = {}) =>
    request(`/api/admin/console/audit/search?${queryString(params)}`, { token }),
  auditAnchors: (token, scope) =>
    request(`/api/admin/console/audit/anchors?${queryString({ scope })}`, { token }),
  verifyAnchors: (token, scope) =>
    request(`/api/admin/console/audit/anchor/verify?${queryString({ scope })}`, { token }),
  runAnchor: (token, date) =>
    request(`/api/admin/console/audit/anchor/run?${queryString({ date })}`, {
      method: 'POST',
      token
    }),
  auditExport: async (token, params = {}) => {
    const response = await fetch(`${BASE}/api/audit/export?${queryString(params)}`, {
      headers: { Authorization: `Bearer ${token}` }
    })
    if (!response.ok) {
      throw new Error(`导出失败（HTTP ${response.status}）`)
    }
    return response.blob()
  },

  // ---- 行业套件（04 §2.1.1 / §2.1.2 / §2.1.3）----
  suites: (token, params = {}) => request(`/api/admin/suites?${queryString(params)}`, { token }),
  suiteDetail: (token, suiteCode, version) =>
    request(`/api/admin/suites/${encodeURIComponent(suiteCode)}?${queryString({ version })}`, { token }),
  suiteInstallations: (token, tenantId) =>
    request(`/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations`, { token }),
  suiteInstallation: (token, tenantId, installId) =>
    request(
      `/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations/${encodeURIComponent(installId)}`,
      { token }
    ),
  installSuite: (token, tenantId, payload) =>
    write(`/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations`, {
      token,
      body: payload
    }),
  retryInstallation: (token, tenantId, installId) =>
    request(
      `/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations/${encodeURIComponent(installId)}/retry`,
      { method: 'POST', token }
    ),
  upgradeSuite: (token, tenantId, installId, payload) =>
    write(
      `/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations/${encodeURIComponent(installId)}/upgrade`,
      { token, body: payload }
    ),
  uninstallSuite: (token, tenantId, installId) =>
    request(
      `/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations/${encodeURIComponent(installId)}`,
      { method: 'DELETE', token, idempotencyKey: createIdempotencyKey() }
    ),
  createTenant: (token, payload) => write('/api/admin/tenants', { token, body: payload }),

  // 开通编排读取（套件向导与计费开通页共用同一实例）
  provisioning: (token, tenantId) =>
    request(`/api/admin/tenants/${encodeURIComponent(tenantId)}/provisioning`, { token }),
  retryProvisioning: (token, tenantId) =>
    request(`/api/admin/tenants/${encodeURIComponent(tenantId)}/provisioning/retry`, {
      method: 'POST',
      token
    }),

  // 套餐与版本目录：设计文档 04 §2.2.1
  billingPlans: (token, params = {}) =>
    request(`/api/admin/billing/plans?${queryString(params)}`, { token }),
  billingPlan: (token, planCode) =>
    request(`/api/admin/billing/plans/${encodeURIComponent(planCode)}`, { token }),
  createBillingPlan: (token, body) => write('/api/admin/billing/plans', { token, body }),
  createBillingPlanVersion: (token, planCode, body) =>
    write(`/api/admin/billing/plans/${encodeURIComponent(planCode)}/versions`, { token, body }),
  publishBillingPlanVersion: (token, planCode, version) =>
    write(
      `/api/admin/billing/plans/${encodeURIComponent(planCode)}/versions/${version}/publish`,
      { token }
    ),

  // 订阅生命周期：设计文档 04 §2.2.2
  billingSubscription: (token, tenantId) =>
    request(`/api/admin/billing/tenants/${encodeURIComponent(tenantId)}/subscription`, { token }),
  createBillingSubscription: (token, body) =>
    write('/api/admin/billing/subscriptions', { token, body }),
  activateBillingSubscription: (token, subscriptionId) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/activate`, { token }),
  changeBillingSubscription: (token, subscriptionId, body) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/change`, { token, body }),
  changeBillingSubscriptionSeats: (token, subscriptionId, body) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/seats`, { token, body }),
  changeBillingSubscriptionItems: (token, subscriptionId, body) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/items`, { token, body }),
  renewBillingSubscription: (token, subscriptionId) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/renew`, { token }),
  suspendBillingSubscription: (token, subscriptionId, reason) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/suspend`, {
      token,
      body: { reason }
    }),
  resumeBillingSubscription: (token, subscriptionId) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/resume`, { token }),
  cancelBillingSubscription: (token, subscriptionId) =>
    write(`/api/admin/billing/subscriptions/${subscriptionId}/cancel`, { token }),

  // 用量与配额：设计文档 04 §2.2.4
  billingUsage: (token, tenantId, params = {}) =>
    request(
      `/api/admin/billing/tenants/${encodeURIComponent(tenantId)}/usage?${queryString(params)}`,
      { token }
    ),

  // 账单、收款与发票：设计文档 04 §2.2.3
  billingBills: (token, tenantId, params = {}) =>
    request(
      `/api/admin/billing/tenants/${encodeURIComponent(tenantId)}/bills?${queryString(params)}`,
      { token }
    ),
  billingBill: (token, billId) =>
    request(`/api/admin/billing/bills/${encodeURIComponent(billId)}`, { token }),
  issueBillingBill: (token, billId) =>
    write(`/api/admin/billing/bills/${encodeURIComponent(billId)}/issue`, { token }),
  voidBillingBill: (token, billId, reason = '') =>
    write(`/api/admin/billing/bills/${encodeURIComponent(billId)}/void`, {
      token,
      body: reason ? { reason } : {}
    }),
  registerBillingPayment: (token, billId, body) =>
    write(`/api/admin/billing/bills/${encodeURIComponent(billId)}/payments`, { token, body }),
  applyBillingInvoice: (token, billId, body) =>
    write(`/api/admin/billing/bills/${encodeURIComponent(billId)}/invoices`, { token, body }),
  issueBillingInvoice: (token, invoiceId, body) =>
    write(`/api/admin/billing/invoices/${encodeURIComponent(invoiceId)}/issue`, { token, body }),
  voidBillingInvoice: (token, invoiceId, reason = '') =>
    write(`/api/admin/billing/invoices/${encodeURIComponent(invoiceId)}/void`, {
      token,
      body: reason ? { reason } : {}
    })
}
