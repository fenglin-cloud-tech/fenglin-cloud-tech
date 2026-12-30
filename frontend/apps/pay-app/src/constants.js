// 丰麟云人力·薪酬与个税：权限点、导航、状态与演示视角
// 权限点与 /api/pay/** 的鉴权口径一致，前端仅做入口隐藏与按钮禁用

export const PAY_PERMISSIONS = {
  READ: 'pay:read',
  SALARY_WRITE: 'pay:salary:write',
  PAYROLL_RUN: 'pay:payroll:run',
  PAYROLL_APPROVE: 'pay:payroll:approve',
  PAYSLIP_READ: 'pay:payslip:read',
  TAX_READ: 'pay:tax:read'
}

export const ALL_PAY_PERMISSIONS = Object.values(PAY_PERMISSIONS)

export const NAV_GROUPS = [
  {
    key: 'payroll',
    label: '薪酬核算',
    tabs: [
      { key: 'dashboard', label: '薪酬看板', icon: '薪', permission: PAY_PERMISSIONS.READ },
      { key: 'payroll', label: '工资表', icon: '表', permission: PAY_PERMISSIONS.READ },
      { key: 'wizard', label: '算薪向导', icon: '算', permission: PAY_PERMISSIONS.PAYROLL_RUN },
      { key: 'bank', label: '银行代发', icon: '行', permission: PAY_PERMISSIONS.READ }
    ]
  },
  {
    key: 'master',
    label: '薪酬档案',
    tabs: [
      { key: 'profiles', label: '员工薪资档案', icon: '档', permission: PAY_PERMISSIONS.READ },
      { key: 'config', label: '薪资项目与社保', icon: '配', permission: PAY_PERMISSIONS.READ }
    ]
  },
  {
    key: 'tax',
    label: '个税与工资条',
    tabs: [
      { key: 'tax', label: '个税明细', icon: '税', permission: PAY_PERMISSIONS.TAX_READ },
      { key: 'payslips', label: '工资条', icon: '条', permission: PAY_PERMISSIONS.PAYSLIP_READ }
    ]
  }
]

export const TABS = NAV_GROUPS.flatMap(group => group.tabs)
export const TAB_MAP = TABS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

// 与 pay.yaml PayrollStatus 一致：DRAFT → PENDING_APPROVAL → APPROVED → LOCKED
export const PAYROLL_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING_APPROVAL', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '审批通过', tone: 'ok' },
  { value: 'LOCKED', label: '已锁定', tone: 'gray' }
]

export const PAYROLL_STATUS_MAP = PAYROLL_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 与后端状态机对齐：创建批次 → 试算 → 提交审批 → 审批 → 锁定归档，数据校验以提示项呈现不占用状态
export const WIZARD_STEPS = [
  { key: 'period', label: '选择期间', description: '确定计薪期间与发薪批次' },
  { key: 'calculate', label: '薪酬试算', description: '按薪资档案与社保规则逐人试算，并输出数据校验提示' },
  { key: 'submit', label: '提交审批', description: '汇总差异后提交薪酬负责人审批' },
  { key: 'approve', label: '审批', description: '薪酬负责人审批通过或驳回退回草稿' },
  { key: 'lock', label: '锁定归档', description: '锁定期间并发放工资条、生成银行代发文件' }
]

// 与 pay.yaml ActiveStatus 一致（薪资档案生效状态）
export const EMPLOYEE_STATUSES = [
  { value: 'ACTIVE', label: '生效', tone: 'ok' },
  { value: 'DISABLED', label: '停用', tone: 'gray' }
]

export const EMPLOYEE_STATUS_MAP = EMPLOYEE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const SALARY_ITEM_TYPES = [
  { value: 'EARNING', label: '收入项', tone: 'ok' },
  { value: 'DEDUCTION', label: '扣款项', tone: 'danger' }
]

export const SALARY_ITEM_TYPE_LABELS = SALARY_ITEM_TYPES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

// 与 pay.yaml SalaryItem.category 一致
export const SALARY_ITEM_CATEGORIES = [
  { value: 'BASIC', label: '基本工资' },
  { value: 'ALLOWANCE', label: '津贴' },
  { value: 'BONUS', label: '奖金' },
  { value: 'OVERTIME', label: '加班费' },
  { value: 'ATTENDANCE', label: '考勤扣减' },
  { value: 'OTHER', label: '其他' }
]

export const SALARY_ITEM_CATEGORY_LABELS = SALARY_ITEM_CATEGORIES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const PAYSLIP_STATUSES = [
  { value: 'ISSUED', label: '已发放', tone: 'ok' }
]

export const PAYSLIP_STATUS_MAP = PAYSLIP_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 银行代发文件由后端按批次幂等生成，pay.yaml 仅定义 GENERATED
export const BANK_BATCH_STATUSES = [
  { value: 'GENERATED', label: '已生成', tone: 'copper' }
]

export const BANK_BATCH_STATUS_MAP = BANK_BATCH_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const BANKS = [
  { value: 'CMB', label: '招商银行' },
  { value: 'ICBC', label: '中国工商银行' },
  { value: 'CCB', label: '中国建设银行' },
  { value: 'ABC', label: '中国农业银行' },
  { value: 'BOC', label: '中国银行' }
]

export const BANK_LABELS = BANKS.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const TAX_BRACKETS = [
  { limit: 36000, rate: 0.03, deduction: 0, label: '3%' },
  { limit: 144000, rate: 0.1, deduction: 2520, label: '10%' },
  { limit: 300000, rate: 0.2, deduction: 16920, label: '20%' },
  { limit: 420000, rate: 0.25, deduction: 31920, label: '25%' },
  { limit: 660000, rate: 0.3, deduction: 52920, label: '30%' },
  { limit: 960000, rate: 0.35, deduction: 85920, label: '35%' },
  { limit: Infinity, rate: 0.45, deduction: 181920, label: '45%' }
]

// 演示视角：仅 mock 模式下可切换，真实模式完全由登录态权限点决定
export const PERSONAS = [
  {
    key: 'admin',
    label: '薪酬专员',
    description: '薪资档案、算薪、工资表、个税与银行代发全量权限',
    permissions: ALL_PAY_PERMISSIONS
  },
  {
    key: 'manager',
    label: '薪酬经理',
    description: '审批与锁定薪资批次，查看工资表、个税与工资条',
    permissions: [
      PAY_PERMISSIONS.READ,
      PAY_PERMISSIONS.PAYROLL_RUN,
      PAY_PERMISSIONS.PAYROLL_APPROVE,
      PAY_PERMISSIONS.PAYSLIP_READ,
      PAY_PERMISSIONS.TAX_READ
    ]
  },
  {
    key: 'hr',
    label: '人事专员',
    description: '维护员工薪资档案与薪资项目，查看工资条与个税',
    permissions: [
      PAY_PERMISSIONS.READ,
      PAY_PERMISSIONS.SALARY_WRITE,
      PAY_PERMISSIONS.PAYSLIP_READ,
      PAY_PERMISSIONS.TAX_READ
    ]
  },
  {
    key: 'employee',
    label: '员工自助',
    description: '仅可查看与导出本人工资条',
    permissions: [PAY_PERMISSIONS.PAYSLIP_READ]
  }
]

export const PERSONA_MAP = PERSONAS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const DEFAULT_PERIOD = '2026-12'
export const DEFAULT_PAGE_SIZE = 10

export const DEPARTMENTS = [
  { id: 'd_rd', name: '平台研发部' },
  { id: 'd_fin', name: '财务中心' },
  { id: 'd_hr', name: '人力资源部' },
  { id: 'd_sales', name: '销售中心' },
  { id: 'd_delivery', name: '交付中心' },
  { id: 'd_mkt', name: '市场部' },
  { id: 'd_admin', name: '行政部' }
]
