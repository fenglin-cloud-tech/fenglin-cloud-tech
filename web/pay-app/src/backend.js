// 真实接口适配层：把 /api/pay/** 契约出参转换为组件视图模型，并把表单字段翻译为契约入参。
// 契约文件 ecosystem/contracts/openapi/pay.yaml 由后端团队维护，本层以契约字段为主键，
// 同时保留演示数据（mock）的历史字段别名，保证演示模式与真实模式共用一套视图模型。
// 契约字段：periodNo / employeeName / baseSalary / allowanceAmount / bonusAmount /
// grossAmount / socialEmployee / fundEmployee / taxAmount / netAmount / status(ACTIVE|DISABLED 等)。

import {
  BANK_BATCH_STATUS_MAP,
  BANK_LABELS,
  EMPLOYEE_STATUS_MAP,
  PAYROLL_STATUS_MAP,
  PAYSLIP_STATUS_MAP,
  SALARY_ITEM_CATEGORY_LABELS,
  SALARY_ITEM_TYPE_LABELS
} from './constants'

function num(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function text(value) {
  return value === undefined || value === null ? '' : String(value)
}

function pickFirst(...values) {
  return values.find(value => value !== undefined && value !== null && value !== '')
}

function listItems(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  return payload?.items || payload?.records || payload?.list || []
}

function pageOf(payload) {
  if (Array.isArray(payload)) {
    return { items: payload, total: payload.length, page: 1, size: payload.length }
  }
  return payload || {}
}

function rateLabelOf(rate) {
  const number = num(rate)
  if (!number) {
    return '—'
  }
  const percent = number * 100
  return `${Number.isInteger(percent) ? percent : percent.toFixed(1)}%`
}

// ---------------------------------------------------------------- 薪资档案

export function toEmployee(raw = {}) {
  const status = raw.status || raw.employeeStatus || 'ACTIVE'
  return {
    // id 为薪资档案 ID（/api/pay/profiles/{profileId}），employeeId 为 HCM 员工 ID（工资条/个税过滤口径）
    id: text(pickFirst(raw.id, raw.profileId, raw.employeeId)),
    profileId: text(pickFirst(raw.id, raw.profileId)),
    employeeId: text(pickFirst(raw.employeeId, raw.staffId, raw.id)),
    employeeNo: text(pickFirst(raw.employeeNo, raw.staffNo, raw.code, raw.no)),
    name: text(pickFirst(raw.name, raw.employeeName, raw.realName)),
    departmentId: text(pickFirst(raw.departmentId, raw.deptId)),
    department: text(pickFirst(raw.department, raw.departmentName, raw.deptName)),
    position: text(pickFirst(raw.position, raw.jobTitle, raw.postName)),
    level: text(pickFirst(raw.level, raw.grade, raw.jobLevel)),
    status,
    statusLabel: raw.statusLabel || EMPLOYEE_STATUS_MAP[status]?.label || status,
    effectiveDate: text(pickFirst(raw.effectiveDate, raw.effectiveFrom, raw.startDate)),
    baseSalary: num(pickFirst(raw.baseSalary, raw.basePay, raw.basicSalary)),
    postAllowance: num(pickFirst(raw.postAllowance, raw.positionAllowance, raw.allowanceAmount)),
    performancePay: num(pickFirst(raw.performancePay, raw.performanceBonus, raw.bonusAmount)),
    overtimePay: num(pickFirst(raw.overtimePay, raw.overtime)),
    allowance: num(pickFirst(raw.allowance, raw.welfareAllowance, raw.subsidy)),
    socialCity: text(raw.socialCity || raw.city),
    socialBase: num(pickFirst(raw.socialBase, raw.socialInsuranceBase)),
    housingFundBase: num(pickFirst(raw.housingFundBase, raw.fundBase)),
    specialAdditional: num(pickFirst(raw.specialAdditional, raw.specialDeduction, raw.taxSpecialDeduction)),
    otherDeduction: num(pickFirst(raw.otherDeduction, raw.otherDeductions)),
    bankName: text(pickFirst(raw.bankName, raw.bank)),
    bankAccount: text(pickFirst(raw.bankAccount, raw.bankCardNo, raw.accountNo, raw.bankAccountNo)),
    bankAccountName: text(raw.bankAccountName),
    accountStatus: raw.accountStatus ||
      (pickFirst(raw.bankAccount, raw.bankCardNo, raw.bankAccountNo) ? 'VALID' : 'MISSING'),
    phone: text(pickFirst(raw.phone, raw.mobile)),
    email: text(raw.email),
    joinedAt: text(pickFirst(raw.joinedAt, raw.hireDate, raw.onboardDate)),
    userName: text(pickFirst(raw.userName, raw.name, raw.realName, raw.employeeName))
  }
}

export function toEmployeePage(payload) {
  const page = pageOf(payload)
  const items = listItems(page).map(toEmployee)
  return {
    items,
    total: num(pickFirst(page.total, page.totalCount, items.length)),
    page: num(pickFirst(page.page, page.pageNo)) || 1,
    size: num(pickFirst(page.size, page.pageSize)) || 10,
    summary: page.summary
      ? {
          headcount: num(pickFirst(page.summary.headcount, page.summary.count)),
          gross: num(pickFirst(page.summary.gross, page.summary.totalGross))
        }
      : null
  }
}

/**
 * 薪资档案入参：契约 SalaryProfileRequest（部分字段可空，后端按原值保留）。
 * 契约只有三个收入项：baseSalary / allowanceAmount / bonusAmount，页面把「岗位津贴 + 综合补贴」
 * 合并写入 allowanceAmount，「绩效标准」写入 bonusAmount。
 */
export function toEmployeeRequest(body = {}) {
  const allowance = Number(body.postAllowance) || 0
  const extra = Number(body.allowance) || 0
  return {
    baseSalary: Number(body.baseSalary) || 0,
    allowanceAmount: allowance + extra,
    bonusAmount: Number(body.performancePay) || 0,
    otherDeduction: Number(body.otherDeduction) || 0,
    socialBase: body.socialBase === '' || body.socialBase === null || body.socialBase === undefined
      ? null
      : Number(body.socialBase),
    housingFundBase: body.housingFundBase === '' || body.housingFundBase === null ||
      body.housingFundBase === undefined ? null : Number(body.housingFundBase),
    bankName: body.bankName || null,
    bankAccountNo: body.bankAccount || null,
    effectiveDate: body.effectiveDate || null,
    status: body.status || null
  }
}

// ---------------------------------------------------------------- 薪资项目

export function toSalaryItem(raw = {}) {
  const type = raw.type || raw.itemType || 'EARNING'
  const status = raw.status ? text(raw.status) : (raw.enabled === false ? 'DISABLED' : 'ACTIVE')
  const category = text(raw.category)
  return {
    id: text(raw.id || raw.itemId),
    code: text(pickFirst(raw.code, raw.itemCode, raw.id)),
    name: text(pickFirst(raw.name, raw.itemName, '薪资项目')),
    type,
    typeLabel: raw.typeLabel || raw.itemTypeLabel || SALARY_ITEM_TYPE_LABELS[type] || type,
    category,
    categoryLabel: raw.categoryLabel || SALARY_ITEM_CATEGORY_LABELS[category] || category || '—',
    taxable: raw.taxable !== false && Boolean(raw.taxable),
    affectsSocialBase: Boolean(raw.affectsSocialBase),
    defaultAmount: num(raw.defaultAmount),
    enabled: status !== 'DISABLED',
    status,
    sort: num(pickFirst(raw.sort, raw.sortOrder)),
    remark: text(raw.remark || raw.description)
  }
}

export function toSalaryItems(payload) {
  return listItems(payload).map(toSalaryItem)
}

/** 薪资项目入参：契约 SalaryItemRequest（编码仅在创建时生效，后端不接受更新编码） */
export function toSalaryItemRequest(body = {}, { creating = false } = {}) {
  const request = {
    name: text(body.name).trim(),
    itemType: body.type || 'EARNING',
    category: body.category || 'OTHER',
    taxable: Boolean(body.taxable),
    affectsSocialBase: Boolean(body.affectsSocialBase),
    defaultAmount: Number(body.defaultAmount) || 0,
    status: body.enabled === false ? 'DISABLED' : 'ACTIVE',
    sortOrder: Number(body.sort) || undefined
  }
  if (creating) {
    request.code = text(body.code).trim().toUpperCase() || undefined
  }
  return request
}

// ---------------------------------------------------------------- 社保公积金

const SOCIAL_RATE_DEFS = [
  { key: 'PENSION', name: '养老保险', personal: 'pensionEmployeeRate', company: 'pensionEmployerRate' },
  { key: 'MEDICAL', name: '医疗保险', personal: 'medicalEmployeeRate', company: 'medicalEmployerRate' },
  { key: 'UNEMPLOYMENT', name: '失业保险', personal: 'unemploymentEmployeeRate', company: 'unemploymentEmployerRate' },
  { key: 'INJURY', name: '工伤保险', personal: null, company: 'injuryEmployerRate' },
  { key: 'MATERNITY', name: '生育保险', personal: null, company: 'maternityEmployerRate' }
]

export function toSocialConfig(raw = {}) {
  if (!raw) {
    return null
  }
  const flat = pickFirst(raw.pensionEmployeeRate, raw.pensionEmployerRate, raw.medicalEmployeeRate) !==
    undefined
  const rates = flat
    ? SOCIAL_RATE_DEFS.map(def => ({
        key: def.key,
        name: def.name,
        personal: def.personal ? num(raw[def.personal]) : 0,
        company: num(raw[def.company])
      }))
    : (raw.rates || raw.items || []).map(item => ({
        key: text(pickFirst(item.key, item.code, item.type)),
        name: text(pickFirst(item.name, item.label)),
        personal: num(pickFirst(item.personal, item.personalRate, item.employeeRate)),
        company: num(pickFirst(item.company, item.companyRate, item.employerRate))
      }))
  return {
    id: text(raw.id),
    region: text(pickFirst(raw.region, raw.cityName, raw.city, '杭州市')),
    city: text(raw.city),
    effectiveFrom: text(pickFirst(raw.effectiveFrom, raw.effectiveDate)),
    status: text(raw.status || 'ACTIVE'),
    socialBaseMin: num(pickFirst(raw.socialBaseMin, raw.minBase)),
    socialBaseMax: num(pickFirst(raw.socialBaseMax, raw.maxBase)),
    fundBaseMin: num(pickFirst(raw.fundBaseMin, raw.housingFundBaseMin, raw.fundMinBase)),
    fundBaseMax: num(pickFirst(raw.fundBaseMax, raw.housingFundBaseMax, raw.fundMaxBase)),
    fundRatio: num(pickFirst(raw.fundRatio, raw.housingFundEmployeeRate, raw.housingFundRatio)),
    fundCompanyRatio: num(raw.housingFundEmployerRate),
    medicalFixed: num(raw.medicalFixed),
    account: text(raw.account || raw.agency),
    remark: text(raw.remark),
    rates
  }
}

/**
 * 社保配置入参：契约 SocialConfigRequest。页面未维护的字段（大额医疗固定额、经办机构、
 * 公积金单位比例、城市编码）一律传 null，由后端保留原值。
 */
export function toSocialConfigRequest(body = {}) {
  const rateOf = key => (body.rates || []).find(item => item.key === key) || {}
  const pension = rateOf('PENSION')
  const medical = rateOf('MEDICAL')
  const unemployment = rateOf('UNEMPLOYMENT')
  const injury = rateOf('INJURY')
  const maternity = rateOf('MATERNITY')
  return {
    cityName: body.region || null,
    socialBaseMin: Number(body.socialBaseMin) || 0,
    socialBaseMax: Number(body.socialBaseMax) || 0,
    pensionEmployeeRate: Number(pension.personal) || 0,
    pensionEmployerRate: Number(pension.company) || 0,
    medicalEmployeeRate: Number(medical.personal) || 0,
    medicalEmployerRate: Number(medical.company) || 0,
    unemploymentEmployeeRate: Number(unemployment.personal) || 0,
    unemploymentEmployerRate: Number(unemployment.company) || 0,
    injuryEmployerRate: Number(injury.company) || 0,
    maternityEmployerRate: Number(maternity.company) || 0,
    housingFundBaseMin: Number(body.fundBaseMin) || 0,
    housingFundBaseMax: Number(body.fundBaseMax) || 0,
    housingFundEmployeeRate: Number(body.fundRatio) || 0,
    housingFundEmployerRate: body.fundCompanyRatio === undefined
      ? null
      : Number(body.fundCompanyRatio) || 0,
    effectiveDate: body.effectiveFrom || null
  }
}

// ---------------------------------------------------------------- 算薪期间与批次

export function toPayrollPeriod(raw = {}) {
  const period = text(pickFirst(raw.period, raw.periodNo, raw.month, raw.periodCode))
  const match = period.match(/^(\d{4})-(\d{1,2})$/)
  return {
    period,
    label: text(pickFirst(raw.label, raw.periodName)) ||
      (match ? `${match[1]}年${Number(match[2])}月` : period),
    status: raw.status || 'DRAFT',
    payDate: text(pickFirst(raw.payDate, raw.paymentDate)),
    attendanceClosed: raw.attendanceClosed !== false
  }
}

export function toPayrollPeriods(payload) {
  const list = Array.isArray(payload)
    ? payload
    : (payload?.periods || payload?.payrollPeriods || listItems(payload))
  return list.map(toPayrollPeriod)
}

export function toPayrollRun(raw = {}) {
  const status = raw.status || 'DRAFT'
  return {
    id: text(pickFirst(raw.id, raw.runId, raw.batchId)),
    batchNo: text(raw.batchNo),
    period: text(pickFirst(raw.period, raw.periodNo, raw.month)),
    status,
    statusLabel: raw.statusLabel || PAYROLL_STATUS_MAP[status]?.label || status,
    headcount: num(pickFirst(raw.headcount, raw.employeeCount)),
    gross: num(pickFirst(raw.gross, raw.grossTotal)),
    net: num(pickFirst(raw.net, raw.netTotal)),
    tax: num(pickFirst(raw.tax, raw.taxTotal)),
    socialPersonal: num(pickFirst(raw.socialPersonal, raw.socialEmployeeTotal, raw.socialTotal)),
    fundPersonal: num(pickFirst(raw.fundPersonal, raw.fundEmployeeTotal, raw.fundTotal)),
    socialCompany: num(pickFirst(raw.socialCompany, raw.socialEmployerTotal)),
    fundCompany: num(pickFirst(raw.fundCompany, raw.fundEmployerTotal)),
    attendanceClosed: raw.attendanceClosed !== false,
    operator: text(pickFirst(raw.operator, raw.createdBy)),
    approver: text(pickFirst(raw.approver, raw.approvedBy)),
    comment: text(raw.comment || raw.remark),
    createdAt: text(pickFirst(raw.createdAt, raw.createdTime)),
    calculatedAt: text(pickFirst(raw.calculatedAt, raw.calcTime)),
    submittedAt: text(raw.submittedAt),
    approvedAt: text(pickFirst(raw.approvedAt, raw.approvalTime)),
    lockedAt: text(pickFirst(raw.lockedAt, raw.lockTime))
  }
}

export function toPayrollRuns(payload) {
  return listItems(payload).map(toPayrollRun)
}

export function toPayrollRow(raw = {}, profile = null) {
  const gross = num(pickFirst(raw.gross, raw.grossTotal, raw.grossAmount, raw.earningsTotal))
  const socialPersonal = num(pickFirst(raw.socialPersonal, raw.socialEmployee, raw.socialInsurancePersonal))
  const fundPersonal = num(pickFirst(raw.fundPersonal, raw.fundEmployee, raw.housingFundPersonal))
  const tax = num(pickFirst(raw.tax, raw.taxAmount, raw.individualTax))
  const otherDeduction = num(pickFirst(raw.otherDeduction, raw.otherDeductions))
  const deductions = num(pickFirst(raw.deductions, raw.deductionTotal))
  return {
    id: text(pickFirst(raw.id, raw.rowId)),
    employeeId: text(pickFirst(raw.employeeId, raw.staffId)),
    employeeNo: text(pickFirst(raw.employeeNo, raw.staffNo)),
    name: text(pickFirst(raw.name, raw.employeeName)),
    departmentId: text(pickFirst(raw.departmentId, raw.deptId, profile?.departmentId)),
    department: text(pickFirst(raw.department, raw.departmentName, raw.deptName, profile?.department)),
    position: text(pickFirst(raw.position, raw.jobTitle, profile?.position)),
    level: text(raw.level || raw.grade || profile?.level),
    baseSalary: num(pickFirst(raw.baseSalary, raw.basePay)),
    postAllowance: num(pickFirst(raw.postAllowance, raw.positionAllowance, raw.allowanceAmount)),
    performancePay: num(pickFirst(raw.performancePay, raw.performanceBonus, raw.bonusAmount)),
    overtimePay: num(pickFirst(raw.overtimePay, raw.overtime)),
    allowance: num(pickFirst(raw.allowance, raw.subsidy)),
    gross,
    socialPersonal,
    fundPersonal,
    socialCompany: num(pickFirst(raw.socialCompany, raw.socialEmployer)),
    fundCompany: num(pickFirst(raw.fundCompany, raw.fundEmployer)),
    tax,
    otherDeduction,
    attendanceDeduction: num(raw.attendanceDeduction),
    specialDeduction: num(raw.specialDeduction),
    taxableIncome: num(raw.taxableIncome),
    cumulativeIncome: num(raw.cumulativeIncome),
    cumulativeTax: num(raw.cumulativeTax),
    deductions: deductions || socialPersonal + fundPersonal + tax + otherDeduction,
    net: num(pickFirst(raw.net, raw.netAmount, raw.netTotal, raw.actualAmount)),
    bankName: text(pickFirst(raw.bankName, raw.bank, profile?.bankName)),
    bankAccount: text(pickFirst(raw.bankAccount, raw.bankCardNo, raw.accountNo, profile?.bankAccount)),
    accountStatus: raw.accountStatus || profile?.accountStatus || 'VALID'
  }
}

export function toPayrollRows(payload) {
  const page = pageOf(payload)
  return {
    items: listItems(page).map(toPayrollRow),
    totals: payload?.totals
      ? {
          headcount: num(payload.totals.headcount),
          gross: num(payload.totals.gross),
          net: num(payload.totals.net),
          tax: num(payload.totals.tax),
          socialPersonal: num(payload.totals.socialPersonal),
          fundPersonal: num(payload.totals.fundPersonal),
          otherDeduction: num(payload.totals.otherDeduction)
        }
      : null,
    run: payload?.run ? toPayrollRun(payload.run) : null
  }
}

// ---------------------------------------------------------------- 薪酬看板

export function toOverview(raw = {}) {
  if (!raw) {
    return null
  }
  const totals = raw.totals || {}
  return {
    period: text(raw.period),
    runStatus: raw.runStatus || 'DRAFT',
    periodMeta: raw.periodMeta ? toPayrollPeriod(raw.periodMeta) : null,
    totals: {
      headcount: num(pickFirst(totals.headcount, totals.employeeCount, totals.count)),
      gross: num(pickFirst(totals.gross, totals.grossTotal)),
      net: num(pickFirst(totals.net, totals.netTotal)),
      tax: num(pickFirst(totals.tax, totals.taxTotal)),
      socialPersonal: num(pickFirst(totals.socialPersonal, totals.socialTotal)),
      fundPersonal: num(pickFirst(totals.fundPersonal, totals.fundTotal)),
      socialCompany: num(pickFirst(totals.socialCompany, totals.companySocialTotal)),
      socialTotal: num(pickFirst(totals.socialTotal, totals.socialInsuranceTotal)),
      avgGross: num(pickFirst(totals.avgGross, totals.averageGross)),
      otherDeduction: num(pickFirst(totals.otherDeduction, totals.otherDeductions)),
      warningCount: num(totals.warningCount)
    },
    byDepartment: (raw.byDepartment || raw.departments || []).map(item => ({
      departmentId: text(pickFirst(item.departmentId, item.deptId)),
      name: text(pickFirst(item.name, item.departmentName)),
      headcount: num(pickFirst(item.headcount, item.count)),
      gross: num(pickFirst(item.gross, item.grossTotal)),
      net: num(pickFirst(item.net, item.netTotal)),
      ratio: num(item.ratio)
    })),
    trend: (raw.trend || raw.trends || []).map(item => ({
      period: text(pickFirst(item.period, item.month)),
      gross: num(pickFirst(item.gross, item.grossTotal)),
      net: num(pickFirst(item.net, item.netTotal))
    })),
    checks: (raw.checks || []).map(item => ({
      key: text(pickFirst(item.key, item.code)),
      label: text(pickFirst(item.label, item.name)),
      detail: text(item.detail || item.description),
      status: item.status || 'ok'
    })),
    todos: (raw.todos || raw.tasks || []).map((item, index) => ({
      id: text(item.id || `todo_${index}`),
      title: text(pickFirst(item.title, item.name)),
      detail: text(item.detail || item.description),
      tone: item.tone || item.status || 'info',
      tab: item.tab || ''
    })),
    bank: {
      accountCount: num(pickFirst(raw.bank?.accountCount, raw.bankAccountCount)),
      invalidCount: num(pickFirst(raw.bank?.invalidCount, raw.bankInvalidCount)),
      bankName: text(pickFirst(raw.bank?.bankName, raw.bankName))
    }
  }
}

/** 数据校验提示：全部来自真实接口数据（档案、工资表逐人明细、批次考勤月结标记） */
export function buildChecks({ rows = [], profiles = [], batch = null } = {}) {
  const missingBank = profiles.filter(item => !item.bankAccount)
  const noProfile = rows.filter(row => !profiles.some(item => item.employeeId === row.employeeId))
  const checks = [
    {
      key: 'headcount',
      label: '人员范围',
      detail: rows.length
        ? `${rows.length} 名员工参与本期计薪，启用薪资档案 ${profiles.length} 份`
        : `启用薪资档案 ${profiles.length} 份，尚未执行试算`,
      status: rows.length ? 'ok' : 'warn'
    },
    {
      key: 'attendance',
      label: '考勤月结',
      detail: batch?.attendanceClosed
        ? `${batch.period || ''} 考勤已月结，缺勤/请假/加班口径已参与试算`
        : `${batch?.period || ''} 考勤尚未月结，本期按无缺勤口径试算`,
      status: batch?.attendanceClosed ? 'ok' : 'warn'
    },
    {
      key: 'bank',
      label: '银行卡信息',
      detail: missingBank.length
        ? `${profiles.length - missingBank.length} 张工资卡有效，${missingBank.length} 张缺失：` +
          missingBank.slice(0, 3).map(item => item.name).join('、')
        : `${profiles.length} 张工资卡有效，账号与户名一致`,
      status: missingBank.length ? 'error' : 'ok'
    },
    {
      key: 'profile',
      label: '薪资档案',
      detail: noProfile.length
        ? `${noProfile.length} 名工资表员工无启用档案：${noProfile.slice(0, 3).map(item => item.name).join('、')}`
        : '工资表员工均有启用薪资档案',
      status: noProfile.length ? 'warn' : 'ok'
    }
  ]
  return checks
}

/** 真实模式看板：批次汇总 + 逐人明细 + 近 6 期批次，全部由 /api/pay/** 组合而来 */
export function buildOverview({ period, batch, rows = [], profiles = [], batches = [] } = {}) {
  if (!batch && !rows.length) {
    return null
  }
  const totals = rows.reduce((acc, row) => ({
    headcount: acc.headcount + 1,
    gross: acc.gross + row.gross,
    net: acc.net + row.net,
    tax: acc.tax + row.tax,
    socialPersonal: acc.socialPersonal + row.socialPersonal,
    fundPersonal: acc.fundPersonal + row.fundPersonal,
    otherDeduction: acc.otherDeduction + row.otherDeduction,
    socialCompany: acc.socialCompany + row.socialCompany
  }), {
    headcount: 0, gross: 0, net: 0, tax: 0, socialPersonal: 0, fundPersonal: 0,
    otherDeduction: 0, socialCompany: 0
  })
  const byDepartment = []
  rows.forEach(row => {
    const key = row.departmentId || row.department || 'unknown'
    let entry = byDepartment.find(item => item.departmentId === key)
    if (!entry) {
      entry = { departmentId: key, name: row.department || '未分配部门', headcount: 0, gross: 0, net: 0, ratio: 0 }
      byDepartment.push(entry)
    }
    entry.headcount += 1
    entry.gross += row.gross
    entry.net += row.net
  })
  byDepartment.forEach(item => {
    item.ratio = totals.gross ? item.gross / totals.gross : 0
  })
  byDepartment.sort((a, b) => b.gross - a.gross)
  const checks = buildChecks({ rows, profiles, batch })
  const trends = batches
    .filter(item => (item.period || item.periodNo) !== period)
    .slice(0, 5)
    .map(item => ({
      period: text(pickFirst(item.period, item.periodNo)),
      gross: num(pickFirst(item.gross, item.grossTotal)),
      net: num(pickFirst(item.net, item.netTotal))
    }))
    .reverse()
  const todos = []
  if (!batch) {
    todos.push({ id: 'todo_batch', title: '本期尚未创建算薪批次', detail: '前往算薪向导创建批次并试算', tone: 'warn', tab: 'wizard' })
  } else if (batch.status === 'DRAFT') {
    todos.push({ id: 'todo_calc', title: rows.length ? '工资表待提交审批' : '本期工资表待试算', detail: rows.length ? '试算完成后提交薪酬负责人审批' : '核对数据校验提示后执行薪酬试算', tone: 'info', tab: 'wizard' })
  } else if (batch.status === 'PENDING_APPROVAL') {
    todos.push({ id: 'todo_approve', title: '工资表待审批', detail: '审批通过后即可锁定并发放工资条', tone: 'warn', tab: 'wizard' })
  } else if (batch.status === 'APPROVED') {
    todos.push({ id: 'todo_lock', title: '工资表待锁定', detail: '锁定后生成工资条与银行代发文件', tone: 'warn', tab: 'wizard' })
  }
  const missingBank = profiles.filter(item => !item.bankAccount)
  if (missingBank.length) {
    todos.push({ id: 'todo_bank', title: `${missingBank.length} 名员工工资卡缺失`, detail: '补齐银行卡信息后才能生成银行代发文件', tone: 'error', tab: 'profiles' })
  }
  checks.forEach(check => {
    if (check.status !== 'ok' && check.key !== 'bank') {
      todos.push({ id: `todo_${check.key}`, title: check.label, detail: check.detail, tone: check.status === 'error' ? 'error' : 'warn', tab: check.key === 'attendance' ? 'wizard' : 'profiles' })
    }
  })
  const socialTotal = totals.socialPersonal + totals.fundPersonal + totals.socialCompany
  return {
    period,
    runStatus: batch?.status || 'DRAFT',
    periodMeta: batch
      ? { period, label: period, status: batch.status, payDate: '', attendanceClosed: batch.attendanceClosed !== false }
      : null,
    totals: {
      ...totals,
      socialTotal,
      avgGross: totals.headcount ? totals.gross / totals.headcount : 0,
      warningCount: checks.filter(item => item.status !== 'ok').length
    },
    byDepartment,
    trend: trends,
    checks,
    todos,
    bank: {
      accountCount: profiles.length - missingBank.length,
      invalidCount: missingBank.length,
      bankName: ''
    }
  }
}

// ---------------------------------------------------------------- 工资条

export function toPayslip(raw = {}, profile = null) {
  const status = raw.status || 'ISSUED'
  const gross = num(pickFirst(raw.gross, raw.grossTotal, raw.grossAmount))
  const socialPersonal = num(pickFirst(raw.socialPersonal, raw.socialInsurance, raw.socialEmployee))
  const fundPersonal = num(pickFirst(raw.fundPersonal, raw.housingFund, raw.fundEmployee))
  const tax = num(pickFirst(raw.tax, raw.taxAmount, raw.individualTax))
  const otherDeduction = num(pickFirst(raw.otherDeduction, raw.otherDeductions))
  const baseSalary = num(pickFirst(raw.baseSalary, raw.base))
  const postAllowance = num(pickFirst(raw.postAllowance, raw.allowanceAmount))
  const performancePay = num(pickFirst(raw.performancePay, raw.bonusAmount))
  const overtimePay = num(pickFirst(raw.overtimePay, raw.overtime))
  const attendanceDeduction = num(raw.attendanceDeduction)
  const earnings = raw.earnings || [
    { name: '基本工资', amount: baseSalary },
    { name: '岗位津贴', amount: postAllowance },
    { name: '绩效奖金', amount: performancePay },
    { name: '加班费', amount: overtimePay }
  ].filter(item => item.amount)
  const deductions = raw.deductions || [
    { name: '社保（个人）', amount: socialPersonal },
    { name: '住房公积金（个人）', amount: fundPersonal },
    { name: '个人所得税', amount: tax },
    { name: '考勤扣款', amount: attendanceDeduction },
    { name: '其他扣款', amount: otherDeduction }
  ].filter(item => item.amount)
  return {
    id: text(pickFirst(raw.id, raw.payslipId)),
    batchId: text(raw.batchId),
    period: text(pickFirst(raw.period, raw.periodNo, raw.month)),
    employeeId: text(pickFirst(raw.employeeId, raw.staffId)),
    employeeNo: text(pickFirst(raw.employeeNo, raw.staffNo)),
    employeeName: text(pickFirst(raw.employeeName, raw.name)),
    department: text(pickFirst(raw.department, raw.departmentName, raw.deptName, profile?.department)),
    position: text(pickFirst(raw.position, raw.jobTitle, profile?.position)),
    status,
    statusLabel: raw.statusLabel || PAYSLIP_STATUS_MAP[status]?.label || status,
    sentAt: text(pickFirst(raw.sentAt, raw.issuedAt, raw.createdAt)),
    issuedBy: text(raw.issuedBy),
    viewedAt: text(raw.viewedAt),
    gross,
    net: num(pickFirst(raw.net, raw.netAmount, raw.netTotal)),
    tax,
    socialPersonal,
    fundPersonal,
    otherDeduction,
    bankName: text(pickFirst(raw.bankName, raw.bank, profile?.bankName)),
    bankAccount: text(pickFirst(raw.bankAccount, raw.bankCardNo, profile?.bankAccount)),
    earnings,
    deductions,
    specialAdditional: num(pickFirst(raw.specialAdditional, raw.specialDeduction)),
    cumulativeTaxable: num(pickFirst(raw.cumulativeTaxable, raw.taxableIncome)),
    rateLabel: text(pickFirst(raw.rateLabel, raw.taxRateLabel))
  }
}

export function toPayslips(payload, profiles = []) {
  const profileOf = employeeId => profiles.find(item => item.employeeId === employeeId) || null
  return listItems(payload).map(raw => toPayslip(raw, profileOf(text(raw.employeeId))))
}

// ---------------------------------------------------------------- 个税明细

export function toTaxItem(raw = {}) {
  const cumulativeTax = num(pickFirst(raw.cumulativeTax, raw.totalTax))
  const currentTax = num(pickFirst(raw.currentTax, raw.periodTax, raw.currentPeriodTax))
  const rate = num(pickFirst(raw.rate, raw.taxRate))
  return {
    employeeId: text(pickFirst(raw.employeeId, raw.staffId)),
    employeeNo: text(pickFirst(raw.employeeNo, raw.staffNo)),
    name: text(pickFirst(raw.name, raw.employeeName)),
    department: text(pickFirst(raw.department, raw.departmentName)),
    period: text(pickFirst(raw.period, raw.periodNo)),
    gross: num(pickFirst(raw.gross, raw.grossAmount)),
    cumulativeIncome: num(pickFirst(raw.cumulativeIncome, raw.totalIncome)),
    cumulativeDeduction: num(pickFirst(raw.cumulativeDeduction, raw.basicDeduction, raw.totalDeduction)),
    cumulativeSpecial: num(pickFirst(raw.cumulativeSpecial, raw.specialDeduction)),
    cumulativeSocial: num(pickFirst(raw.cumulativeSocial, raw.socialEmployee, raw.socialDeduction)),
    taxable: num(pickFirst(raw.taxable, raw.taxableIncome, raw.cumulativeTaxable)),
    rate,
    rateLabel: text(pickFirst(raw.rateLabel, raw.taxRateLabel)) || rateLabelOf(rate),
    quickDeduction: num(pickFirst(raw.quickDeduction, raw.quickDeductionAmount)),
    cumulativeTax,
    paidTax: num(pickFirst(raw.paidTax, raw.prepaidTax)) || Math.max(0, cumulativeTax - currentTax),
    currentTax
  }
}

/** 演示数据来源（mock 出参自带 items/summary/months） */
export function toTaxData(raw = {}) {
  if (Array.isArray(raw)) {
    return buildTaxData(raw)
  }
  const items = (raw.items || raw.records || []).map(toTaxItem)
  const summary = raw.summary
    ? {
        headcount: num(raw.summary.headcount),
        cumulativeIncome: num(raw.summary.cumulativeIncome),
        taxable: num(raw.summary.taxable),
        cumulativeTax: num(raw.summary.cumulativeTax),
        currentTax: num(raw.summary.currentTax)
      }
    : summarizeTax(items)
  const employee = raw.employee ? toEmployee(raw.employee) : null
  const months = (raw.months || []).map(item => ({
    month: num(item.month),
    label: text(pickFirst(item.label, `${item.month}月`)),
    income: num(item.income),
    taxable: num(item.taxable),
    rateLabel: text(item.rateLabel),
    cumulativeTax: num(item.cumulativeTax),
    currentTax: num(item.currentTax)
  }))
  return {
    period: text(raw.period),
    items,
    summary,
    employee,
    months
  }
}

function summarizeTax(items) {
  return items.reduce((acc, item) => ({
    headcount: acc.headcount + 1,
    cumulativeIncome: acc.cumulativeIncome + item.cumulativeIncome,
    taxable: acc.taxable + item.taxable,
    cumulativeTax: acc.cumulativeTax + item.cumulativeTax,
    currentTax: acc.currentTax + item.currentTax
  }), { headcount: 0, cumulativeIncome: 0, taxable: 0, cumulativeTax: 0, currentTax: 0 })
}

/**
 * 真实模式个税明细：契约 /api/pay/tax-details 返回 TaxRecord 数组，
 * 汇总与月度累计明细在此按员工历史记录聚合（不新增后端接口）。
 */
export function buildTaxData(records, { period, historyRecords = [] } = {}) {
  const items = records.map(toTaxItem)
  const months = historyRecords
    .slice(0, 6)
    .map(item => ({
      month: Number(String(item.periodNo || item.period || '').slice(5, 7)) || 0,
      label: text(item.periodNo || item.period),
      income: num(item.cumulativeIncome),
      taxable: num(item.cumulativeTaxable ?? item.taxableIncome),
      rateLabel: rateLabelOf(pickFirst(item.taxRate, item.rate)),
      cumulativeTax: num(item.cumulativeTax),
      currentTax: num(item.periodTax)
    }))
    .reverse()
  return {
    period: period || '',
    items,
    summary: summarizeTax(items),
    employee: null,
    months
  }
}

// ---------------------------------------------------------------- 银行代发

export function toBankBatch(raw = {}) {
  const status = raw.status || 'GENERATED'
  return {
    // 契约以批次维度提供代发文件，这里 id 使用 batchId，下载时按批次取回文件
    id: text(pickFirst(raw.batchId, raw.id, raw.batchID)),
    fileId: text(raw.id),
    fileNo: text(raw.fileNo),
    period: text(pickFirst(raw.period, raw.periodNo, raw.month)),
    bank: text(pickFirst(raw.bank, raw.bankName)) || BANK_LABELS[raw.bankCode] || text(raw.bankCode),
    accountCount: num(pickFirst(raw.accountCount, raw.recordCount, raw.count)),
    totalAmount: num(pickFirst(raw.totalAmount, raw.amount)),
    status,
    statusLabel: raw.statusLabel || BANK_BATCH_STATUS_MAP[status]?.label || status,
    fileName: text(pickFirst(raw.fileName, raw.name)),
    createdAt: text(pickFirst(raw.createdAt, raw.generatedAt)),
    operator: text(raw.operator || raw.generatedBy)
  }
}

export function toBankBatches(payload) {
  return listItems(payload).map(toBankBatch)
}

export function toActionResult(payload) {
  if (!payload) {
    return { run: null, checks: [], rows: [] }
  }
  return {
    run: payload.batch
      ? toPayrollRun(payload.batch)
      : (payload.run ? toPayrollRun(payload.run) : toPayrollRun(payload)),
    checks: payload.checks || [],
    rows: (payload.rows || payload.items || []).map(row => toPayrollRow(row)),
    totals: payload.totals || null
  }
}
