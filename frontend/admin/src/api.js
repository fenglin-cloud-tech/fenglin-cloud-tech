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

// 连接器控制台等平台级页面没有租户归属：平台管理员选定租户后经 X-FL-Active-Tenant 传入，
// 网关仅对 PLATFORM_ADMIN 生效（其他角色忽略），服务端仍按租户隔离校验。
let activeTenantId = ''

export function setActiveTenant(tenantId) {
  activeTenantId = tenantId || ''
}

function queryString(params = {}) {  const query = new URLSearchParams()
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
  if (activeTenantId && /^\/api\/(admin\/connectors|internal\/integration)\//.test(path)) {
    finalHeaders['X-FL-Active-Tenant'] = activeTenantId
  }

  if (USING_MOCK) {
    return mockTransport.handle(path, { method, body, headers: finalHeaders })
  }

  const response = await fetch(`${BASE}${withApiVersion(path)}`, {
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

function mutate(method, path, { token, body, idempotencyKey = createIdempotencyKey() } = {}) {
  return request(path, { method, token, body, idempotencyKey })
}

// .flsuite 直传：PUT application/octet-stream，不接受 JSON 包装。
// mock 模式下把二进制内容转成大小与摘要信息交给本地传输层。
async function putBinary(path, { token, content, idempotencyKey } = {}) {
  if (USING_MOCK) {
    return mockTransport.handle(path, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/octet-stream' },
      binary: content
    })
  }
  const response = await fetch(/^https?:\/\//i.test(path) ? path : `${BASE}${withApiVersion(path)}`, {
    method: 'PUT',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/octet-stream',
      ...(idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {})
    },
    body: content
  })
  const payload = await response.json().catch(() => null)
  if (!response.ok) {
    const error = new Error(payload?.message || `上传失败（HTTP ${response.status}）`)
    error.code = payload?.code
    error.status = response.status
    error.details = payload?.data ?? null
    throw error
  }
  return payload?.data
}

async function download(path, { token } = {}) {
  if (USING_MOCK) {
    return mockTransport.download(path)
  }
  const response = await fetch(`${BASE}${withApiVersion(path)}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  })
  if (!response.ok) {
    const error = new Error(`导出下载失败（HTTP ${response.status}）`)
    error.status = response.status
    error.code = 'FL_API_EXPORT_FAILED'
    throw error
  }
  return {
    blob: await response.blob(),
    filename: filenameFromDisposition(response.headers.get('Content-Disposition'))
  }
}

function filenameFromDisposition(value) {
  if (!value) {
    return 'export.flsuite'
  }
  const match = /filename="?([^";]+)"?/i.exec(value)
  return match ? match[1] : 'export.flsuite'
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
    const response = await fetch(`${BASE}${withApiVersion(`/api/audit/export?${queryString(params)}`)}`, {
      headers: { Authorization: `Bearer ${token}` }
    })
    if (!response.ok) {
      const error = new Error(`导出失败（HTTP ${response.status}）`)
      error.status = response.status
      error.code = 'FL_API_EXPORT_FAILED'
      throw error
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
  // 租户成员与角色授权（管理端 → IAM /api/admin/console/tenants/{tenantId}/members）
  tenantMembers: (token, tenantId) =>
    request(`/api/admin/console/tenants/${encodeURIComponent(tenantId)}/members`, { token }),
  assignTenantRoles: (token, tenantId, userId, roles) =>
    request(
      `/api/admin/console/tenants/${encodeURIComponent(tenantId)}/members/${encodeURIComponent(userId)}/roles`,
      { method: 'POST', token, body: { roles } }
    ),
  tenantAdminAccount: (token, tenantId) =>
    request(`/api/admin/tenants/${encodeURIComponent(tenantId)}/admin-account`, { token }),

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
    }),

  // ---- 套件工厂（contracts/suite-factory.openapi.yaml，经 8090 网关 /api/admin/suite-*）----
  suiteBundles: (token, params = {}) =>
    request(`/api/admin/suite-bundles?${queryString(params)}`, { token }),
  createSuiteUpload: (token, body) =>
    write('/api/admin/suite-bundles/uploads', { token, body }),
  uploadSuiteContent: (token, uploadId, content, uploadUrl = '') =>
    putBinary(
      uploadUrl || `/api/admin/suite-bundles/uploads/${encodeURIComponent(uploadId)}/content`,
      { token, content }
    ),
  startSuiteImport: (token, body) =>
    write('/api/admin/suite-bundles/imports', { token, body }),
  suiteImportTask: (token, importId) =>
    request(`/api/admin/suite-bundles/imports/${encodeURIComponent(importId)}`, { token }),
  validateSuiteVersion: (token, suiteCode, version) =>
    mutate(
      'POST',
      `/api/admin/suite-bundles/${encodeURIComponent(suiteCode)}/versions/${encodeURIComponent(version)}/validate`,
      { token }
    ),
  dryRunSuiteVersion: (token, suiteCode, version, body = {}) =>
    write(
      `/api/admin/suite-bundles/${encodeURIComponent(suiteCode)}/versions/${encodeURIComponent(version)}/dry-run`,
      { token, body }
    ),
  publishSuiteVersion: (token, suiteCode, version, body) =>
    write(
      `/api/admin/suite-bundles/${encodeURIComponent(suiteCode)}/versions/${encodeURIComponent(version)}/publish`,
      { token, body }
    ),
  deprecateSuiteVersion: (token, suiteCode, version, body) =>
    write(
      `/api/admin/suite-bundles/${encodeURIComponent(suiteCode)}/versions/${encodeURIComponent(version)}/deprecate`,
      { token, body }
    ),
  exportSuiteVersion: (token, suiteCode, version, body = {}) =>
    write(
      `/api/admin/suite-bundles/${encodeURIComponent(suiteCode)}/versions/${encodeURIComponent(version)}/export`,
      { token, body }
    ),
  downloadSuiteExport: (token, exportId) =>
    download(`/api/admin/suite-bundles/exports/${encodeURIComponent(exportId)}/download`, { token }),
  suiteMarketEntries: (token, params = {}) =>
    request(`/api/admin/suite-market/entries?${queryString(params)}`, { token }),
  submitSuiteReview: (token, entryId, body) =>
    write(`/api/admin/suite-market/entries/${encodeURIComponent(entryId)}/reviews`, { token, body }),

  // ---- 连接器控制台（contracts/connector.openapi.yaml，经 8090 网关 /api/admin/connectors）----
  connectorCatalog: (token, params = {}) =>
    request(`/api/admin/connectors/catalog?${queryString(params)}`, { token }),
  connectorCatalogDetail: (token, connectorCode) =>
    request(`/api/admin/connectors/catalog/${encodeURIComponent(connectorCode)}`, { token }),
  connectorInstances: (token, params = {}) =>
    request(`/api/admin/connectors/instances?${queryString(params)}`, { token }),
  connectorInstance: (token, instanceId) =>
    request(`/api/admin/connectors/instances/${encodeURIComponent(instanceId)}`, { token }),
  createConnectorInstance: (token, body) =>
    write('/api/admin/connectors/instances', { token, body }),
  updateConnectorInstance: (token, instanceId, body) =>
    mutate('PUT', `/api/admin/connectors/instances/${encodeURIComponent(instanceId)}`, {
      token,
      body
    }),
  disableConnectorInstance: (token, instanceId) =>
    mutate('DELETE', `/api/admin/connectors/instances/${encodeURIComponent(instanceId)}`, { token }),
  testConnectorInstance: (token, instanceId, body = {}) =>
    request(`/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/test-connection`, {
      method: 'POST',
      token,
      body
    }),
  rotateConnectorCredential: (token, instanceId, body) =>
    write(`/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/credentials/rotate`, {
      token,
      body
    }),
  connectorMapping: (token, instanceId, objectCode, direction) =>
    request(
      `/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/mappings/${encodeURIComponent(objectCode)}?${queryString({ direction })}`,
      { token }
    ),
  saveConnectorMapping: (token, instanceId, objectCode, body) =>
    mutate(
      'PUT',
      `/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/mappings/${encodeURIComponent(objectCode)}`,
      { token, body }
    ),
  previewConnectorMapping: (token, instanceId, objectCode, body) =>
    request(
      `/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/mappings/${encodeURIComponent(objectCode)}/preview`,
      { method: 'POST', token, body }
    ),
  validateConnectorMapping: (token, instanceId, objectCode, direction) =>
    request(
      `/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/mappings/${encodeURIComponent(objectCode)}/validate?${queryString({ direction })}`,
      { method: 'POST', token }
    ),
  connectorSyncJobs: (token, instanceId) =>
    request(`/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/sync-jobs`, { token }),
  createConnectorSyncJob: (token, instanceId, body) =>
    write(`/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/sync-jobs`, {
      token,
      body
    }),
  runConnectorSyncJob: (token, jobId, body = {}) =>
    write(`/api/admin/connectors/sync-jobs/${encodeURIComponent(jobId)}/runs`, { token, body }),
  pauseConnectorSyncJob: (token, jobId) =>
    write(`/api/admin/connectors/sync-jobs/${encodeURIComponent(jobId)}/pause`, { token }),
  connectorSyncRuns: (token, jobId, params = {}) =>
    request(`/api/admin/connectors/sync-jobs/${encodeURIComponent(jobId)}/runs?${queryString(params)}`, {
      token
    }),
  connectorWebhooks: (token, instanceId) =>
    request(`/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/webhooks`, { token }),
  createConnectorWebhook: (token, instanceId, body) =>
    write(`/api/admin/connectors/instances/${encodeURIComponent(instanceId)}/webhooks`, {
      token,
      body
    }),
  connectorDeliveries: (token, params = {}) =>
    request(`/api/admin/connectors/webhook-deliveries?${queryString(params)}`, { token }),
  replayConnectorDelivery: (token, deliveryId) =>
    write(`/api/admin/connectors/webhook-deliveries/${encodeURIComponent(deliveryId)}/replay`, {
      token
    }),
  connectorDeadLetters: (token, params = {}) =>
    request(`/api/admin/connectors/dead-letters?${queryString(params)}`, { token }),
  replayConnectorDeadLetter: (token, deadLetterId) =>
    write(`/api/admin/connectors/dead-letters/${encodeURIComponent(deadLetterId)}/replay`, { token }),
  discardConnectorDeadLetter: (token, deadLetterId, reason) =>
    write(`/api/admin/connectors/dead-letters/${encodeURIComponent(deadLetterId)}/discard`, {
      token,
      body: { reason }
    }),
  // 冲突裁决：P7 后端只提供内部端点（mTLS + 服务账号），网关默认拒绝 /api/internal/**。
  // 真实环境需由运维 BFF/服务账号转发；mock 模式下可完整演示。
  connectorConflicts: (token) => request('/api/internal/integration/conflicts', { token }),
  resolveConnectorConflict: (token, conflictId, resolution) =>
    request(`/api/internal/integration/conflicts/${encodeURIComponent(conflictId)}/resolve`, {
      method: 'POST',
      token,
      body: { resolution }
    })
}
