// 薪酬演示数据服务：与真实接口 /api/pay/** 保持同一套路径与出参形状
import {
  BANK_BATCHES,
  CHECKS,
  EMPLOYEES,
  PAYROLL_PERIODS,
  PAYROLL_RUNS,
  SALARY_ITEMS,
  SOCIAL_CONFIG,
  buildDashboard,
  createPayrollRun,
  payslipsFor,
  rowsFor,
  taxItemsFor,
  taxMonthlyOf,
  totalsOf
} from './data'
import { DEFAULT_PERIOD } from '../constants'
import { monthLabel } from '../format'

const BASE = 'http://pay.mock'
const FACTORS = { '2026-12': 1, '2026-11': 0.96, '2026-10': 0.94 }

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function nowText() {
  return new Date().toISOString().slice(0, 19)
}

function fail(message, status = 404) {
  const error = new Error(message)
  error.status = status
  throw error
}

function periodFactor(period) {
  return FACTORS[period] || 0.95
}

export function createMockState() {
  const rows = {}
  PAYROLL_RUNS.forEach(run => {
    rows[run.period] = rowsFor(run.period, periodFactor(run.period))
  })
  return {
    period: DEFAULT_PERIOD,
    periods: clone(PAYROLL_PERIODS),
    employees: clone(EMPLOYEES),
    items: clone(SALARY_ITEMS),
    social: clone(SOCIAL_CONFIG),
    runs: clone(PAYROLL_RUNS),
    rows,
    payslips: {},
    bankBatches: clone(BANK_BATCHES)
  }
}

function recompute(state) {
  state.runs.forEach(run => {
    const rows = state.rows[run.period] || []
    const totals = totalsOf(rows)
    Object.assign(run, {
      headcount: totals.headcount,
      gross: totals.gross,
      net: totals.net,
      tax: totals.tax,
      socialPersonal: totals.socialPersonal,
      fundPersonal: totals.fundPersonal
    })
  })
  state.payslips = {}
}

function runOf(state, period) {
  return state.runs.find(item => item.period === period) || null
}

function exportPayslipCsv(list, period, employeeId) {
  const header = ['期间', '员工编号', '姓名', '部门', '应发合计', '社保个人', '公积金个人', '个人所得税', '其他扣款', '实发合计', '开户行', '银行卡号']
  const lines = [header.join(',')]
  list.forEach(item => {
    lines.push([
      monthLabel(period), item.employeeNo, item.employeeName, item.department,
      item.gross.toFixed(2), item.socialPersonal.toFixed(2), item.fundPersonal.toFixed(2),
      item.tax.toFixed(2), item.otherDeduction.toFixed(2), item.net.toFixed(2),
      item.bankName, item.bankAccount
    ].join(','))
  })
  return {
    fileName: employeeId ? `工资条_${period}_${employeeId}.csv` : `工资条_${period}.csv`,
    content: `\ufeff${lines.join('\n')}`
  }
}

function bankContent(state, batch) {
  const rows = state.rows[batch.period] || []
  const header = ['序号', '员工编号', '姓名', '开户行', '银行账号', '代发金额', '摘要']
  const lines = [header.join('\t')]
  rows.forEach((row, index) => {
    lines.push([
      index + 1, row.employeeNo, row.name, row.bankName, row.bankAccount,
      Number(row.net).toFixed(2), `工资${monthLabel(batch.period)}`
    ].join('\t'))
  })
  return `\ufeff${lines.join('\n')}`
}

function listPayslips(state, period, employeeId) {
  const run = runOf(state, period)
  const list = payslipsFor(period, run?.status || 'DRAFT', state.employees)
  return employeeId ? list.filter(item => item.employeeId === employeeId) : list
}

export function createMockTransport(initialState = createMockState()) {
  const state = initialState

  function dashboard(period) {
    const target = period || state.period
    const run = runOf(state, target)
    const rows = state.rows[target] || []
    const overview = buildDashboard(rows, run, target, state.employees)
    return { ...overview, periodMeta: state.periods.find(item => item.period === target) || null }
  }

  function handleRequest(path, method, query, body) {
    const parts = new URL(path, BASE).pathname.split('/').filter(Boolean)
    // /api/pay/**
    const rest = parts.slice(2)

    if (method === 'GET' && rest[0] === 'dashboard') {
      return dashboard(query.get('period'))
    }

    if (rest[0] === 'employees') {
      if (method === 'GET' && rest.length === 1) {
        const keyword = (query.get('keyword') || '').trim()
        const department = query.get('department') || ''
        const status = query.get('status') || ''
        const page = Number(query.get('page') || 1)
        const size = Number(query.get('size') || 10)
        let list = state.employees.slice()
        if (keyword) {
          list = list.filter(item =>
            item.name.includes(keyword) || item.employeeNo.includes(keyword) || item.position.includes(keyword)
          )
        }
        if (department) {
          list = list.filter(item => item.departmentId === department || item.department === department)
        }
        if (status) {
          list = list.filter(item => item.status === status)
        }
        const total = list.length
        return {
          items: list.slice((page - 1) * size, page * size),
          total,
          page,
          size,
          summary: {
            headcount: total,
            gross: list.reduce((sum, item) =>
              sum + Number(item.baseSalary) + Number(item.postAllowance) +
              Number(item.performancePay) + Number(item.allowance), 0)
          }
        }
      }
      if (method === 'GET' && rest.length === 2) {
        const employee = state.employees.find(item => item.id === rest[1])
        if (!employee) {
          fail('员工薪资档案不存在')
        }
        return employee
      }
      if (method === 'PUT' && rest.length === 3 && rest[2] === 'salary') {
        const employee = state.employees.find(item => item.id === rest[1])
        if (!employee) {
          fail('员工薪资档案不存在')
        }
        const editable = [
          'baseSalary', 'postAllowance', 'performancePay', 'allowance',
          'socialBase', 'housingFundBase', 'specialAdditional', 'bankName',
          'bankAccount', 'effectiveDate', 'status', 'position', 'level'
        ]
        editable.forEach(key => {
          if (body[key] !== undefined && body[key] !== null && body[key] !== '') {
            employee[key] = key === 'status' || key === 'position' || key === 'level' || key === 'effectiveDate' || key === 'bankName' || key === 'bankAccount'
              ? body[key]
              : Number(body[key])
          }
        })
        employee.bankAccount = String(employee.bankAccount).replace(/\s/g, '')
        state.employees = state.employees.map(item => (item.id === employee.id ? employee : item))
        Object.keys(state.rows).forEach(period => {
          state.rows[period] = rowsFor(period, periodFactor(period), state.employees)
        })
        recompute(state)
        return employee
      }
    }

    if (rest[0] === 'config' && rest[1] === 'items') {
      if (method === 'GET' && rest.length === 2) {
        return { items: state.items }
      }
      if (method === 'POST' && rest.length === 2) {
        const item = {
          id: `si_${Date.now()}`,
          code: body.code || `ITEM_${state.items.length + 1}`,
          name: body.name || '自定义薪资项目',
          type: body.type || 'EARNING',
          taxable: Boolean(body.taxable),
          formula: body.formula || '手工录入',
          enabled: body.enabled !== false,
          sort: state.items.length + 1,
          remark: body.remark || ''
        }
        state.items.push(item)
        return item
      }
      if (method === 'PUT' && rest.length === 3) {
        const item = state.items.find(entry => entry.id === rest[2])
        if (!item) {
          fail('薪资项目不存在')
        }
        ;['name', 'formula', 'remark', 'type', 'code'].forEach(key => {
          if (body[key] !== undefined) {
            item[key] = body[key]
          }
        })
        if (body.taxable !== undefined) {
          item.taxable = Boolean(body.taxable)
        }
        if (body.enabled !== undefined) {
          item.enabled = Boolean(body.enabled)
        }
        return item
      }
    }

    if (rest[0] === 'config' && rest[1] === 'social-insurance') {
      if (method === 'GET') {
        return state.social
      }
      if (method === 'PUT') {
        ;['region', 'effectiveFrom', 'socialBaseMin', 'socialBaseMax', 'fundBaseMin', 'fundBaseMax', 'fundRatio', 'medicalFixed', 'account'].forEach(key => {
          if (body[key] !== undefined) {
            state.social[key] = typeof state.social[key] === 'number' ? Number(body[key]) : body[key]
          }
        })
        if (Array.isArray(body.rates)) {
          state.social.rates = body.rates.map(rate => ({
            ...rate,
            personal: Number(rate.personal),
            company: Number(rate.company)
          }))
        }
        return state.social
      }
    }

    if (rest[0] === 'payroll') {
      if (method === 'GET' && rest[1] === 'periods') {
        return { periods: state.periods }
      }
      if (method === 'GET' && rest[1] === 'runs' && rest.length === 2) {
        const period = query.get('period')
        const runs = period ? state.runs.filter(item => item.period === period) : state.runs
        return { items: runs }
      }
      if (method === 'POST' && rest[1] === 'runs' && rest.length === 2) {
        const period = body.period || state.period
        if (!state.periods.some(item => item.period === period)) {
          fail('计薪期间不存在', 400)
        }
        const existing = runOf(state, period)
        if (existing) {
          return existing
        }
        const run = createPayrollRun(period, state.employees)
        state.runs.push(run)
        state.rows[period] = rowsFor(period, periodFactor(period), state.employees)
        recompute(state)
        return run
      }
      if (method === 'GET' && rest[1] === 'runs' && rest[3] === 'rows') {
        const run = state.runs.find(item => item.id === rest[2])
        if (!run) {
          fail('算薪批次不存在')
        }
        const department = query.get('department') || ''
        const keyword = (query.get('keyword') || '').trim()
        let rows = (state.rows[run.period] || []).slice()
        if (department && department !== 'ALL') {
          rows = rows.filter(item => item.departmentId === department)
        }
        if (keyword) {
          rows = rows.filter(item => item.name.includes(keyword) || item.employeeNo.includes(keyword))
        }
        return { items: rows, totals: totalsOf(rows), run }
      }
      if (method === 'POST' && rest[1] === 'runs' && rest.length === 4) {
        const run = state.runs.find(item => item.id === rest[2])
        if (!run) {
          fail('算薪批次不存在')
        }
        const action = rest[3]
        if (action === 'validate') {
          if (run.status === 'LOCKED') {
            fail('已锁定的薪酬批次不可重复校验', 409)
          }
          return { run, checks: CHECKS, checkedAt: nowText() }
        }
        if (action === 'calculate') {
          if (run.status === 'LOCKED') {
            fail('已锁定的薪酬批次不可重新试算', 409)
          }
          state.rows[run.period] = rowsFor(run.period, periodFactor(run.period), state.employees)
          const totals = totalsOf(state.rows[run.period])
          Object.assign(run, totals, {
            calculatedAt: nowText(),
            headcount: totals.headcount
          })
          return { run, rows: state.rows[run.period], totals }
        }
        if (action === 'submit') {
          if (run.status !== 'DRAFT') {
            fail('请先完成试算再提交审批', 409)
          }
          const runRows = state.rows[run.period] || []
          if (!runRows.length) {
            fail('工资表为空，请先执行薪酬试算', 409)
          }
          run.status = 'PENDING_APPROVAL'
          run.comment = body.comment || run.comment
          return run
        }
        if (action === 'approve') {
          if (run.status !== 'PENDING_APPROVAL') {
            fail('仅待审批批次可审批', 409)
          }
          run.status = 'APPROVED'
          run.approver = body.approver || '周敏'
          run.approvedAt = nowText()
          run.comment = body.comment || run.comment
          return run
        }
        if (action === 'lock') {
          if (run.status !== 'APPROVED') {
            fail('仅已审批批次可锁定', 409)
          }
          run.status = 'LOCKED'
          run.lockedAt = nowText()
          const meta = state.periods.find(item => item.period === run.period)
          if (meta) {
            meta.status = 'LOCKED'
          }
          state.period = state.periods.find(item => item.status === 'OPEN')?.period || run.period
          return run
        }
        fail('不支持的算薪动作', 400)
      }
    }

    if (rest[0] === 'payslips') {
      if (method === 'GET' && rest[1] === 'export') {
        const period = query.get('period') || state.period
        const employeeId = query.get('employeeId') || ''
        return exportPayslipCsv(listPayslips(state, period, employeeId), period, employeeId)
      }
      if (method === 'GET' && rest.length === 1) {
        const period = query.get('period') || state.period
        const employeeId = query.get('employeeId') || ''
        const items = listPayslips(state, period, employeeId)
        return { items, total: items.length, period }
      }
      if (method === 'GET' && rest.length === 2) {
        const period = query.get('period') || state.period
        const item = listPayslips(state, period).find(entry => entry.id === rest[1])
        if (!item) {
          fail('工资条不存在')
        }
        return item
      }
    }

    if (rest[0] === 'tax' && rest[1] === 'details' && method === 'GET') {
      const period = query.get('period') || state.period
      const employeeId = query.get('employeeId') || ''
      const items = taxItemsFor(period, state.employees)
      const summary = items.reduce((acc, item) => ({
        headcount: acc.headcount + 1,
        cumulativeIncome: acc.cumulativeIncome + item.cumulativeIncome,
        taxable: acc.taxable + item.taxable,
        cumulativeTax: acc.cumulativeTax + item.cumulativeTax,
        currentTax: acc.currentTax + item.currentTax
      }), { headcount: 0, cumulativeIncome: 0, taxable: 0, cumulativeTax: 0, currentTax: 0 })
      const employee = state.employees.find(item => item.id === employeeId)
      return {
        period,
        items,
        summary,
        employee: employee || null,
        months: employee ? taxMonthlyOf(employee, period) : []
      }
    }

    if (rest[0] === 'bank-files') {
      if (method === 'GET' && rest.length === 1) {
        const period = query.get('period') || ''
        const items = period
          ? state.bankBatches.filter(item => item.period === period)
          : state.bankBatches
        return { items, period }
      }
      if (method === 'POST' && rest.length === 1) {
        const period = body.period || state.period
        const rows = state.rows[period] || []
        if (!rows.length) {
          fail('当前期间没有可代发的工资数据', 409)
        }
        const existing = state.bankBatches.find(item => item.period === period)
        if (existing) {
          return existing
        }
        const batch = {
          id: `bb_${period.replace('-', '_')}`,
          period,
          bank: body.bank || '招商银行',
          accountCount: rows.filter(item => item.accountStatus === 'VALID').length,
          totalAmount: Number(totalsOf(rows).net.toFixed(2)),
          status: 'GENERATED',
          fileName: `代发工资-${period}.csv`,
          createdAt: nowText(),
          operator: body.operator || '林知夏'
        }
        state.bankBatches.unshift(batch)
        return batch
      }
      if (method === 'GET' && rest[2] === 'download') {
        const batch = state.bankBatches.find(item => item.id === rest[1])
        if (!batch) {
          fail('代发批次不存在')
        }
        return { fileName: batch.fileName, content: bankContent(state, batch) }
      }
    }

    fail(`演示数据未实现的接口：${method} ${path}`, 404)
  }

  return {
    state,
    handle(path, { method = 'GET', body } = {}) {
      const url = new URL(path, BASE)
      return handleRequest(url.pathname, method, url.searchParams, body)
    }
  }
}

export const mockTransport = createMockTransport()
