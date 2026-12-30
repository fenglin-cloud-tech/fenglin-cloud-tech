// 合同接口客户端：默认演示数据，显式开关切换真实接口 /api/grc/**
// - 环境变量 VITE_GRC_MOCK=0/1
// - URL ?grcMock=0/1（兼容 ?mock=0/1）
// - 界面右上角开关写入 localStorage fl.grc.mock
// - 未显式指定时：工作台嵌入且已有登录态走真实接口，独立预览无令牌走演示数据
// 路径与 ecosystem/contracts/openapi/grc.yaml 预期布局保持一致（/api/grc/**）。
import { mockTransport } from './mock/transport'
import {
  toActionRequest,
  toAuditControls,
  toAuditIssue,
  toAuditIssues,
  toAuditPlan,
  toAuditPlans,
  toAuditPlanStatus,
  toAuditRisks,
  toCaseStageRequest,
  toClause,
  toClauses,
  toCloseCaseRequest,
  toConsultation,
  toConsultationRequest,
  toConsultations,
  toContract,
  toContractDetail,
  toContractPage,
  toContractRequest,
  toInvestigationRequest,
  toIpAssets,
  toLawyers,
  toLegalCase,
  toLegalCases,
  toLegalFees,
  toLegalFee,
  toLegalRiskRequest,
  toLegalRisks,
  toLegalFeeRequest,
  toMeta,
  toOverview,
  toParties,
  toParty,
  toRectificationRequest,
  toRectificationSubmitRequest,
  toReminders,
  toTemplate,
  toTemplates,
  toWhistleCase,
  toWhistleCases,
  toWorkpapers
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.grc.mock'

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_GRC_MOCK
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
    const flag = search.get('grcMock') ?? search.get('mock')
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

// 后端法务/审计列表接口直接返回数组，兼容 items/records 包装
function listOf(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  const page = payload || {}
  return page.items || page.records || []
}

export function createApi({ token, apiBase = BASE, mock = isMockEnabled(), transport } = {}) {
  const mockLayer = mock ? transport || mockTransport : null

  async function request(path, { method = 'GET', body } = {}) {
    if (mockLayer) {
      return mockLayer.handle(path, { method, body })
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
    const raw = await response.text()
    let payload = null
    try {
      payload = raw ? JSON.parse(raw) : null
    } catch {
      payload = null
    }
    if (!response.ok) {
      const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
      error.code = payload?.code
      error.status = response.status
      throw error
    }
    if (payload === null && raw) {
      const error = new Error('治理接口返回非 JSON 数据，请确认网关与 /api/grc 服务已就绪')
      error.status = response.status
      error.code = 'FL_API_BAD_PAYLOAD'
      throw error
    }
    return unwrap(payload)
  }

  // 后端契约：费用只挂在案件下，登记前需按案号解析案件 id
  async function resolveCaseId(caseNo) {
    if (!caseNo) {
      return ''
    }
    const items = listOf(
      await request(withQuery('/api/grc/legal/cases', { keyword: caseNo, size: 200 }))
    )
    return items.find(item => item.caseNo === caseNo)?.id || ''
  }

  return {
    mock: Boolean(mockLayer),

    metaOptions: async () => toMeta(await request('/api/grc/meta/options')),

    overview: async () => toOverview(await request('/api/grc/overview')),

    contracts: async (params = {}) => {
      const { status, type, counterpartyId, owner, expireFrom, expireTo, ...rest } = params
      return toContractPage(
        await request(
          withQuery('/api/grc/contracts', {
            ...rest,
            type: type === 'ALL' ? '' : type,
            status: status === 'ALL' ? '' : status,
            counterpartyId,
            owner,
            expireFrom,
            expireTo
          })
        )
      )
    },

    contract: async id => toContractDetail(await request(`/api/grc/contracts/${id}`)),

    createContract: async body =>
      toContract(await request('/api/grc/contracts', { method: 'POST', body: toContractRequest(body) })),

    updateContract: async (id, body) =>
      toContract(
        await request(`/api/grc/contracts/${id}`, { method: 'PUT', body: toContractRequest(body) })
      ),

    contractAction: async (id, action, body = {}) => {
      // 契约中变更动作为 /changes，其余动作与动作名同名
      const path = action === 'change' ? 'changes' : action
      return toContract(
        await request(`/api/grc/contracts/${id}/${path}`, {
          method: 'POST',
          body: toActionRequest(action, body)
        })
      )
    },

    templates: async () => toTemplates(await request('/api/grc/templates')),

    clauses: async () => toClauses(await request('/api/grc/clauses')),

    createClause: async body =>
      toClause(await request('/api/grc/clauses', { method: 'POST', body })),

    parties: async () => toParties(await request('/api/grc/counterparties')),

    createParty: async body =>
      toParty(await request('/api/grc/counterparties', { method: 'POST', body })),

    reminders: async (days = 30) => toReminders(await request(withQuery('/api/grc/reminders', { days }))),

    scanReminders: async (days = 30) =>
      await request('/api/grc/reminders/scan', { method: 'POST', body: { withinDays: days } }),

    /* ---------- 法务与诉讼（路径对齐 ecosystem/contracts/openapi/grc.yaml 与 GrcLegalController） ---------- */
    legalCases: async (params = {}) =>
      toLegalCases(await request(withQuery('/api/grc/legal/cases', params))),

    // 详情返回 { legalCase, stages, fees, recoveries }，由 toLegalCase 解包
    legalCase: async id => toLegalCase(await request(`/api/grc/legal/cases/${id}`)),

    advanceLegalCase: async (id, body = {}) => {
      // 后端契约：普通推进 POST /cases/{id}/stages；结案单独 POST /cases/{id}/close（需 grc:legal:close）
      const payload = toCaseStageRequest(body)
      if (payload.stage === 'CLOSED') {
        return toLegalCase(
          await request(`/api/grc/legal/cases/${id}/close`, {
            method: 'POST',
            body: toCloseCaseRequest(body)
          })
        )
      }
      return toLegalCase(
        await request(`/api/grc/legal/cases/${id}/stages`, { method: 'POST', body: payload })
      )
    },

    lawyers: async (params = {}) =>
      toLawyers(await request(withQuery('/api/grc/legal/lawyers', params))),

    consultations: async (params = {}) =>
      toConsultations(await request(withQuery('/api/grc/legal/consultations', params))),

    createConsultation: async body =>
      toConsultation(
        await request('/api/grc/legal/consultations', {
          method: 'POST',
          body: toConsultationRequest(body)
        })
      ),

    ipAssets: async (params = {}) =>
      toIpAssets(await request(withQuery('/api/grc/legal/ip-assets', params))),

    legalRisks: async (params = {}) =>
      toLegalRisks(await request(withQuery('/api/grc/legal/risks', params))),

    createLegalRisk: async body =>
      toLegalRisks(
        [await request('/api/grc/legal/risks', { method: 'POST', body: toLegalRiskRequest(body) })]
      )[0],

    // 后端契约无扁平费用接口：GET /legal/cases 取案件后逐个 GET /cases/{id}/fees 聚合
    legalFees: async (params = {}) => {
      const { caseId, ...rest } = params
      const cases = caseId
        ? [{ id: caseId, caseNo: '' }]
        : listOf(
            await request(withQuery('/api/grc/legal/cases', { ...rest, size: rest.size || 200 }))
          )
      const groups = await Promise.all(
        cases.map(async item => {
          const fees = listOf(await request(`/api/grc/legal/cases/${item.id}/fees`))
          return fees.map(fee => ({ ...fee, caseNo: fee.caseNo || item.caseNo }))
        })
      )
      return toLegalFees(groups.flat())
    },

    // 后端契约：POST /cases/{caseId}/fees，用 body.caseNo 解析案件 id
    createLegalFee: async body => {
      const caseId = body.caseId || (await resolveCaseId(body.caseNo))
      if (!caseId) {
        const error = new Error('未找到案件编号')
        error.code = 'FL_API_NOT_FOUND'
        throw error
      }
      return toLegalFee(
        await request(`/api/grc/legal/cases/${caseId}/fees`, {
          method: 'POST',
          body: toLegalFeeRequest(body)
        })
      )
    },

    /* ---------- 内控与审计（路径对齐 ecosystem/contracts/openapi/grc.yaml 与 GrcAuditController） ---------- */
    auditRisks: async (params = {}) =>
      toAuditRisks(await request(withQuery('/api/grc/audit/risk-matrix', params))),

    // 后端契约：GET /audit/processes 返回流程与 controlPoints[]，摊平为控制点列表
    auditControls: async (params = {}) =>
      toAuditControls(await request(withQuery('/api/grc/audit/processes', params))),

    auditPlans: async (params = {}) =>
      toAuditPlans(await request(withQuery('/api/grc/audit/plans', params))),

    // 后端契约无 GET /plans/{id}：列表按 id 查找，再 GET /projects?planId= 填项目
    auditPlan: async id => {
      const plans = listOf(await request('/api/grc/audit/plans'))
      const plan = plans.find(item => item.id === id || item.planNo === id)
      if (!plan) {
        return null
      }
      const projects = listOf(
        await request(withQuery('/api/grc/audit/projects', { planId: plan.id }))
      )
      return toAuditPlan({ ...plan, projects })
    },

    advanceAuditPlan: async (id, body = {}) => {
      // 后端契约无 /plans/{id}/advance：批准→POST /plans/{id}/approve；
      // 执行→启动首个 PLANNED 项目；结项→对未关闭项目逐个 POST /projects/{id}/close
      const target = toAuditPlanStatus(body.status)
      if (target === 'APPROVED') {
        await request(`/api/grc/audit/plans/${id}/approve`, { method: 'POST' })
      } else if (target === 'IN_PROGRESS') {
        const projects = listOf(await request(withQuery('/api/grc/audit/projects', { planId: id })))
        const planned = projects.find(item => item.status === 'PLANNED')
        if (planned) {
          await request(`/api/grc/audit/projects/${planned.id}/start`, { method: 'POST' })
        }
      } else if (target === 'COMPLETED' || target === 'CLOSED') {
        const projects = listOf(await request(withQuery('/api/grc/audit/projects', { planId: id })))
        for (const project of projects.filter(item => item.status !== 'CLOSED')) {
          await request(`/api/grc/audit/projects/${project.id}/close`, { method: 'POST' })
        }
      }
      const plans = listOf(await request('/api/grc/audit/plans'))
      return toAuditPlan(plans.find(item => item.id === id || item.planNo === id) || null)
    },

    // 后端契约无扁平底稿接口：逐个审计项目聚合 GET /projects/{id}/workpapers
    workpapers: async (params = {}) => {
      const { projectId, planId } = params
      const projects = projectId
        ? [{ id: projectId }]
        : listOf(await request(withQuery('/api/grc/audit/projects', { planId })))
      const groups = await Promise.all(
        projects.map(async project => {
          const rows = listOf(await request(`/api/grc/audit/projects/${project.id}/workpapers`))
          return rows.map(row => ({
            ...row,
            projectId: row.projectId || project.id,
            planNo: row.planNo || project.planNo
          }))
        })
      )
      return toWorkpapers(groups.flat())
    },

    auditIssues: async (params = {}) =>
      toAuditIssues(await request(withQuery('/api/grc/audit/findings', params))),

    rectifyAuditIssue: async (id, body = {}) => {
      // 后端契约：登记整改 POST /findings/{id}/rectifications，再 POST /rectifications/{newId}/submit 提交证据
      const created = await request(`/api/grc/audit/findings/${id}/rectifications`, {
        method: 'POST',
        body: toRectificationRequest(body)
      })
      await request(`/api/grc/audit/rectifications/${created.id}/submit`, {
        method: 'POST',
        body: toRectificationSubmitRequest(body)
      })
      const findings = listOf(await request('/api/grc/audit/findings'))
      return toAuditIssue(findings.find(item => item.id === id) || { id })
    },

    whistleCases: async (params = {}) =>
      toWhistleCases(await request(withQuery('/api/grc/audit/reports', params))),

    advanceWhistleCase: async (id, body = {}) => {
      // 后端契约只有 RECEIVED/INVESTIGATING/CLOSED：发起调查→POST /reports/{id}/investigate；
      // 结案→GET /investigations 找该举报未结案调查后 POST /investigations/{id}/close
      if (body.status === 'INVESTIGATING') {
        await request(`/api/grc/audit/reports/${id}/investigate`, {
          method: 'POST',
          body: toInvestigationRequest(body)
        })
      } else {
        // 后端 investigations 仅支持 status 过滤，按 reportId 在前端筛选未结案调查
        const investigations = listOf(await request('/api/grc/audit/investigations'))
        const open = investigations.find(item => item.reportId === id && item.status !== 'CLOSED')
        if (!open) {
          const error = new Error('未找到该举报的未结案调查，无法结案')
          error.code = 'FL_API_NOT_FOUND'
          throw error
        }
        await request(`/api/grc/audit/investigations/${open.id}/close`, {
          method: 'POST',
          body: { conclusion: body.findings || body.conclusion || '' }
        })
      }
      const reports = listOf(await request('/api/grc/audit/reports'))
      return toWhistleCase(reports.find(item => item.id === id) || { id })
    }
  }
}
