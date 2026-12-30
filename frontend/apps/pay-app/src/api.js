// 薪酬接口客户端：默认演示数据，显式开关切换真实接口 /api/pay/**
// - 环境变量 VITE_PAY_MOCK=0/1
// - URL ?payMock=0/1（兼容 ?mock=0/1）
// - 界面右上角开关写入 localStorage fl.pay.mock
// - 未显式指定时：工作台嵌入且已有登录态走真实接口，独立预览无令牌走演示数据
// 真实模式严格对齐 ecosystem/contracts/openapi/pay.yaml：看板、期间、银行代发、
// 工资条导出等契约未单列接口的视图，由已发布接口的返回数据组合而成（详见 README 契约对齐说明）。
import { mockTransport } from './mock/transport'
import {
  buildChecks,
  buildOverview,
  buildTaxData,
  toActionResult,
  toBankBatch,
  toBankBatches,
  toEmployee,
  toEmployeePage,
  toEmployeeRequest,
  toOverview,
  toPayrollPeriods,
  toPayrollRow,
  toPayrollRows,
  toPayrollRun,
  toPayrollRuns,
  toPayslip,
  toPayslips,
  toSalaryItem,
  toSalaryItemRequest,
  toSalaryItems,
  toSocialConfig,
  toSocialConfigRequest,
  toTaxData
} from './backend'
import { monthLabel } from './format'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.pay.mock'
const PROFILE_PAGE_SIZE = 100
const PAYSLIP_PAGE_SIZE = 100

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_PAY_MOCK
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
    const flag = search.get('payMock') ?? search.get('mock')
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

function csvCell(value) {
  const text = value === undefined || value === null ? '' : String(value)
  return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
}

/** 工资条导出：契约未提供导出接口，按 /api/pay/payslips 结果在端侧生成 CSV */
function buildPayslipCsv(list, period, employeeId) {
  const header = ['期间', '员工编号', '姓名', '部门', '应发合计', '社保个人', '公积金个人',
    '个人所得税', '其他扣款', '实发合计', '开户行', '银行卡号']
  const lines = [header.join(',')]
  list.forEach(item => {
    lines.push([
      monthLabel(period), item.employeeNo, item.employeeName, item.department,
      item.gross.toFixed(2), item.socialPersonal.toFixed(2), item.fundPersonal.toFixed(2),
      item.tax.toFixed(2), item.otherDeduction.toFixed(2), item.net.toFixed(2),
      csvCell(item.bankName), csvCell(item.bankAccount)
    ].join(','))
  })
  return {
    fileName: employeeId ? `工资条_${period}_${employeeId}.csv` : `工资条_${period}.csv`,
    content: `\ufeff${lines.join('\n')}`
  }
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
      throw new Error('薪酬接口返回非 JSON 数据，请确认网关与 /api/pay 服务已就绪')
    }
    return unwrap(payload)
  }

  if (mockLayer) {
    return createMockApi(request)
  }

  let socialConfigId = ''

  async function loadProfiles() {
    const page = await request(withQuery('/api/pay/profiles', { page: 1, size: PROFILE_PAGE_SIZE }))
    return (page?.items || []).map(toEmployee)
  }

  async function payrollBatches(params = {}) {
    return request(withQuery('/api/pay/payroll/batches', params))
  }

  async function batchOfPeriod(period) {
    const page = await payrollBatches({ period, page: 1, size: 1 })
    return (page?.items || []).find(item => item.periodNo === period) || (page?.items || [])[0] || null
  }

  async function batchItems(batchId, profiles) {
    if (!batchId) {
      return []
    }
    const items = await request(`/api/pay/payroll/batches/${batchId}/items`)
    const index = profiles || []
    return (items || []).map(item => {
      const profile = index.find(entry => entry.employeeId === item.employeeId) || null
      return toPayrollRow(item, profile)
    })
  }

  async function loadedPayslips(params = {}) {
    const page = await request(withQuery('/api/pay/payslips', {
      period: params.period,
      batchId: params.batchId,
      employeeId: params.employeeId,
      page: 1,
      size: PAYSLIP_PAGE_SIZE
    }))
    // 员工自助没有 pay:read 权限，档案补充信息失败时降级为空，不影响工资条本体
    const profiles = await loadProfiles().catch(() => [])
    return toPayslips(page, profiles)
  }

  const api = {
    mock: false,

    dashboard: async (period = '') => {
      const [batch, profiles, batchPage] = await Promise.all([
        batchOfPeriod(period),
        loadProfiles(),
        payrollBatches({ page: 1, size: 6 })
      ])
      const rows = batch ? await batchItems(batch.id, profiles) : []
      return buildOverview({
        period,
        batch,
        rows,
        profiles,
        batches: batchPage?.items || []
      })
    },

    employees: async (params = {}) => {
      const page = await request(withQuery('/api/pay/profiles', {
        keyword: params.keyword,
        departmentId: params.department,
        status: params.status,
        page: params.page || 1,
        size: params.size || 10
      }))
      const model = toEmployeePage(page)
      if (!model.summary) {
        model.summary = {
          headcount: model.total,
          gross: model.items.reduce((sum, item) =>
            sum + item.baseSalary + item.postAllowance + item.performancePay + item.allowance, 0)
        }
      }
      return model
    },

    employee: async id => toEmployee(await request(`/api/pay/profiles/${id}`)),

    updateSalary: async (id, body) =>
      toEmployee(await request(`/api/pay/profiles/${id}`, {
        method: 'PUT',
        body: toEmployeeRequest(body)
      })),

    salaryItems: async () => toSalaryItems(await request('/api/pay/salary-items')),

    createSalaryItem: async body =>
      toSalaryItem(
        await request('/api/pay/salary-items', {
          method: 'POST',
          body: toSalaryItemRequest(body, { creating: true })
        })
      ),

    updateSalaryItem: async (id, body) =>
      toSalaryItem(
        await request(`/api/pay/salary-items/${id}`, {
          method: 'PUT',
          body: toSalaryItemRequest(body)
        })
      ),

    socialConfig: async () => {
      const [list, meta] = await Promise.all([
        request('/api/pay/social-configs'),
        request('/api/pay/meta/options').catch(() => null)
      ])
      const items = Array.isArray(list) ? list : []
      const preferredCity = meta?.defaultCity || ''
      const active = items.find(item => item.city === preferredCity && item.status === 'ACTIVE') ||
        items.find(item => item.status === 'ACTIVE') || items[0] || null
      socialConfigId = active?.id || ''
      return toSocialConfig(active)
    },

    updateSocialConfig: async body => {
      if (!socialConfigId) {
        throw new Error('尚未加载可编辑的社保公积金配置，请刷新后重试')
      }
      const updated = await request(`/api/pay/social-configs/${socialConfigId}`, {
        method: 'PUT',
        body: toSocialConfigRequest(body)
      })
      return toSocialConfig(updated)
    },

    payrollPeriods: async () => {
      const page = await payrollBatches({ page: 1, size: 24 })
      return toPayrollPeriods(page)
    },

    payrollRuns: async (period = '') =>
      toPayrollRuns(await payrollBatches({ period, page: 1, size: 50 })),

    createPayrollRun: async period =>
      toPayrollRun(await request('/api/pay/payroll/batches', {
        method: 'POST',
        body: { periodNo: period }
      })),

    payrollRows: async (runId, params = {}) => {
      const detail = await request(`/api/pay/payroll/batches/${runId}`)
      const profiles = await loadProfiles()
      let rows = (detail?.items || []).map(item => {
        const profile = profiles.find(entry => entry.employeeId === item.employeeId) || null
        return toPayrollRow(item, profile)
      })
      const department = params.department || ''
      const keyword = String(params.keyword || '').trim()
      if (department && department !== 'ALL') {
        rows = rows.filter(row => row.departmentId === department)
      }
      if (keyword) {
        rows = rows.filter(row =>
          row.name.includes(keyword) || row.employeeNo.includes(keyword))
      }
      return {
        items: rows,
        totals: null,
        run: toPayrollRun(detail?.batch || { id: runId })
      }
    },

    payrollAction: async (runId, action, body = {}) => {
      if (action === 'calculate') {
        const batch = await request(`/api/pay/payroll/batches/${runId}/calculate`, {
          method: 'POST'
        })
        const profiles = await loadProfiles()
        const rows = await batchItems(runId, profiles)
        return { run: toPayrollRun(batch), rows, checks: buildChecks({ rows, profiles, batch }), totals: null }
      }
      if (action === 'submit') {
        const batch = await request(`/api/pay/payroll/batches/${runId}/submit`, {
          method: 'POST',
          body: { comment: body.comment || null }
        })
        return toActionResult({ batch })
      }
      if (action === 'approve') {
        const batch = await request(`/api/pay/payroll/batches/${runId}/approve`, {
          method: 'POST',
          body: { decision: 'APPROVE', comment: body.comment || null }
        })
        return toActionResult({ batch })
      }
      if (action === 'reject') {
        const batch = await request(`/api/pay/payroll/batches/${runId}/approve`, {
          method: 'POST',
          body: { decision: 'REJECT', comment: body.comment || null }
        })
        return toActionResult({ batch })
      }
      if (action === 'lock') {
        const batch = await request(`/api/pay/payroll/batches/${runId}/lock`, {
          method: 'POST',
          body: { comment: body.comment || null }
        })
        // 锁定后按业务口径发放工资条（幂等），保证工资条与银行代发可用
        await request(`/api/pay/payroll/batches/${runId}/payslips`, { method: 'POST' })
        return toActionResult({ batch })
      }
      throw new Error(`不支持的算薪动作：${action}`)
    },

    payslips: async (params = {}) => loadedPayslips(params),

    payslip: async (id, params = {}) => {
      const raw = await request(`/api/pay/payslips/${id}`)
      const profiles = await loadProfiles().catch(() => [])
      const profile = profiles.find(item => item.employeeId === raw?.employeeId) || null
      const detail = toPayslip(raw, profile)
      if (!detail.period && params.period) {
        detail.period = params.period
      }
      return detail
    },

    exportPayslips: async (params = {}) => {
      const list = await loadedPayslips(params)
      return buildPayslipCsv(list, params.period, params.employeeId)
    },

    taxDetails: async (params = {}) => {
      const records = await request(withQuery('/api/pay/tax-details', {
        period: params.period,
        employeeId: params.employeeId
      }))
      let historyRecords = []
      if (params.employeeId) {
        historyRecords = await request(withQuery('/api/pay/tax-details', {
          employeeId: params.employeeId
        }))
      }
      return buildTaxData(Array.isArray(records) ? records : [], {
        period: params.period,
        historyRecords: Array.isArray(historyRecords) ? historyRecords : []
      })
    },

    bankBatches: async (period = '') => {
      const page = await payrollBatches({ period, page: 1, size: 50 })
      const eligible = (page?.items || [])
        .filter(item => ['APPROVED', 'LOCKED'].includes(item.status))
        .map(item => item.id)
      const files = await Promise.all(eligible.map(id =>
        request(`/api/pay/payroll/batches/${id}/bank-file`).catch(() => null)))
      return files
        .filter(Boolean)
        .map(file => toBankBatch({ ...file, period: file.periodNo || period }))
    },

    createBankBatch: async (period, bank = '') => {
      const batch = await batchOfPeriod(period)
      if (!batch) {
        throw new Error(`${monthLabel(period)} 还没有算薪批次，无法生成代发文件`)
      }
      if (!['APPROVED', 'LOCKED'].includes(batch.status)) {
        throw new Error('只有审批通过或已锁定的工资表可以生成银行代发文件')
      }
      const file = await request(`/api/pay/payroll/batches/${batch.id}/bank-file`)
      return toBankBatch({ ...file, period: batch.periodNo, bank })
    },

    downloadBankFile: async (id, fileName = '代发工资.csv') => {
      const file = await request(`/api/pay/payroll/batches/${id}/bank-file`)
      return {
        fileName: file?.fileName || fileName,
        content: file?.content || ''
      }
    }
  }

  return api
}

/** 演示数据客户端：路径与出参与前端演示服务保持一致 */
function createMockApi(request) {
  return {
    mock: true,

    dashboard: async (period = '') => toOverview(await request(withQuery('/api/pay/dashboard', { period }))),

    employees: async (params = {}) => toEmployeePage(await request(withQuery('/api/pay/employees', params))),

    employee: async id => toEmployee(await request(`/api/pay/employees/${id}`)),

    updateSalary: async (id, body) =>
      toEmployee(await request(`/api/pay/employees/${id}/salary`, { method: 'PUT', body })),

    salaryItems: async () => toSalaryItems(await request('/api/pay/config/items')),

    createSalaryItem: async body =>
      toSalaryItem(await request('/api/pay/config/items', { method: 'POST', body })),

    updateSalaryItem: async (id, body) =>
      toSalaryItem(await request(`/api/pay/config/items/${id}`, { method: 'PUT', body })),

    socialConfig: async () => toSocialConfig(await request('/api/pay/config/social-insurance')),

    updateSocialConfig: async body =>
      toSocialConfig(await request('/api/pay/config/social-insurance', { method: 'PUT', body })),

    payrollPeriods: async () => toPayrollPeriods(await request('/api/pay/payroll/periods')),

    payrollRuns: async (period = '') =>
      toPayrollRuns(await request(withQuery('/api/pay/payroll/runs', { period }))),

    createPayrollRun: async period =>
      toPayrollRun(await request('/api/pay/payroll/runs', { method: 'POST', body: { period } })),

    payrollRows: async (runId, params = {}) =>
      toPayrollRows(await request(withQuery(`/api/pay/payroll/runs/${runId}/rows`, params))),

    payrollAction: async (runId, action, body = {}) =>
      toActionResult(await request(`/api/pay/payroll/runs/${runId}/${action}`, { method: 'POST', body })),

    payslips: async (params = {}) => toPayslips(await request(withQuery('/api/pay/payslips', params))),

    payslip: async (id, params = {}) =>
      toPayslip(await request(withQuery(`/api/pay/payslips/${id}`, params))),

    exportPayslips: async (params = {}) =>
      request(withQuery('/api/pay/payslips/export', params)),

    taxDetails: async (params = {}) =>
      toTaxData(await request(withQuery('/api/pay/tax/details', params))),

    bankBatches: async (period = '') =>
      toBankBatches(await request(withQuery('/api/pay/bank-files', { period }))),

    createBankBatch: async (period, bank = '招商银行') =>
      toBankBatches({ items: [await request('/api/pay/bank-files', { method: 'POST', body: { period, bank } })] })[0],

    downloadBankFile: async (id, fileName = '代发工资.xls') =>
      downloadMock(request, `/api/pay/bank-files/${id}/download`, fileName)
  }
}

async function downloadMock(request, path, fallbackName) {
  const result = await request(path)
  return { fileName: result?.fileName || fallbackName, content: result?.content || '' }
}
