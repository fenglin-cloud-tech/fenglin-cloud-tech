// 项目域应用数据访问：mock 开关、真实接口调用与集中适配层
// mock 默认开启；显式切换：VITE_PM_MOCK=0、?pmMock=0、界面右上角开关（localStorage fl.pm.mock）
// 真实模式的路径与请求体严格对齐 ecosystem/contracts/openapi/pm.yaml（P28 后端 9d94f7b）。
import { createMockTransport } from './mock/transport'
import { weekStartOf, today } from './format'
import {
  toApprovalRequest,
  toBaseline,
  toBillingPlan,
  toBoqItem,
  toBoqItemRequest,
  toBudget,
  toChange,
  toChangeOrder,
  toChangeOrderRequest,
  toChangeRequest,
  toCharter,
  toCharterRequest,
  toCost,
  toCostRequest,
  toFinance,
  toIssue,
  toIssueRequest,
  toIssueStatusRequest,
  toMeasurementSheet,
  toMeasurementSheetRequest,
  toMilestone,
  toMilestoneRequest,
  toOutputValue,
  toProject,
  toProjectPage,
  toProjectQuery,
  toProjectRequest,
  toResource,
  toRevenue,
  toRevenueRequest,
  toSubcontract,
  toSubcontractMeasurement,
  toSubcontractMeasurementRequest,
  toSubcontractRequest,
  toSubcontractSettlement,
  toSubcontractSettlementRequest,
  toTask,
  toTaskRequest,
  toTaskStatusRequest,
  toTimesheet,
  toTimesheetQuery,
  toTimesheetRequest,
  toVisualProgress,
  toVisualProgressRequest,
  toWbsNode,
  toWbsProgress,
  toWbsProgressRequest
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.pm.mock'

// 后端 /api/pm/meta 未就绪时的兜底选项，与契约枚举一致
const REAL_META = {
  managers: [],
  taskOwners: [],
  departments: ['交付中心', '产品研发中心', '行业解决方案部', '运维服务部', '企业服务部'],
  expenseCategories: ['差旅费', '会议费', '培训费', '外包服务', '办公费'],
  procurementCategories: ['服务器硬件', '第三方许可', '云资源', '实施外采', '测试设备']
}

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_PM_MOCK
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
    const flag = search.get('pmMock') ?? search.get('mock')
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
  // 未显式指定时：工作台嵌入且已有登录态 → 真实接口；独立预览无令牌 → 演示数据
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

function mapList(payload, mapper) {
  const items = Array.isArray(payload) ? payload : (payload?.items || payload?.records || payload?.list || [])
  return (items || []).map(mapper)
}

/** 周工时单（含 entries）展开为视图的「明细行 + sheetId」，审批动作仍指向工时单 */
function flattenTimesheets(payload, params = {}) {
  const sheets = Array.isArray(payload) ? payload : (payload?.items || [])
  const rows = []
  sheets.forEach(sheet => {
    const entries = sheet?.entries && sheet.entries.length
      ? sheet.entries
      : [{
        id: `${sheet.id}-0`,
        taskId: null,
        taskName: null,
        workDate: sheet.weekStart,
        hours: sheet.totalHours,
        workContent: sheet.remark
      }]
    entries.forEach(entry => {
      rows.push({
        ...entry,
        id: entry.id || `${sheet.id}-0`,
        sheetId: sheet.id,
        timesheetNo: sheet.timesheetNo,
        projectId: sheet.projectId,
        userName: sheet.userName,
        weekStart: sheet.weekStart,
        weekEnd: sheet.weekEnd,
        status: sheet.status,
        approver: sheet.approver,
        approvedAt: sheet.approvedAt,
        submittedAt: sheet.submittedAt,
        rejectReason: sheet.rejectReason
      })
    })
  })
  const { from, to } = params
  const filtered = (from || to)
    ? rows.filter(row => (!from || String(row.workDate) >= from) && (!to || String(row.workDate) <= to))
    : rows
  return { items: filtered.map(toTimesheet), total: filtered.length }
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
      throw new Error('项目域接口返回非 JSON 数据，请确认网关与 /api/pm 服务已就绪')
    }
    return unwrap(payload)
  }

  // mock 传输层直接返回视图模型；真实模式统一经 backend.js 适配
  async function call(path, options, adapter) {
    const data = await request(path, options)
    return mock ? data : (adapter ? adapter(data) : data)
  }

  async function decide(path, body, adapter) {
    if (mock) {
      return call(path, { method: 'POST', body }, adapter)
    }
    // 契约把审批拆为 /approve 与 /reject 两个动作接口，请求体为 ActionRequest
    const rejected = String(body?.decision || 'APPROVE').toUpperCase().startsWith('REJECT')
    return call(
      `${path}${rejected ? '/reject' : '/approve'}`,
      { method: 'POST', body: toApprovalRequest(body) },
      adapter
    )
  }

  /** 详情页需要 tasks/milestones/baselines/resources/budgets 聚合，契约按子资源分接口提供 */
  async function projectBundle(projectId) {
    const [detail, tasks, milestones, baselines, resources, budgets] = await Promise.all([
      request(`/api/pm/projects/${projectId}`),
      request(`/api/pm/projects/${projectId}/tasks`).catch(() => []),
      request(`/api/pm/projects/${projectId}/milestones`).catch(() => []),
      request(`/api/pm/projects/${projectId}/baselines`).catch(() => []),
      request(`/api/pm/projects/${projectId}/resources`).catch(() => []),
      request(`/api/pm/projects/${projectId}/budgets`).catch(() => [])
    ])
    return toProject({
      ...(detail || {}),
      tasks: tasks || [],
      milestones: milestones || [],
      baselines: baselines || [],
      resources: resources || [],
      budgets: budgets || []
    })
  }

  return {
    mock,

    // 契约未定义 /api/pm/meta，真实模式使用与契约枚举一致的兜底选项
    meta: () => (mock
      ? call('/api/pm/meta', {}, payload => payload)
      : Promise.resolve(REAL_META)),

    // 项目台账 / 立项
    projects: params => call(
      withQuery('/api/pm/projects', mock ? params : toProjectQuery(params)),
      {},
      toProjectPage
    ),
    project: id => (mock
      ? call(`/api/pm/projects/${id}`, {}, toProject)
      : projectBundle(id)),
    createProject: body => call(
      '/api/pm/projects',
      { method: 'POST', body: mock ? body : toProjectRequest(body) },
      toProject
    ),
    updateProject: (id, body) => call(
      `/api/pm/projects/${id}`,
      { method: 'PUT', body: mock ? body : toProjectRequest(body) },
      toProject
    ),
    submitProject: id => call(
      `/api/pm/projects/${id}/submit`,
      { method: 'POST', body: {} },
      toProject
    ),
    approveProject: (id, body) => decide(`/api/pm/projects/${id}`, body, toProject),

    // 项目章程（真实模式补项目基本信息，契约章程不含客户/经理）
    charter: async id => {
      if (mock) {
        return call(`/api/pm/projects/${id}/charter`, {}, toCharter)
      }
      const [charter, project] = await Promise.all([
        request(`/api/pm/projects/${id}/charter`).catch(error => {
          if (error.status === 404) {
            return null
          }
          throw error
        }),
        request(`/api/pm/projects/${id}`).catch(() => null)
      ])
      const basic = project ? toProject(project) : null
      if (!charter) {
        return {
          projectId: id,
          version: 0,
          objective: '',
          scope: '',
          deliverables: [],
          acceptance: '',
          background: '',
          status: 'DRAFT',
          customer: basic?.customer || '',
          manager: basic?.manager || '',
          members: [],
          updatedAt: basic?.updatedAt || ''
        }
      }
      return toCharter(charter, basic)
    },
    saveCharter: (id, body) => call(
      `/api/pm/projects/${id}/charter`,
      { method: 'PUT', body: mock ? body : toCharterRequest(body) },
      toCharter
    ),

    // WBS 任务
    tasks: params => {
      if (!params?.projectId) {
        // 契约无跨项目任务列表，真实模式返回空集由看板呈现空态
        return Promise.resolve(mock
          ? call(withQuery('/api/pm/tasks', params), {}, payload => mapList(payload, toTask))
          : [])
      }
      return call(
        withQuery(`/api/pm/projects/${params.projectId}/tasks`,
          mock ? params : { status: params.status }),
        {},
        payload => mapList(payload, toTask)
      )
    },
    createTask: (projectId, body) => call(
      `/api/pm/projects/${projectId}/tasks`,
      { method: 'POST', body: mock ? body : toTaskRequest(body) },
      toTask
    ),
    updateTask: (taskId, body) => {
      if (mock) {
        return call(`/api/pm/tasks/${taskId}`, { method: 'PUT', body }, toTask)
      }
      // 表单编辑走 PUT（TaskRequest 必填 name）；看板推进/进度走 /status 状态机接口
      if (body?.name) {
        return call(`/api/pm/tasks/${taskId}`, { method: 'PUT', body: toTaskRequest(body) }, toTask)
      }
      return call(
        `/api/pm/tasks/${taskId}/status`,
        { method: 'POST', body: toTaskStatusRequest(body) },
        toTask
      )
    },

    // 里程碑 / 基线 / 资源 / 预算
    milestones: projectId => call(
      `/api/pm/projects/${projectId}/milestones`,
      {},
      payload => mapList(payload, toMilestone)
    ),
    createMilestone: (projectId, body) => call(
      `/api/pm/projects/${projectId}/milestones`,
      { method: 'POST', body: mock ? body : toMilestoneRequest(body) },
      toMilestone
    ),
    reachMilestone: (projectId, milestoneId, body = {}) => call(
      `/api/pm/projects/${projectId}/milestones/${milestoneId}/reach`,
      { method: 'POST', body },
      toMilestone
    ),
    baselines: projectId => call(
      `/api/pm/projects/${projectId}/baselines`,
      {},
      payload => mapList(payload, toBaseline)
    ),
    createBaseline: (projectId, body = {}) => {
      const payload = body && Object.keys(body).length
        ? body
        : { name: `基线 ${today()}` }
      return call(
        `/api/pm/projects/${projectId}/baselines`,
        { method: 'POST', body: payload },
        toBaseline
      )
    },
    approveBaseline: (projectId, baselineId) => call(
      `/api/pm/baselines/${baselineId}/approve`,
      { method: 'POST', body: {} },
      toBaseline
    ),
    resources: projectId => call(
      `/api/pm/projects/${projectId}/resources`,
      {},
      payload => mapList(payload, toResource)
    ),
    saveResources: async (projectId, rows) => {
      if (mock) {
        return call(`/api/pm/projects/${projectId}/resources`,
          { method: 'PUT', body: { items: rows } }, payload => mapList(payload, toResource))
      }
      // 契约仅提供 POST 新增（无批量覆盖与更新）：只提交未落库的新行
      const created = []
      for (const row of rows || []) {
        if (row.id) {
          continue
        }
        const payload = await request(`/api/pm/projects/${projectId}/resources`, {
          method: 'POST',
          body: {
            roleName: row.role,
            userName: row.name || null,
            plannedHours: Number(row.hours || 0) || 1,
            hourlyRate: row.monthlyRate === undefined ? undefined : Number(row.monthlyRate),
            startDate: row.startDate || null,
            endDate: row.endDate || null,
            remark: row.remark || null
          }
        })
        created.push(toResource(payload))
      }
      return created
    },
    budget: projectId => call(
      `/api/pm/projects/${projectId}/budgets`,
      {},
      toBudget
    ),
    saveBudget: async (projectId, body = {}) => {
      if (mock) {
        return call(`/api/pm/projects/${projectId}/budgets`, { method: 'PUT', body }, toBudget)
      }
      // 契约按科目 POST 新增、无更新接口：逐科目提交，已存在的科目（409）保持原值
      const mapping = { labor: 'LABOR', expense: 'EXPENSE', procurement: 'PURCHASE', contingency: 'OTHER' }
      for (const [key, category] of Object.entries(mapping)) {
        const amount = Number(body[key] || 0)
        if (!(amount > 0)) {
          continue
        }
        try {
          await request(`/api/pm/projects/${projectId}/budgets`, {
            method: 'POST',
            body: { category, budgetAmount: amount }
          })
        } catch (error) {
          if (error.status !== 409) {
            throw error
          }
        }
      }
      return request(`/api/pm/projects/${projectId}/budgets`).then(toBudget)
    },
    finance: projectId => call(
      `/api/pm/projects/${projectId}/profit-loss`,
      {},
      toFinance
    ),

    // 工时
    timesheets: params => (mock
      ? call(withQuery('/api/pm/timesheets', params), {}, payload => ({
        items: (payload?.items || []).map(toTimesheet),
        total: payload?.total || 0
      }))
      : request(withQuery('/api/pm/timesheets', toTimesheetQuery(params)))
        // 列表接口 entries 为 null，逐单补详情以还原工时明细（任务/说明/日期）
        .then(async payload => {
          const sheets = payload?.items || []
          const enriched = await Promise.all(sheets.map(async sheet => {
            try {
              const detail = await request(`/api/pm/timesheets/${sheet.id}`)
              return { ...sheet, ...detail }
            } catch {
              return sheet
            }
          }))
          return flattenTimesheets({ ...payload, items: enriched }, params)
        })),
    createTimesheet: body => call(
      '/api/pm/timesheets',
      {
        method: 'POST',
        body: mock ? body : toTimesheetRequest({ ...body, weekStart: weekStartOf(body.date) })
      },
      toTimesheet
    ),
    submitTimesheet: id => call(
      `/api/pm/timesheets/${id}/submit`,
      { method: 'POST', body: {} },
      toTimesheet
    ),
    approveTimesheet: (id, body) => decide(`/api/pm/timesheets/${id}`, body, toTimesheet),

    // 问题与风险
    issues: projectId => call(
      `/api/pm/projects/${projectId}/issues`,
      {},
      payload => mapList(payload, toIssue)
    ),
    createIssue: (projectId, body) => call(
      `/api/pm/projects/${projectId}/issues`,
      { method: 'POST', body: mock ? body : toIssueRequest(body) },
      toIssue
    ),
    updateIssue: (issueId, body) => call(
      `/api/pm/issues/${issueId}/status`,
      { method: 'POST', body: mock ? body : toIssueStatusRequest(body) },
      toIssue
    ),

    // 变更请求（契约：创建为草稿，需再提交进入审批）
    changes: projectId => call(
      `/api/pm/projects/${projectId}/change-requests`,
      {},
      payload => mapList(payload, toChange)
    ),
    createChange: async (projectId, body) => {
      if (mock) {
        return call(`/api/pm/projects/${projectId}/change-requests`,
          { method: 'POST', body }, toChange)
      }
      const created = await request(`/api/pm/projects/${projectId}/change-requests`, {
        method: 'POST',
        body: toChangeRequest(body)
      })
      const submitted = await request(`/api/pm/change-requests/${created.id}/submit`, {
        method: 'POST',
        body: {}
      })
      return toChange(submitted)
    },
    approveChange: (changeId, body) => decide(`/api/pm/change-requests/${changeId}`, body, toChange),

    // 成本
    costs: projectId => call(
      `/api/pm/projects/${projectId}/costs`,
      {},
      payload => mapList(payload, toCost)
    ),
    createCost: (projectId, body) => call(
      `/api/pm/projects/${projectId}/costs`,
      { method: 'POST', body: mock ? body : toCostRequest(body) },
      toCost
    ),

    // 收入确认
    revenues: projectId => call(
      `/api/pm/projects/${projectId}/revenues`,
      {},
      payload => mapList(payload, toRevenue)
    ),
    createRevenue: (projectId, body) => call(
      `/api/pm/projects/${projectId}/revenues`,
      { method: 'POST', body: mock ? body : toRevenueRequest(body) },
      toRevenue
    ),

    // 开票计划（契约：POST 创建 + /issue 开票，无收款登记接口）
    billingPlans: projectId => call(
      `/api/pm/projects/${projectId}/invoice-plans`,
      {},
      payload => mapList(payload, toBillingPlan)
    ),
    createBillingPlan: (projectId, body = {}) => call(
      `/api/pm/projects/${projectId}/invoice-plans`,
      {
        method: 'POST',
        body: mock ? body : {
          name: body.name,
          amount: Number(body.amount || 0),
          planDate: body.plannedDate || null,
          milestoneId: body.milestoneId || null
        }
      },
      toBillingPlan
    ),
    updateBillingPlan: (id, body = {}) => {
      if (mock) {
        return call(`/api/pm/billing-plans/${id}`, { method: 'PUT', body }, toBillingPlan)
      }
      if (body.status === 'RECEIVED') {
        return Promise.reject(new Error('项目域契约未提供收款登记接口，收款请在财务会计应收模块登记'))
      }
      return call(
        `/api/pm/invoice-plans/${id}/issue`,
        {
          method: 'POST',
          body: {
            // 契约必填发票号，视图无输入框：按 INV-YYYYMMDD-#### 生成
            invoiceNo: `INV-${today().replace(/-/g, '')}-${String(Date.now()).slice(-4)}`
          }
        },
        toBillingPlan
      )
    },

    // ------------------------------------------------ PM-V01 施工进度计量
    wbsNodes: projectId => call(
      `/api/pm/projects/${projectId}/wbs`,
      {},
      payload => mapList(payload, toWbsNode)
    ),

    boqItems: projectId => call(
      `/api/pm/projects/${projectId}/boq-items`,
      {},
      payload => mapList(payload, toBoqItem)
    ),
    createBoqItem: (projectId, body) => call(
      `/api/pm/projects/${projectId}/boq-items`,
      { method: 'POST', body: mock ? body : toBoqItemRequest(body) },
      toBoqItem
    ),

    wbsProgress: (projectId, period) => call(
      withQuery(`/api/pm/projects/${projectId}/wbs-progress`, { period }),
      {},
      payload => mapList(payload, toWbsProgress)
    ),
    createWbsProgress: (projectId, body) => call(
      `/api/pm/projects/${projectId}/wbs-progress`,
      { method: 'POST', body: mock ? body : toWbsProgressRequest(body) },
      toWbsProgress
    ),
    submitWbsProgress: id => call(
      `/api/pm/wbs-progress/${id}/submit`,
      { method: 'POST', body: {} },
      toWbsProgress
    ),
    decideWbsProgress: (id, body) => decide(`/api/pm/wbs-progress/${id}`, body, toWbsProgress),

    visualProgress: (projectId, period) => call(
      withQuery(`/api/pm/projects/${projectId}/visual-progress`, { period }),
      {},
      payload => mapList(payload, toVisualProgress)
    ),
    createVisualProgress: (projectId, body) => call(
      `/api/pm/projects/${projectId}/visual-progress`,
      { method: 'POST', body: mock ? body : toVisualProgressRequest(body) },
      toVisualProgress
    ),
    confirmVisualProgress: id => call(
      `/api/pm/visual-progress/${id}/confirm`,
      { method: 'POST', body: {} },
      toVisualProgress
    ),

    changeOrders: (projectId, status) => call(
      withQuery(`/api/pm/projects/${projectId}/change-orders`, { status }),
      {},
      payload => mapList(payload, toChangeOrder)
    ),
    createChangeOrder: (projectId, body) => call(
      `/api/pm/projects/${projectId}/change-orders`,
      { method: 'POST', body: mock ? body : toChangeOrderRequest(body) },
      toChangeOrder
    ),
    submitChangeOrder: id => call(
      `/api/pm/change-orders/${id}/submit`,
      { method: 'POST', body: {} },
      toChangeOrder
    ),
    decideChangeOrder: (id, body) => decide(`/api/pm/change-orders/${id}`, body, toChangeOrder),

    measurementSheets: (projectId, params = {}) => call(
      withQuery(`/api/pm/projects/${projectId}/measurement-sheets`, mock ? params : {
        period: params.period,
        status: params.status
      }),
      {},
      payload => mapList(payload, toMeasurementSheet)
    ),
    createMeasurementSheet: body => call(
      '/api/pm/measurement/sheets',
      { method: 'POST', body: mock ? body : toMeasurementSheetRequest(body) },
      toMeasurementSheet
    ),
    measurementSheet: id => call(
      `/api/pm/measurement/sheets/${id}`,
      {},
      toMeasurementSheet
    ),
    submitMeasurementSheet: id => call(
      `/api/pm/measurement/sheets/${id}/submit`,
      { method: 'POST', body: {} },
      toMeasurementSheet
    ),
    decideMeasurementSheet: (id, body) => decide(
      `/api/pm/measurement/sheets/${id}`,
      body,
      toMeasurementSheet
    ),

    outputValue: projectId => call(
      `/api/pm/projects/${projectId}/output-value`,
      {},
      toOutputValue
    ),

    subcontracts: projectId => call(
      `/api/pm/projects/${projectId}/subcontracts`,
      {},
      payload => mapList(payload, toSubcontract)
    ),
    createSubcontract: (projectId, body) => call(
      `/api/pm/projects/${projectId}/subcontracts`,
      { method: 'POST', body: mock ? body : toSubcontractRequest(body) },
      toSubcontract
    ),
    subcontractMeasurements: subcontractId => call(
      `/api/pm/subcontracts/${subcontractId}/measurements`,
      {},
      payload => mapList(payload, toSubcontractMeasurement)
    ),
    createSubcontractMeasurement: (subcontractId, body) => call(
      `/api/pm/subcontracts/${subcontractId}/measurements`,
      { method: 'POST', body: mock ? body : toSubcontractMeasurementRequest(body) },
      toSubcontractMeasurement
    ),
    confirmSubcontractMeasurement: id => call(
      `/api/pm/subcontract-measurements/${id}/confirm`,
      { method: 'POST', body: {} },
      toSubcontractMeasurement
    ),
    subcontractSettlements: subcontractId => call(
      `/api/pm/subcontracts/${subcontractId}/settlements`,
      {},
      payload => mapList(payload, toSubcontractSettlement)
    ),
    createSubcontractSettlement: (subcontractId, body) => call(
      `/api/pm/subcontracts/${subcontractId}/settlements`,
      { method: 'POST', body: mock ? body : toSubcontractSettlementRequest(body) },
      toSubcontractSettlement
    ),
    confirmSubcontractSettlement: id => call(
      `/api/pm/settlements/${id}/confirm`,
      { method: 'POST', body: {} },
      toSubcontractSettlement
    )
  }
}
