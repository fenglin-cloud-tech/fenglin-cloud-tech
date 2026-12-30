// 丰麟云人力·薪酬与个税：演示数据与算薪口径
// 金额单位统一为元；个税采用居民个人工资薪金累计预扣法（年度累计、按月补退）

import { DEPARTMENTS, TAX_BRACKETS } from '../constants'
import { monthOf } from '../format'

export const SOCIAL_RATES = {
  pensionPersonal: 0.08,
  medicalPersonal: 0.02,
  unemploymentPersonal: 0.005,
  pensionCompany: 0.14,
  medicalCompany: 0.095,
  unemploymentCompany: 0.005,
  injuryCompany: 0.002,
  maternityCompany: 0.012,
  housingFundPersonal: 0.12,
  housingFundCompany: 0.12
}


function employee(seed) {
  return {
    socialBase: 0,
    housingFundBase: 0,
    overtimePay: 0,
    allowance: 0,
    otherDeduction: 0,
    specialAdditional: 0,
    ...seed
  }
}

export const EMPLOYEES = [
  employee({
    id: 'E001', employeeNo: 'FL-2019-0012', name: '陈亦然', departmentId: 'd_rd', department: '平台研发部',
    position: '高级前端工程师', level: 'P7', status: 'ACTIVE', effectiveDate: '2026-04-01',
    baseSalary: 28000, postAllowance: 4500, performancePay: 6000, allowance: 600, overtimePay: 1200,
    socialBase: 24930, housingFundBase: 24930, specialAdditional: 3000, otherDeduction: 0,
    bankName: '招商银行', bankAccount: '6214835200198821', accountStatus: 'VALID',
    phone: '138****2110', email: 'chenyiran@fenglin.demo', joinedAt: '2019-03-11',
    userName: '陈亦然'
  }),
  employee({
    id: 'E002', employeeNo: 'FL-2018-0007', name: '林知夏', departmentId: 'd_fin', department: '财务中心',
    position: '薪酬绩效主管', level: 'P6', status: 'ACTIVE', effectiveDate: '2026-01-01',
    baseSalary: 22000, postAllowance: 3000, performancePay: 5000, allowance: 500, overtimePay: 0,
    socialBase: 22000, housingFundBase: 22000, specialAdditional: 2000, otherDeduction: 120,
    bankName: '中国工商银行', bankAccount: '6222021200097745', accountStatus: 'VALID',
    phone: '139****8821', email: 'linzhixia@fenglin.demo', joinedAt: '2018-07-02',
    userName: '林知夏'
  }),
  employee({
    id: 'E003', employeeNo: 'FL-2020-0045', name: '周衍', departmentId: 'd_rd', department: '平台研发部',
    position: '后端工程师', level: 'P6', status: 'ACTIVE', effectiveDate: '2026-03-01',
    baseSalary: 24000, postAllowance: 3500, performancePay: 4500, allowance: 600, overtimePay: 800,
    socialBase: 24000, housingFundBase: 24000, specialAdditional: 1000, otherDeduction: 0,
    bankName: '中国建设银行', bankAccount: '6217003810045568', accountStatus: 'VALID',
    phone: '137****5566', email: 'zhouyan@fenglin.demo', joinedAt: '2020-05-18',
    userName: '周衍'
  }),
  employee({
    id: 'E004', employeeNo: 'FL-2020-0061', name: '苏晚', departmentId: 'd_rd', department: '平台研发部',
    position: '产品经理', level: 'P6', status: 'ACTIVE', effectiveDate: '2026-06-01',
    baseSalary: 23000, postAllowance: 3000, performancePay: 5000, allowance: 500, overtimePay: 0,
    socialBase: 23000, housingFundBase: 23000, specialAdditional: 2500, otherDeduction: 0,
    bankName: '招商银行', bankAccount: '6214831100276639', accountStatus: 'VALID',
    phone: '136****1199', email: 'suwan@fenglin.demo', joinedAt: '2020-08-03',
    userName: '苏晚'
  }),
  employee({
    id: 'E005', employeeNo: 'FL-2021-0088', name: '罗一鸣', departmentId: 'd_sales', department: '销售中心',
    position: '大客户经理', level: 'P5', status: 'ACTIVE', effectiveDate: '2026-02-01',
    baseSalary: 16000, postAllowance: 2000, performancePay: 12000, allowance: 800, overtimePay: 0,
    socialBase: 16000, housingFundBase: 16000, specialAdditional: 1000, otherDeduction: 500,
    bankName: '中国农业银行', bankAccount: '6228480400123389', accountStatus: 'VALID',
    phone: '135****3300', email: 'luoyiming@fenglin.demo', joinedAt: '2021-02-22',
    userName: '罗一鸣'
  }),
  employee({
    id: 'E006', employeeNo: 'FL-2022-0102', name: '顾清', departmentId: 'd_hr', department: '人力资源部',
    position: 'HRBP', level: 'P5', status: 'ACTIVE', effectiveDate: '2026-05-01',
    baseSalary: 15000, postAllowance: 2000, performancePay: 3000, allowance: 500, overtimePay: 0,
    socialBase: 15000, housingFundBase: 15000, specialAdditional: 2000, otherDeduction: 0,
    bankName: '中国工商银行', bankAccount: '6222021200174420', accountStatus: 'VALID',
    phone: '138****7744', email: 'guqing@fenglin.demo', joinedAt: '2022-03-07',
    userName: '顾清'
  }),
  employee({
    id: 'E007', employeeNo: 'FL-2022-0119', name: '沈默', departmentId: 'd_fin', department: '财务中心',
    position: '会计', level: 'P4', status: 'ACTIVE', effectiveDate: '2026-01-01',
    baseSalary: 12000, postAllowance: 1500, performancePay: 2000, allowance: 400, overtimePay: 300,
    socialBase: 12000, housingFundBase: 12000, specialAdditional: 1000, otherDeduction: 0,
    bankName: '中国银行', bankAccount: '6217856200088912', accountStatus: 'VALID',
    phone: '137****2233', email: 'shenmo@fenglin.demo', joinedAt: '2022-09-13',
    userName: '沈默'
  }),
  employee({
    id: 'E008', employeeNo: 'FL-2023-0136', name: '许知行', departmentId: 'd_delivery', department: '交付中心',
    position: '实施顾问', level: 'P5', status: 'ACTIVE', effectiveDate: '2026-02-01',
    baseSalary: 14000, postAllowance: 1800, performancePay: 3500, allowance: 600, overtimePay: 500,
    socialBase: 14000, housingFundBase: 14000, specialAdditional: 3000, otherDeduction: 0,
    bankName: '招商银行', bankAccount: '6214835600145521', accountStatus: 'VALID',
    phone: '139****6612', email: 'xuzhixing@fenglin.demo', joinedAt: '2023-01-09',
    userName: '许知行'
  }),
  employee({
    id: 'E009', employeeNo: 'FL-2023-0151', name: '何雨桐', departmentId: 'd_mkt', department: '市场部',
    position: '品牌经理', level: 'P5', status: 'ACTIVE', effectiveDate: '2026-04-01',
    baseSalary: 17000, postAllowance: 2500, performancePay: 4000, allowance: 500, overtimePay: 0,
    socialBase: 17000, housingFundBase: 17000, specialAdditional: 1500, otherDeduction: 0,
    bankName: '中国建设银行', bankAccount: '6217003810097783', accountStatus: 'VALID',
    phone: '136****4455', email: 'heyutong@fenglin.demo', joinedAt: '2023-04-17',
    userName: '何雨桐'
  }),
  employee({
    id: 'E010', employeeNo: 'FL-2024-0168', name: '唐晓', departmentId: 'd_rd', department: '平台研发部',
    position: '测试工程师', level: 'P4', status: 'PROBATION', effectiveDate: '2026-10-08',
    baseSalary: 13000, postAllowance: 1500, performancePay: 2500, allowance: 400, overtimePay: 600,
    socialBase: 13000, housingFundBase: 13000, specialAdditional: 1000, otherDeduction: 0,
    bankName: '中国工商银行', bankAccount: '6222021200241155', accountStatus: 'VALID',
    phone: '135****9988', email: 'tangxiao@fenglin.demo', joinedAt: '2026-10-08',
    userName: '唐晓'
  }),
  employee({
    id: 'E011', employeeNo: 'FL-2024-0175', name: '梁子谦', departmentId: 'd_sales', department: '销售中心',
    position: '销售代表', level: 'P3', status: 'ACTIVE', effectiveDate: '2026-07-01',
    baseSalary: 9000, postAllowance: 1200, performancePay: 8000, allowance: 500, overtimePay: 0,
    socialBase: 10200, housingFundBase: 10200, specialAdditional: 500, otherDeduction: 200,
    bankName: '中国农业银行', bankAccount: '6228480400197702', accountStatus: 'VALID',
    phone: '138****1177', email: 'liangziqian@fenglin.demo', joinedAt: '2024-07-15',
    userName: '梁子谦'
  }),
  employee({
    id: 'E012', employeeNo: 'FL-2025-0190', name: '温言', departmentId: 'd_admin', department: '行政部',
    position: '行政专员', level: 'P3', status: 'ACTIVE', effectiveDate: '2026-03-01',
    baseSalary: 8500, postAllowance: 800, performancePay: 1200, allowance: 400, overtimePay: 0,
    socialBase: 8500, housingFundBase: 8500, specialAdditional: 0, otherDeduction: 0,
    bankName: '中国银行', bankAccount: '6217856200112248', accountStatus: 'VALID',
    phone: '137****8899', email: 'wenyan@fenglin.demo', joinedAt: '2025-02-10',
    userName: '温言'
  })
]

export const SALARY_ITEMS = [
  { id: 'si_base', code: 'BASE', name: '基本工资', type: 'EARNING', taxable: true, formula: '薪资档案固定值', enabled: true, sort: 1, remark: '按劳动合同约定的月固定工资' },
  { id: 'si_post', code: 'POST', name: '岗位津贴', type: 'EARNING', taxable: true, formula: '职级对应标准', enabled: true, sort: 2, remark: '按职级与岗位序列核定' },
  { id: 'si_perf', code: 'PERF', name: '绩效奖金', type: 'EARNING', taxable: true, formula: '绩效系数 × 月度标准', enabled: true, sort: 3, remark: '随月度绩效考核结果浮动' },
  { id: 'si_ot', code: 'OT', name: '加班费', type: 'EARNING', taxable: true, formula: '考勤月结加班时长 × 时薪', enabled: true, sort: 4, remark: '取自考勤月结数据' },
  { id: 'si_allow', code: 'ALLOW', name: '综合补贴', type: 'EARNING', taxable: true, formula: '固定标准', enabled: true, sort: 5, remark: '交通、通讯与餐补合并发放' },
  { id: 'si_social', code: 'SOCIAL', name: '社保个人', type: 'DEDUCTION', taxable: false, formula: '社保基数 × 个人比例 10.5%', enabled: true, sort: 6, remark: '养老 8% / 医疗 2% / 失业 0.5%' },
  { id: 'si_fund', code: 'FUND', name: '公积金个人', type: 'DEDUCTION', taxable: false, formula: '公积金基数 × 12%', enabled: true, sort: 7, remark: '单位同比例 12% 缴存' },
  { id: 'si_tax', code: 'TAX', name: '个人所得税', type: 'DEDUCTION', taxable: false, formula: '累计预扣法自动计算', enabled: true, sort: 8, remark: '专项附加扣除按月累计' },
  { id: 'si_other', code: 'OTHER', name: '其他扣款', type: 'DEDUCTION', taxable: false, formula: '手工登记', enabled: true, sort: 9, remark: '借款归还、迟到扣款等' }
]

export const SOCIAL_CONFIG = {
  region: '杭州市',
  effectiveFrom: '2026-01-01',
  socialBaseMin: 4462,
  socialBaseMax: 24930,
  fundBaseMin: 2490,
  fundBaseMax: 37392,
  fundRatio: 0.12,
  medicalFixed: 3,
  account: '杭州市社会保险管理服务中心',
  rates: [
    { key: 'pension', name: '养老保险', personal: 0.08, company: 0.14 },
    { key: 'medical', name: '医疗保险', personal: 0.02, company: 0.095 },
    { key: 'unemployment', name: '失业保险', personal: 0.005, company: 0.005 },
    { key: 'injury', name: '工伤保险', personal: 0, company: 0.002 },
    { key: 'maternity', name: '生育保险', personal: 0, company: 0.012 },
    { key: 'housingFund', name: '住房公积金', personal: 0.12, company: 0.12 }
  ]
}

export function round2(value) {
  return Math.round((Number(value) + Number.EPSILON) * 100) / 100
}

export function grossOf(emp) {
  return round2(
    Number(emp.baseSalary) + Number(emp.postAllowance) + Number(emp.performancePay) +
    Number(emp.overtimePay) + Number(emp.allowance)
  )
}

export function socialOf(emp) {
  const socialBase = Number(emp.socialBase) || 0
  const fundBase = Number(emp.housingFundBase) || 0
  const socialPersonal = round2(
    socialBase * (
      SOCIAL_RATES.pensionPersonal + SOCIAL_RATES.medicalPersonal + SOCIAL_RATES.unemploymentPersonal
    )
  )
  const fundPersonal = round2(fundBase * SOCIAL_RATES.housingFundPersonal)
  const socialCompany = round2(
    socialBase * (
      SOCIAL_RATES.pensionCompany + SOCIAL_RATES.medicalCompany +
      SOCIAL_RATES.unemploymentCompany + SOCIAL_RATES.injuryCompany + SOCIAL_RATES.maternityCompany
    )
  )
  const fundCompany = round2(fundBase * SOCIAL_RATES.housingFundCompany)
  return { socialPersonal, fundPersonal, socialCompany, fundCompany }
}

export function bracketOf(taxable) {
  return TAX_BRACKETS.find(item => taxable <= item.limit) || TAX_BRACKETS[TAX_BRACKETS.length - 1]
}

/** 累计预扣：返回截至 month 月的累计数与本月应预扣税额 */
export function taxForMonth(emp, month) {
  const gross = grossOf(emp)
  const { socialPersonal, fundPersonal } = socialOf(emp)
  const special = Number(emp.specialAdditional) || 0
  const calc = count => {
    const cumulativeIncome = round2(gross * count)
    const cumulativeDeduction = round2(5000 * count)
    const cumulativeSpecial = round2(special * count)
    const cumulativeSocial = round2((socialPersonal + fundPersonal) * count)
    const taxable = Math.max(0, round2(
      cumulativeIncome - cumulativeDeduction - cumulativeSpecial - cumulativeSocial
    ))
    const bracket = bracketOf(taxable)
    const cumulativeTax = Math.max(0, round2(taxable * bracket.rate - bracket.deduction))
    return { cumulativeIncome, cumulativeDeduction, cumulativeSpecial, cumulativeSocial, taxable, bracket, cumulativeTax }
  }
  const current = calc(month)
  const previous = calc(Math.max(0, month - 1))
  return {
    ...current,
    rate: current.bracket.rate,
    rateLabel: current.bracket.label,
    quickDeduction: current.bracket.deduction,
    currentTax: Math.max(0, round2(current.cumulativeTax - previous.cumulativeTax)),
    paidTax: previous.cumulativeTax,
    month
  }
}

export function payrollRow(emp, period, factor = 1) {
  const scaled = factor === 1
    ? emp
    : { ...emp, performancePay: round2(Number(emp.performancePay) * factor), overtimePay: round2(Number(emp.overtimePay) * factor) }
  const gross = grossOf(scaled)
  const { socialPersonal, fundPersonal } = socialOf(scaled)
  const tax = taxForMonth(scaled, monthOf(period)).currentTax
  const otherDeduction = Number(emp.otherDeduction) || 0
  return {
    id: `pr_${period}_${emp.id}`,
    employeeId: emp.id,
    employeeNo: emp.employeeNo,
    name: emp.name,
    departmentId: emp.departmentId,
    department: emp.department,
    position: emp.position,
    level: emp.level,
    baseSalary: round2(emp.baseSalary),
    postAllowance: round2(emp.postAllowance),
    performancePay: round2(scaled.performancePay),
    overtimePay: round2(scaled.overtimePay),
    allowance: round2(emp.allowance),
    gross,
    socialPersonal,
    fundPersonal,
    tax,
    otherDeduction,
    deductions: round2(socialPersonal + fundPersonal + tax + otherDeduction),
    net: round2(gross - socialPersonal - fundPersonal - tax - otherDeduction),
    bankName: emp.bankName,
    bankAccount: emp.bankAccount,
    accountStatus: emp.accountStatus
  }
}

export function rowsFor(period, factor = 1, employees = EMPLOYEES) {
  return employees.map(emp => payrollRow(emp, period, factor))
}

export function totalsOf(rows) {
  return rows.reduce((acc, row) => ({
    headcount: acc.headcount + 1,
    gross: round2(acc.gross + Number(row.gross)),
    net: round2(acc.net + Number(row.net)),
    tax: round2(acc.tax + Number(row.tax)),
    socialPersonal: round2(acc.socialPersonal + Number(row.socialPersonal)),
    fundPersonal: round2(acc.fundPersonal + Number(row.fundPersonal)),
    otherDeduction: round2(acc.otherDeduction + Number(row.otherDeduction))
  }), {
    headcount: 0, gross: 0, net: 0, tax: 0, socialPersonal: 0, fundPersonal: 0, otherDeduction: 0
  })
}

function buildRun(period, status, rows, extra = {}) {
  const totals = totalsOf(rows)
  return {
    id: `run_${period.replace('-', '_')}`,
    period,
    status,
    headcount: totals.headcount,
    gross: totals.gross,
    net: totals.net,
    tax: totals.tax,
    socialPersonal: totals.socialPersonal,
    fundPersonal: totals.fundPersonal,
    operator: '林知夏',
    approver: '',
    comment: '',
    createdAt: `${period}-02T09:10:00`,
    calculatedAt: status === 'DRAFT' ? '' : `${period}-05T16:20:00`,
    approvedAt: ['APPROVED', 'LOCKED'].includes(status) ? `${period}-08T10:05:00` : '',
    lockedAt: status === 'LOCKED' ? `${period}-09T14:30:00` : '',
    ...extra
  }
}

const rows202612 = rowsFor('2026-12', 1)
const rows202611 = rowsFor('2026-11', 0.96)
const rows202610 = rowsFor('2026-10', 0.94)

export const PAYROLL_RUNS = [
  buildRun('2026-12', 'DRAFT', rows202612, {
    operator: '林知夏', calculatedAt: '2026-12-05T16:20:00'
  }),
  buildRun('2026-11', 'LOCKED', rows202611, {
    operator: '林知夏', approver: '周敏', comment: '11 月薪酬批次已审批并锁定，银行代发完成。'
  }),
  buildRun('2026-10', 'LOCKED', rows202610, {
    operator: '林知夏', approver: '周敏', comment: '10 月薪酬批次已锁定。'
  })
]

export const PAYROLL_PERIODS = [
  { period: '2026-12', label: '2026年12月', status: 'OPEN', payDate: '2026-12-25', attendanceClosed: true },
  { period: '2026-11', label: '2026年11月', status: 'LOCKED', payDate: '2026-11-25', attendanceClosed: true },
  { period: '2026-10', label: '2026年10月', status: 'LOCKED', payDate: '2026-10-25', attendanceClosed: true },
  { period: '2026-09', label: '2026年09月', status: 'LOCKED', payDate: '2026-09-25', attendanceClosed: true }
]

export const CHECKS = [
  { key: 'headcount', label: '人员范围', detail: '12 名计薪员工，2 名试用期员工按 80% 绩效标准', status: 'ok' },
  { key: 'attendance', label: '考勤月结', detail: '2026-12 考勤已月结，加班与请假数据已同步', status: 'ok' },
  { key: 'bank', label: '银行卡信息', detail: '12 张工资卡有效，账号与户名一致', status: 'ok' },
  { key: 'profile', label: '薪资档案', detail: '12 人薪资档案生效，唐晓本月转正调薪待确认', status: 'warn' },
  { key: 'tax', label: '专项附加扣除', detail: '温言未确认专项附加扣除，按 0 元预扣', status: 'warn' },
  { key: 'social', label: '社保基数', detail: '梁子谦社保基数低于下限，已按 4,462 元自动托底', status: 'warn' }
]

export const TREND = [
  { period: '2026-07', gross: 286400, net: 229800 },
  { period: '2026-08', gross: 291200, net: 233500 },
  { period: '2026-09', gross: 302800, net: 242600 },
  { period: '2026-10', gross: 309500, net: 247800 },
  { period: '2026-11', gross: 318600, net: 254900 }
]

export const BANK_BATCHES = [
  {
    id: 'bb_2026_11', period: '2026-11', bank: '招商银行', accountCount: 12,
    totalAmount: totalsOf(rows202611).net, status: 'GENERATED', fileName: '代发工资-2026-11.csv',
    createdAt: '2026-11-09T14:30:00', operator: '林知夏'
  },
  {
    id: 'bb_2026_10', period: '2026-10', bank: '招商银行', accountCount: 12,
    totalAmount: totalsOf(rows202610).net, status: 'GENERATED', fileName: '代发工资-2026-10.csv',
    createdAt: '2026-10-09T15:10:00', operator: '林知夏'
  }
]

export function payslipOf(emp, period, runStatus) {
  const row = payrollRow(emp, period, period === '2026-12' ? 1 : period === '2026-11' ? 0.96 : 0.94)
  const tax = taxForMonth(emp, monthOf(period))
  return {
    id: `ps_${period}_${emp.id}`,
    period,
    employeeId: emp.id,
    employeeNo: emp.employeeNo,
    employeeName: emp.name,
    department: emp.department,
    position: emp.position,
    status: 'ISSUED',
    sentAt: `${period}-09T09:00:00`,
    viewedAt: runStatus === 'LOCKED' ? `${period}-09T10:22:00` : '',
    gross: row.gross,
    net: row.net,
    tax: row.tax,
    socialPersonal: row.socialPersonal,
    fundPersonal: row.fundPersonal,
    otherDeduction: row.otherDeduction,
    bankName: emp.bankName,
    bankAccount: emp.bankAccount,
    earnings: [
      { name: '基本工资', amount: row.baseSalary },
      { name: '岗位津贴', amount: row.postAllowance },
      { name: '绩效奖金', amount: row.performancePay },
      { name: '加班费', amount: row.overtimePay },
      { name: '综合补贴', amount: row.allowance }
    ],
    deductions: [
      { name: '养老保险（个人）', amount: round2(emp.socialBase * SOCIAL_RATES.pensionPersonal) },
      { name: '医疗保险（个人）', amount: round2(emp.socialBase * SOCIAL_RATES.medicalPersonal) },
      { name: '失业保险（个人）', amount: round2(emp.socialBase * SOCIAL_RATES.unemploymentPersonal) },
      { name: '住房公积金（个人）', amount: row.fundPersonal },
      { name: '个人所得税', amount: row.tax },
      { name: '其他扣款', amount: row.otherDeduction }
    ],
    specialAdditional: tax.cumulativeSpecial,
    cumulativeTaxable: tax.taxable,
    rateLabel: tax.rateLabel
  }
}

export function payslipsFor(period, runStatus = 'DRAFT', employees = EMPLOYEES) {
  return employees.map(emp => payslipOf(emp, period, runStatus))
}

export function taxItemsFor(period, employees = EMPLOYEES) {
  const month = monthOf(period) || 12
  return employees.map(emp => {
    const tax = taxForMonth(emp, month)
    return {
      employeeId: emp.id,
      employeeNo: emp.employeeNo,
      name: emp.name,
      department: emp.department,
      cumulativeIncome: tax.cumulativeIncome,
      cumulativeDeduction: tax.cumulativeDeduction,
      cumulativeSpecial: tax.cumulativeSpecial,
      cumulativeSocial: tax.cumulativeSocial,
      taxable: tax.taxable,
      rate: tax.rate,
      rateLabel: tax.rateLabel,
      quickDeduction: tax.quickDeduction,
      cumulativeTax: tax.cumulativeTax,
      paidTax: tax.paidTax,
      currentTax: tax.currentTax,
      month
    }
  })
}

export function taxMonthlyOf(emp, period) {
  const month = monthOf(period) || 12
  const list = []
  for (let index = Math.max(1, month - 5); index <= month; index += 1) {
    const tax = taxForMonth(emp, index)
    list.push({
      month: index,
      label: `${index}月`,
      income: tax.cumulativeIncome,
      taxable: tax.taxable,
      rateLabel: tax.rateLabel,
      cumulativeTax: tax.cumulativeTax,
      currentTax: tax.currentTax
    })
  }
  return list
}

export function createPayrollRun(period, employees = EMPLOYEES) {
  const rows = period === '2026-12' ? rowsFor(period, 1, employees) : rowsFor(period, 0.95, employees)
  const run = buildRun(period, 'DRAFT', rows)
  run.calculatedAt = ''
  return run
}

export const DEFAULT_PAYROLL_RUNS = PAYROLL_RUNS

export function buildDashboard(rows, run, period, employees = EMPLOYEES) {
  const totals = totalsOf(rows)
  const socialCompany = employees.reduce((sum, emp) => {
    const social = socialOf(emp)
    return sum + social.socialCompany + social.fundCompany
  }, 0)
  const byDepartment = DEPARTMENTS.map(dept => {
    const group = rows.filter(row => row.departmentId === dept.id)
    const gross = group.reduce((sum, row) => sum + Number(row.gross), 0)
    return {
      departmentId: dept.id,
      name: dept.name,
      headcount: group.length,
      gross: round2(gross),
      net: round2(group.reduce((sum, row) => sum + Number(row.net), 0)),
      ratio: totals.gross ? round2(gross / totals.gross) : 0
    }
  }).filter(item => item.headcount)
  const checks = CHECKS.map(item => ({ ...item }))
  const warningCount = checks.filter(item => item.status !== 'ok').length
  return {
    period,
    runStatus: run?.status || 'DRAFT',
    totals: {
      ...totals,
      socialCompany: round2(socialCompany),
      socialTotal: round2(totals.socialPersonal + totals.fundPersonal + socialCompany),
      avgGross: totals.headcount ? round2(totals.gross / totals.headcount) : 0,
      warningCount
    },
    byDepartment,
    trend: TREND,
    checks,
    todos: [
      { id: 'td_1', title: '唐晓转正调薪待确认', detail: '预计基本工资 13,000 → 15,000 元，影响本月及累计个税', tone: 'warn', tab: 'profiles' },
      { id: 'td_2', title: '温言专项附加扣除待员工确认', detail: '未确认前按 0 元预扣，可在锁定前补录', tone: 'warn', tab: 'tax' },
      { id: 'td_3', title: '2026-12 薪酬批次待审批', detail: '试算已完成，应发与实发差异已核对', tone: 'info', tab: 'wizard' }
    ],
    bank: {
      accountCount: employees.filter(emp => emp.accountStatus === 'VALID').length,
      invalidCount: employees.filter(emp => emp.accountStatus !== 'VALID').length,
      bankName: '招商银行（主代发行）'
    }
  }
}

