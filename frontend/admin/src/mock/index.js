import { createSeed, PLAN_COVERAGE, PROVISION_STEPS, INSTALL_STEPS, UNINSTALL_STEPS, UPGRADE_STEPS } from './fixtures'
import { billingTransport } from './billing-transport'
import { createEcosystemTransport } from './ecosystem'
import { UNIT_BY_CODE, unitCodesOfSuite, SUITE_BY_CODE } from '../../../shared/suite-catalog'

const MOCK_QUERY_KEY = 'mock'

// 与用户端工作台一致：VITE_USE_MOCK=1、?mock=1 或 localStorage 标记开启；
// 生产构建默认走真实网关（设计文档 05 T5-7 要求），因此不设置任何默认开启逻辑。
export function isMockEnabled() {
  if (import.meta.env.VITE_USE_MOCK === '1') {
    return true
  }
  if (typeof window === 'undefined') {
    return false
  }
  try {
    const flag = new URLSearchParams(window.location.search).get(MOCK_QUERY_KEY)
    if (flag === '1' || flag === 'true') {
      window.localStorage.setItem('fl.admin.mock', '1')
      return true
    }
    return window.localStorage.getItem('fl.admin.mock') === '1'
  } catch {
    return false
  }
}

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))
const STEP_INTERVAL = 420

function fail(status, code, message, details = null) {
  const error = new Error(message)
  error.status = status
  error.code = code
  error.details = details
  return error
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath, query }
}

function paginate(items, query) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || 20)
  const start = (page - 1) * size
  return {
    items: items.slice(start, start + size),
    total: items.length,
    page,
    size,
    pages: Math.max(1, Math.ceil(items.length / size))
  }
}

function nowIso(offsetMs = 0) {
  return new Date(Date.now() + offsetMs).toISOString()
}

function compareVersion(left, right) {
  const a = String(left || '0').split('.').map(Number)
  const b = String(right || '0').split('.').map(Number)
  for (let i = 0; i < Math.max(a.length, b.length); i += 1) {
    const diff = (a[i] || 0) - (b[i] || 0)
    if (diff !== 0) {
      return diff
    }
  }
  return 0
}

function missingUnitsOfPlan(planCode, suiteCodes) {
  const covered = new Set(PLAN_COVERAGE[planCode] || [])
  const missing = new Set()
  suiteCodes.forEach(suiteCode => {
    const suite = SUITE_BY_CODE[suiteCode]
    if (!suite) {
      return
    }
    suite.requiredUnits.forEach(unitCode => {
      if (!covered.has(unitCode)) {
        missing.add(unitCode)
      }
    })
  })
  return [...missing].sort()
}

function assertPlanCoverage(planCode, suiteCodes) {
  const missing = missingUnitsOfPlan(planCode, suiteCodes)
  if (missing.length) {
    const names = missing.map(code => `${code} ${UNIT_BY_CODE[code]?.name || ''}`.trim())
    throw fail(
      422,
      'FL110601',
      `套餐未覆盖套件必选单元：${names.join('、')}。可改为加购（billingMode=ADDON）或升级套餐。`,
      { missingUnits: missing, suggestAction: 'ADDON' }
    )
  }
}

// 步骤按时间推进：真实后端由异步线程池执行，mock 用轮询时间模拟同一交互
function advanceSteps(entity, steps, terminalStatus, onFinish) {
  if (!entity._startedMs) {
    return
  }
  const elapsed = Date.now() - entity._startedMs
  const doneCount = Math.floor(elapsed / STEP_INTERVAL)
  steps.forEach((step, index) => {
    if (index < doneCount) {
      step.status = 'DONE'
      step.attempts = Math.max(1, step.attempts || 0)
      step.startedAt = step.startedAt || nowIso(-((doneCount - index) * STEP_INTERVAL))
      step.finishedAt = step.finishedAt || nowIso(-((doneCount - index - 1) * STEP_INTERVAL))
      step.error = null
    } else if (index === doneCount) {
      step.status = 'RUNNING'
      step.startedAt = step.startedAt || nowIso()
    } else {
      step.status = 'PENDING'
    }
  })
  entity.currentStep = doneCount >= steps.length ? steps[steps.length - 1].stepCode : steps[doneCount].stepCode
  if (doneCount >= steps.length) {
    entity.status = terminalStatus
    entity.finishedAt = nowIso()
    entity._startedMs = null
    if (onFinish) {
      onFinish()
    }
  }
}

function advanceInstallation(install) {
  if (!install._startedMs) {
    return
  }
  advanceSteps(install, install.steps, install.operation === 'UNINSTALL' ? 'UNINSTALLED' : 'INSTALLED', () => {
    if (install.operation === 'UPGRADE') {
      install.suiteVersion = install._targetVersion || install.suiteVersion
      install.result = installResultFor(install.suiteCode)
      install.operation = 'INSTALL'
    }
    if (install.operation === 'UNINSTALL') {
      install.result = null
    }
  })
}

function installResultFor(suiteCode) {
  const suite = SUITE_BY_CODE[suiteCode]
  if (!suite) {
    return { units: [], appIds: [], roles: [] }
  }
  const codes = unitCodesOfSuite(suite)
  return {
    units: codes,
    appIds: [...new Set(codes.flatMap(code => UNIT_BY_CODE[code]?.appIds || []))],
    roles: (suite.roles || []).map(role => role.roleCode)
  }
}

function advanceProvisioning(state, provisioning) {
  if (!provisioning._startedMs) {
    return
  }
  advanceSteps(provisioning, provisioning.steps, 'ACTIVE', () => {
    const tenant = state.tenants.find(item => item.tenantId === provisioning.tenantId)
    if (tenant) {
      tenant.status = 'ACTIVE'
    }
    // 开通成功后自动落一条套件安装实例（真实实现由 SUITE_INSTALL 步骤完成）
    const suiteCode = provisioning._suiteCodes?.[0]
    if (suiteCode) {
      state.installations.push(newInstallation(state, provisioning.tenantId, {
        suiteCode,
        version: provisioning._suiteVersion,
        mode: 'PRODUCTION',
        sampleData: Boolean(provisioning._sampleData)
      }, { simulate: false, status: 'INSTALLED' }))
    }
  })
}

function emptySteps(codes) {
  return codes.map(stepCode => ({
    stepCode,
    status: 'PENDING',
    attempts: 0,
    startedAt: null,
    finishedAt: null,
    error: null
  }))
}

function newInstallation(state, tenantId, payload, options = {}) {
  const suite = SUITE_BY_CODE[payload.suiteCode]
  const suiteVersion = payload.version || suite?.latestVersion || '1.0.0'
  const simulate = options.simulate !== false
  const status = options.status || 'INSTALLING'
  const install = {
    installId: `ins_${payload.suiteCode.toLowerCase()}_${Date.now().toString(36)}`,
    tenantId,
    suiteCode: payload.suiteCode,
    suiteVersion,
    status,
    mode: payload.mode || 'PRODUCTION',
    sampleData: Boolean(payload.sampleData),
    currentStep: status === 'INSTALLED' ? 'ACTIVATE' : INSTALL_STEPS[0],
    lastError: null,
    startedAt: nowIso(),
    finishedAt: status === 'INSTALLED' ? nowIso(1200) : null,
    operation: 'INSTALL',
    steps: emptySteps(INSTALL_STEPS),
    result: status === 'INSTALLED' ? installResultFor(payload.suiteCode) : null,
    _startedMs: simulate ? Date.now() : null
  }
  if (status === 'INSTALLED') {
    install.steps = install.steps.map(step => ({
      ...step,
      status: 'DONE',
      attempts: 1,
      startedAt: nowIso(-3000),
      finishedAt: nowIso(-2500)
    }))
  }
  return install
}

function publicInstallation(install) {
  const { _startedMs, _targetVersion, _suiteCodes, _suiteVersion, _sampleData, ...rest } = install
  return JSON.parse(JSON.stringify(rest))
}

function publicProvisioning(provisioning) {
  const { _startedMs, _suiteCodes, _suiteVersion, _sampleData, ...rest } = provisioning
  return JSON.parse(JSON.stringify(rest))
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = seed
  const ecosystem = createEcosystemTransport(options)

  function findSuite(suiteCode) {
    return state.suites.find(item => item.suiteCode === suiteCode)
  }

  function installationsOf(tenantId) {
    return state.installations.filter(item => item.tenantId === tenantId)
  }

  function snapshotInstallations(tenantId) {
    const list = installationsOf(tenantId)
    list.forEach(advanceInstallation)
    return list.map(publicInstallation)
  }

  async function handle(path, { method = 'GET', body, headers = {}, binary } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}
    const idempotencyKey = headers['Idempotency-Key'] || headers['idempotency-key'] || payload.idempotencyKey

    // 生态控制台（套件工厂 / 连接器 / 内部冲突裁决）由独立 mock 模块承载
    if (pathname.startsWith('/api/admin/suite-bundles')
      || pathname.startsWith('/api/admin/suite-market')
      || pathname.startsWith('/api/admin/connectors')
      || pathname.startsWith('/api/internal/integration')) {
      return ecosystem.handle(path, { method, body, headers, binary })
    }

    // 计费控制台接口由计费 mock 模块承载（P6 合并：套件 mock + 计费 mock 各管一域）
    if (pathname.startsWith('/api/admin/billing')) {
      return billingTransport.handle(path, { method, body, headers })
    }

    if (latency) {
      await delay(latency)
    }

    // ---- 认证与管理端概览 ----
    if (pathname === '/api/auth/login' && verb === 'POST') {
      if (!payload.username || !payload.password) {
        throw fail(400, 'FL100400', '请输入账号与密码')
      }
      if (String(payload.password).length < 6) {
        throw fail(401, 'FL100401', '账号或密码错误')
      }
      return {
        token: `mock-admin-token-${payload.username}`,
        expiresIn: 1800,
        user: { ...state.user, username: payload.username }
      }
    }

    if (pathname === '/api/admin/console/entry') {
      return { entries: [], roles: state.user.roles || [] }
    }

    if (pathname === '/api/admin/tenants' && verb === 'GET') {
      return state.tenants.map(tenant => ({ ...tenant }))
    }

    if (pathname === '/api/audit/summary') {
      return {
        total: state.audits.length,
        failures: state.audits.filter(event => event.result !== 'SUCCESS').length
      }
    }

    if (pathname === '/api/audit/search') {
      const keyword = String(query.keyword || '').trim().toLowerCase()
      const items = state.audits.filter(event => {
        if (query.result && event.result !== query.result) {
          return false
        }
        if (query.action && !event.action.includes(query.action)) {
          return false
        }
        if (!keyword) {
          return true
        }
        return `${event.action} ${event.objectType} ${event.objectId} ${event.requestId}`
          .toLowerCase()
          .includes(keyword)
      })
      return paginate(items, query)
    }

    // ---- 套件目录（04 §2.1.2）----
    if (pathname === '/api/admin/suites' && verb === 'GET') {
      const keyword = String(query.keyword || '').trim().toLowerCase()
      const items = state.suites
        .filter(suite => {
          if (query.industryCode && suite.industryCode !== query.industryCode) {
            return false
          }
          if (query.status && suite.status !== query.status) {
            return false
          }
          if (!keyword) {
            return true
          }
          return `${suite.suiteCode} ${suite.suiteName} ${suite.industryCode}`.toLowerCase().includes(keyword)
        })
        // 列表接口按 04 约定不返回清单数组
        .map(({ units, menus, roles, kpis, masterData, sampleDocuments, featureFlags, ...summary }) => summary)
      return paginate(items, query)
    }

    const suiteMatch = pathname.match(/^\/api\/admin\/suites\/([^/]+)$/)
    if (suiteMatch && verb === 'GET') {
      const suite = findSuite(decodeURIComponent(suiteMatch[1]))
      if (!suite) {
        throw fail(404, 'FL110501', '套件不存在或未发布')
      }
      if (query.version && query.version !== suite.latestVersion) {
        throw fail(404, 'FL110501', `套件版本 ${query.version} 不存在`)
      }
      return JSON.parse(JSON.stringify(suite))
    }

    // ---- 租户开通（04 §2.1.1）----
    if (pathname === '/api/admin/tenants' && verb === 'POST') {
      const required = ['tenantCode', 'tenantName', 'industryCode', 'planCode']
      const missingFields = required.filter(field => !String(payload[field] || '').trim())
      if (!payload.admin?.username || !payload.admin?.displayName) {
        missingFields.push('admin.username', 'admin.displayName')
      }
      if (!Array.isArray(payload.suiteCodes) || !payload.suiteCodes.length) {
        missingFields.push('suiteCodes')
      }
      if (missingFields.length) {
        throw fail(400, 'FL100400', `开通请求缺少必填字段：${missingFields.join('、')}`)
      }
      if (!idempotencyKey) {
        throw fail(400, 'FL100400', '缺少 Idempotency-Key 请求头')
      }
      const requestHash = JSON.stringify(payload)
      const recorded = state.idempotency[idempotencyKey]
      if (recorded && recorded.kind === 'provision') {
        if (recorded.requestHash !== requestHash) {
          throw fail(409, 'FL110206', '幂等键冲突：同一 Idempotency-Key 已用于不同请求')
        }
        const provisioning = state.provisioning[recorded.tenantId]
        return {
          tenantId: recorded.tenantId,
          provisioningId: provisioning.provisioningId,
          status: provisioning.status,
          estimatedSteps: PROVISION_STEPS.length
        }
      }
      if (state.tenants.some(tenant => tenant.tenantCode === payload.tenantCode)) {
        throw fail(409, 'FL110207', `租户编码 ${payload.tenantCode} 已存在`)
      }
      const suiteCodes = payload.suiteCodes.filter(code => SUITE_BY_CODE[code])
      if (!suiteCodes.length) {
        throw fail(404, 'FL110501', '套件不存在或未发布')
      }
      assertPlanCoverage(payload.planCode, suiteCodes)

      const tenantId = `tnt_${String(payload.tenantCode).replace(/[^a-z0-9_]/gi, '_')}`
      const provisioningId = `prv_${Date.now().toString(36)}`
      state.tenants.push({
        tenantId,
        tenantCode: payload.tenantCode,
        tenantName: payload.tenantName,
        industryCode: payload.industryCode,
        planCode: payload.planCode,
        isolationLevel: payload.isolationLevel ?? 0,
        seatQuota: payload.seatQuota ?? 0,
        status: 'PROVISIONING'
      })
      state.provisioning[tenantId] = {
        provisioningId,
        tenantId,
        status: 'PROVISIONING',
        currentStep: PROVISION_STEPS[0],
        lastError: null,
        startedAt: nowIso(),
        finishedAt: null,
        steps: emptySteps(PROVISION_STEPS),
        _startedMs: Date.now(),
        _suiteCodes: suiteCodes,
        _suiteVersion: SUITE_BY_CODE[suiteCodes[0]].latestVersion,
        _sampleData: Boolean(payload.sampleData)
      }
      state.idempotency[idempotencyKey] = { kind: 'provision', tenantId, requestHash }
      return {
        tenantId,
        provisioningId,
        status: 'PROVISIONING',
        estimatedSteps: PROVISION_STEPS.length
      }
    }

    const provisioningMatch = pathname.match(/^\/api\/admin\/tenants\/([^/]+)\/provisioning(?:\/(retry))?$/)
    if (provisioningMatch) {
      const tenantId = decodeURIComponent(provisioningMatch[1])
      const provisioning = state.provisioning[tenantId]
      if (!provisioning) {
        throw fail(404, 'FL110501', '开通实例不存在')
      }
      if (provisioningMatch[2] === 'retry') {
        if (verb !== 'POST') {
          throw fail(405, 'FL100400', '请求方法不被允许')
        }
        if (provisioning.status !== 'PROVISION_FAILED') {
          throw fail(409, 'FL110203', `当前状态 ${provisioning.status} 不允许重试`)
        }
        const firstPending = provisioning.steps.findIndex(step => step.status !== 'DONE')
        provisioning.steps.forEach((step, index) => {
          if (index >= firstPending) {
            step.status = 'PENDING'
            step.error = null
            step.attempts = 0
            step.startedAt = null
            step.finishedAt = null
          }
        })
        provisioning.status = 'PROVISIONING'
        provisioning.lastError = null
        provisioning.finishedAt = null
        provisioning._startedMs = Date.now()
        const tenant = state.tenants.find(item => item.tenantId === tenantId)
        if (tenant) {
          tenant.status = 'PROVISIONING'
        }
        return publicProvisioning(provisioning)
      }
      advanceProvisioning(state, provisioning)
      return publicProvisioning(provisioning)
    }

    // ---- 套件安装/升级/卸载（04 §2.1.3）----
    const installCollection = pathname.match(/^\/api\/admin\/tenants\/([^/]+)\/suite-installations$/)
    if (installCollection) {
      const tenantId = decodeURIComponent(installCollection[1])
      if (!state.tenants.some(tenant => tenant.tenantId === tenantId)) {
        throw fail(404, 'FL110501', '租户不存在')
      }
      if (verb === 'GET') {
        return snapshotInstallations(tenantId)
      }
      if (verb !== 'POST') {
        throw fail(405, 'FL100400', '请求方法不被允许')
      }
      // POST 安装
      if (!idempotencyKey) {
        throw fail(400, 'FL100400', '缺少 Idempotency-Key 请求头')
      }
      const suite = SUITE_BY_CODE[payload.suiteCode]
      if (!suite) {
        throw fail(404, 'FL110501', '套件不存在或未发布')
      }
      const requestHash = JSON.stringify(payload)
      const recorded = state.idempotency[idempotencyKey]
      if (recorded && recorded.kind === 'install') {
        if (recorded.requestHash !== requestHash) {
          throw fail(409, 'FL110206', '幂等键冲突：同一 Idempotency-Key 已用于不同请求')
        }
        const existing = state.installations.find(item => item.installId === recorded.installId)
        return publicInstallation(existing)
      }
      const tenant = state.tenants.find(item => item.tenantId === tenantId)
      const active = installationsOf(tenantId).find(item =>
        item.suiteCode === payload.suiteCode && ['INSTALLING', 'INSTALLED', 'UPGRADING'].includes(item.status)
      )
      if (active) {
        throw fail(409, 'FL110203', `该租户已安装 ${payload.suiteCode}（${active.status}），不能重复安装`)
      }
      if (payload.sampleData && !payload.confirmSampleData && payload.mode !== 'TRIAL') {
        throw fail(400, 'FL110101', '写入示例数据需要确认 confirmSampleData=true')
      }
      if (payload.billingMode !== 'ADDON') {
        assertPlanCoverage(tenant?.planCode, [payload.suiteCode])
      }
      const install = newInstallation(state, tenantId, payload)
      state.installations.push(install)
      state.idempotency[idempotencyKey] = { kind: 'install', installId: install.installId, requestHash }
      return publicInstallation(install)
    }

    const installItem = pathname.match(/^\/api\/admin\/tenants\/([^/]+)\/suite-installations\/([^/]+)(?:\/(retry|upgrade))?$/)
    if (installItem) {
      const tenantId = decodeURIComponent(installItem[1])
      const installId = decodeURIComponent(installItem[2])
      const action = installItem[3]
      const install = state.installations.find(item => item.tenantId === tenantId && item.installId === installId)
      if (!install) {
        throw fail(404, 'FL110501', '安装实例不存在')
      }
      advanceInstallation(install)
      if (!action && verb === 'GET') {
        return publicInstallation(install)
      }
      if (!action && verb === 'DELETE') {
        if (!idempotencyKey) {
          throw fail(400, 'FL100400', '缺少 Idempotency-Key 请求头')
        }
        if (!['INSTALLED', 'FAILED'].includes(install.status)) {
          throw fail(409, 'FL110203', `当前状态 ${install.status} 不允许卸载`)
        }
        install.status = 'UNINSTALLING'
        install.operation = 'UNINSTALL'
        install.lastError = null
        install.finishedAt = null
        install.steps = emptySteps(UNINSTALL_STEPS)
        install._startedMs = Date.now()
        return publicInstallation(install)
      }
      if (action === 'retry' && verb === 'POST') {
        if (!['FAILED'].includes(install.status)) {
          throw fail(409, 'FL110203', `当前状态 ${install.status} 不允许重试`)
        }
        const firstPending = install.steps.findIndex(step => step.status !== 'DONE')
        install.steps.forEach((step, index) => {
          if (index >= firstPending) {
            step.status = 'PENDING'
            step.error = null
            step.attempts = 0
            step.startedAt = null
            step.finishedAt = null
          }
        })
        install.status = 'INSTALLING'
        install.lastError = null
        install.finishedAt = null
        install._startedMs = Date.now()
        return publicInstallation(install)
      }
      if (action === 'upgrade' && verb === 'POST') {
        if (!idempotencyKey) {
          throw fail(400, 'FL100400', '缺少 Idempotency-Key 请求头')
        }
        if (install.status !== 'INSTALLED') {
          throw fail(409, 'FL110203', `当前状态 ${install.status} 不允许升级`)
        }
        const targetVersion = payload.version || SUITE_BY_CODE[install.suiteCode]?.latestVersion
        if (!targetVersion || compareVersion(targetVersion, install.suiteVersion) <= 0) {
          throw fail(409, 'FL110203', `目标版本 ${targetVersion || '—'} 需高于当前版本 ${install.suiteVersion}`)
        }
        install.status = 'UPGRADING'
        install.operation = 'UPGRADE'
        install.lastError = null
        install.finishedAt = null
        install.steps = emptySteps(UPGRADE_STEPS)
        install._targetVersion = targetVersion
        install._startedMs = Date.now()
        return publicInstallation(install)
      }
      throw fail(405, 'FL100400', '请求方法不被允许')
    }

    throw fail(404, 'FL100404', `mock 未实现该接口：${verb} ${pathname}`)
  }

  return { handle, state, ecosystem, download: path => ecosystem.download(path) }
}

export const mockTransport = createMockTransport()
