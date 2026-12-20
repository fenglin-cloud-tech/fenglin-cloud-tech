import { isMockEnabled, mockTransport } from './mock'

const BASE = import.meta.env.VITE_API_BASE || ''

export const USING_MOCK = isMockEnabled()

function newIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `idem-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`
}

async function request(path, { method = 'GET', body, token, headers: extraHeaders, mockHeaders = {} } = {}) {
  if (USING_MOCK) {
    return mockTransport.handle(path, { method, body, headers: mockHeaders })
  }
  const headers = { 'Content-Type': 'application/json', ...extraHeaders }
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }
  const response = await fetch(`${BASE}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  const payload = await response.json().catch(() => null)
  if (!response.ok) {
    const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
    error.code = payload?.code
    error.status = response.status
    error.details = payload?.data
    throw error
  }
  return payload?.data
}

function queryString(params = {}) {
  const query = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && String(value).trim() !== '') {
      query.set(key, value)
    }
  })
  return query.toString()
}

// 管理端写操作统一带 Idempotency-Key（04 §1「所有管理端写操作要求 Idempotency-Key 头」）。
// mock 模式下请求头同时透传给本地传输层，便于演示同键重复请求返回同一实例。
function withIdempotency(call) {
  const key = newIdempotencyKey()
  return call(key, { 'Idempotency-Key': key })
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

  // ---- 行业套件（04 §2.1.2 / §2.1.3 / §2.1.1）----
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
    withIdempotency((key, headers) =>
      request(`/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations`, {
        method: 'POST',
        token,
        body: payload,
        headers,
        mockHeaders: headers
      })
    ),
  retryInstallation: (token, tenantId, installId) =>
    request(
      `/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations/${encodeURIComponent(installId)}/retry`,
      { method: 'POST', token }
    ),
  upgradeSuite: (token, tenantId, installId, payload) =>
    withIdempotency((key, headers) =>
      request(
        `/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations/${encodeURIComponent(installId)}/upgrade`,
        { method: 'POST', token, body: payload, headers, mockHeaders: headers }
      )
    ),
  uninstallSuite: (token, tenantId, installId) =>
    withIdempotency((key, headers) =>
      request(
        `/api/admin/tenants/${encodeURIComponent(tenantId)}/suite-installations/${encodeURIComponent(installId)}`,
        { method: 'DELETE', token, headers, mockHeaders: headers }
      )
    ),
  provisioning: (token, tenantId) =>
    request(`/api/admin/tenants/${encodeURIComponent(tenantId)}/provisioning`, { token }),
  retryProvisioning: (token, tenantId) =>
    request(`/api/admin/tenants/${encodeURIComponent(tenantId)}/provisioning/retry`, {
      method: 'POST',
      token
    }),
  createTenant: (token, payload) =>
    withIdempotency((key, headers) =>
      request('/api/admin/tenants', {
        method: 'POST',
        token,
        body: payload,
        headers,
        mockHeaders: headers
      })
    )
}
