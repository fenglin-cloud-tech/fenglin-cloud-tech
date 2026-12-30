// 丰麟云项目域 · 微应用常量：权限点、导航、状态字典与演示视角
// 权限点与 /api/pm/** 鉴权口径一致，前端仅做入口隐藏与按钮禁用，最终以后端判定为准

export const PM_PERMISSIONS = {
  PROJECT_READ: 'pm:project:read',
  PROJECT_WRITE: 'pm:project:write',
  PROJECT_APPROVE: 'pm:project:approve',
  PROJECT_BASELINE: 'pm:project:baseline',
  TASK_READ: 'pm:task:read',
  TASK_WRITE: 'pm:task:write',
  TIMESHEET_READ: 'pm:timesheet:read',
  TIMESHEET_WRITE: 'pm:timesheet:write',
  TIMESHEET_APPROVE: 'pm:timesheet:approve',
  COST_READ: 'pm:cost:read',
  COST_WRITE: 'pm:cost:write',
  REVENUE_READ: 'pm:revenue:read',
  REVENUE_WRITE: 'pm:revenue:write'
}

export const PERMISSION_LABELS = {
  'pm:project:read': '查看项目台账、章程、计划与基线',
  'pm:project:write': '新建/编辑项目、维护章程与预算',
  'pm:project:approve': '项目立项审批与变更审批',
  'pm:project:baseline': '冻结与维护项目基线',
  'pm:task:read': '查看 WBS、任务、里程碑与问题风险',
  'pm:task:write': '维护任务、进度、问题与风险',
  'pm:timesheet:read': '查看工时与周视图',
  'pm:timesheet:write': '填报工时',
  'pm:timesheet:approve': '工时审批',
  'pm:cost:read': '查看成本归集与项目损益',
  'pm:cost:write': '登记人工、费用与采购成本',
  'pm:revenue:read': '查看收入确认与开票计划',
  'pm:revenue:write': '确认收入与开票收款'
}

// 顶层页签即工作台三个入口：立项与计划 / 执行与工时 / 成本与收入
export const MODULES = [
  {
    key: 'project',
    label: '立项与计划',
    icon: '立',
    permission: PM_PERMISSIONS.PROJECT_READ,
    kicker: 'INITIATION & PLANNING',
    desc: '项目台账与立项审批、项目章程、WBS 与任务树、里程碑与依赖、甘特计划、基线与资源预算。',
    tabs: [
      { key: 'list', label: '项目台账', permission: PM_PERMISSIONS.PROJECT_READ },
      { key: 'charter', label: '项目章程', permission: PM_PERMISSIONS.PROJECT_READ },
      { key: 'wbs', label: 'WBS 与任务树', permission: PM_PERMISSIONS.TASK_READ },
      { key: 'schedule', label: '里程碑与甘特', permission: PM_PERMISSIONS.TASK_READ },
      { key: 'baseline', label: '基线与资源预算', permission: PM_PERMISSIONS.PROJECT_READ }
    ]
  },
  {
    key: 'execution',
    label: '执行与工时',
    icon: '执',
    permission: PM_PERMISSIONS.TASK_READ,
    kicker: 'EXECUTION & TIMESHEET',
    desc: '任务看板与进度推进、工时填报与周视图审批、问题与风险台账、变更请求与影响评估。',
    tabs: [
      { key: 'board', label: '任务看板', permission: PM_PERMISSIONS.TASK_READ },
      { key: 'timesheet', label: '工时填报与审批', permission: PM_PERMISSIONS.TIMESHEET_READ },
      { key: 'issues', label: '问题与风险', permission: PM_PERMISSIONS.TASK_READ },
      { key: 'changes', label: '变更请求', permission: PM_PERMISSIONS.PROJECT_READ }
    ]
  },
  {
    key: 'finance',
    label: '成本与收入',
    icon: '成',
    permission: PM_PERMISSIONS.COST_READ,
    kicker: 'COST & REVENUE',
    desc: '人工 / 费用 / 采购成本归集、里程碑与完工百分比收入确认、开票计划、项目损益与毛利率。',
    tabs: [
      { key: 'cost', label: '成本归集', permission: PM_PERMISSIONS.COST_READ },
      { key: 'revenue', label: '收入确认', permission: PM_PERMISSIONS.REVENUE_READ },
      { key: 'billing', label: '开票计划', permission: PM_PERMISSIONS.REVENUE_READ },
      { key: 'profit', label: '项目损益', permission: PM_PERMISSIONS.COST_READ }
    ]
  },
  {
    key: 'construction',
    label: '施工计量',
    icon: '计',
    permission: PM_PERMISSIONS.PROJECT_READ,
    kicker: 'PM-V01 · CONSTRUCTION MEASUREMENT',
    desc: 'WBS 与形象进度填报审批、工程量清单与变更签证、月度计量与产值确认、分包计量与结算。',
    tabs: [
      { key: 'wbs', label: 'WBS 与形象进度', permission: PM_PERMISSIONS.TASK_READ },
      { key: 'boq', label: 'BOQ 与变更签证', permission: PM_PERMISSIONS.PROJECT_READ },
      { key: 'measure', label: '月度计量与产值', permission: PM_PERMISSIONS.REVENUE_READ },
      { key: 'subcontract', label: '分包计量与结算', permission: PM_PERMISSIONS.COST_READ }
    ]
  }
]

export const MODULE_MAP = MODULES.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const PROJECT_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING_APPROVAL', label: '待立项审批', tone: 'warn' },
  { value: 'APPROVED', label: '已立项', tone: 'info' },
  { value: 'ACTIVE', label: '执行中', tone: 'ok' },
  { value: 'ON_HOLD', label: '已挂起', tone: 'danger' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CLOSED', label: '已结项', tone: 'gray' }
]

export const PROJECT_TYPES = [
  { value: 'IMPLEMENTATION', label: '实施交付' },
  { value: 'RND', label: '研发项目' },
  { value: 'OPS', label: '运维服务' },
  { value: 'INTERNAL', label: '内部建设' },
  { value: 'CONSULTING', label: '咨询规划' }
]

export const PRIORITIES = [
  { value: 'HIGH', label: '高', tone: 'danger' },
  { value: 'MEDIUM', label: '中', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const HEALTHS = [
  { value: 'GREEN', label: '健康', tone: 'ok' },
  { value: 'YELLOW', label: '关注', tone: 'warn' },
  { value: 'RED', label: '风险', tone: 'danger' }
]

export const DEPARTMENTS = ['交付中心', '产品研发中心', '行业解决方案部', '运维服务部', '企业服务部']

export const PROJECT_MANAGERS = ['林清', '周牧', '陈嘉禾', '赵一诺', '孙域', '许诺']

export const TASK_STATUSES = [
  { value: 'TODO', label: '待开始', tone: 'gray' },
  { value: 'DOING', label: '进行中', tone: 'info' },
  { value: 'REVIEW', label: '待验收', tone: 'warn' },
  { value: 'DONE', label: '已完成', tone: 'ok' }
]

export const TASK_STATUS_FLOW = ['TODO', 'DOING', 'REVIEW', 'DONE']

export const MILESTONE_STATUSES = [
  { value: 'PENDING', label: '未开始', tone: 'gray' },
  { value: 'IN_PROGRESS', label: '进行中', tone: 'info' },
  { value: 'DONE', label: '已达成', tone: 'ok' },
  { value: 'DELAYED', label: '已延期', tone: 'danger' }
]

export const BASELINE_STATUSES = [
  { value: 'CURRENT', label: '当前基线', tone: 'ok' },
  { value: 'HISTORY', label: '历史基线', tone: 'gray' }
]

export const TIMESHEET_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'SUBMITTED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已审批', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const WORK_TYPES = [
  { value: 'NORMAL', label: '正常工作' },
  { value: 'OVERTIME', label: '加班' },
  { value: 'TRAVEL', label: '出差现场' }
]

export const ISSUE_TYPES = [
  { value: 'ISSUE', label: '问题', tone: 'danger' },
  { value: 'RISK', label: '风险', tone: 'warn' }
]

export const ISSUE_LEVELS = [
  { value: 'HIGH', label: '高', tone: 'danger' },
  { value: 'MEDIUM', label: '中', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const ISSUE_STATUSES = [
  { value: 'OPEN', label: '待处理', tone: 'danger' },
  { value: 'TRACKING', label: '跟踪中', tone: 'warn' },
  { value: 'RESOLVED', label: '已解决', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const CHANGE_STATUSES = [
  { value: 'PENDING', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const COST_TYPES = [
  { value: 'LABOR', label: '人工成本', tone: 'info' },
  { value: 'EXPENSE', label: '费用成本', tone: 'copper' },
  { value: 'PROCUREMENT', label: '采购成本', tone: 'warn' }
]

export const COST_STATUSES = [
  { value: 'CONFIRMED', label: '已确认', tone: 'ok' },
  { value: 'PENDING', label: '待确认', tone: 'warn' }
]

export const REVENUE_METHODS = [
  { value: 'MILESTONE', label: '里程碑确认', tone: 'info' },
  { value: 'PERCENTAGE', label: '完工百分比', tone: 'copper' }
]

export const REVENUE_STATUSES = [
  { value: 'RECOGNIZED', label: '已确认收入', tone: 'ok' },
  { value: 'PENDING', label: '待确认', tone: 'warn' }
]

export const BILLING_STATUSES = [
  { value: 'PLANNED', label: '计划开票', tone: 'gray' },
  { value: 'INVOICED', label: '已开票', tone: 'info' },
  { value: 'RECEIVED', label: '已收款', tone: 'ok' },
  { value: 'OVERDUE', label: '逾期未收', tone: 'danger' }
]

export const EXPENSE_CATEGORIES = ['差旅费', '会议费', '培训费', '外包服务', '办公费']
export const PROCUREMENT_CATEGORIES = ['服务器硬件', '第三方许可', '云资源', '实施外采', '测试设备']

// ---------- 施工进度计量
export const BOQ_STATUSES = [
  { value: 'ACTIVE', label: '计量中', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const PROGRESS_REPORT_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'SUBMITTED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已审批', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const VISUAL_PROGRESS_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'CONFIRMED', label: '已确认', tone: 'ok' }
]

export const CHANGE_ORDER_TYPES = [
  { value: 'CHANGE', label: '设计变更' },
  { value: 'VISA', label: '现场签证' }
]

export const CHANGE_ORDER_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'SUBMITTED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const MEASUREMENT_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'SUBMITTED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const SUBCONTRACT_STATUSES = [
  { value: 'ACTIVE', label: '履约中', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const CONFIRM_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'CONFIRMED', label: '已确认', tone: 'ok' }
]

export function metaOf(list, value) {
  return list.find(item => item.value === value) || { label: value || '—', tone: 'gray' }
}

// 演示视角：仅 mock 模式下可切换，真实模式完全由登录态权限点决定
export const PERSONAS = [
  {
    key: 'director',
    label: '项目总监',
    description: '项目、任务、工时、成本与收入全量权限，可审批立项、变更与工时',
    permissions: Object.values(PM_PERMISSIONS)
  },
  {
    key: 'manager',
    label: '项目经理',
    description: '维护项目计划与任务、审批工时、查看成本与收入；成本与收入登记由财务办理',
    permissions: [
      PM_PERMISSIONS.PROJECT_READ,
      PM_PERMISSIONS.PROJECT_WRITE,
      PM_PERMISSIONS.PROJECT_APPROVE,
      PM_PERMISSIONS.PROJECT_BASELINE,
      PM_PERMISSIONS.TASK_READ,
      PM_PERMISSIONS.TASK_WRITE,
      PM_PERMISSIONS.TIMESHEET_READ,
      PM_PERMISSIONS.TIMESHEET_WRITE,
      PM_PERMISSIONS.TIMESHEET_APPROVE,
      PM_PERMISSIONS.COST_READ,
      PM_PERMISSIONS.REVENUE_READ
    ]
  },
  {
    key: 'engineer',
    label: '项目成员',
    description: '查看项目与计划、推进本人任务、填报工时；无立项审批、成本与收入权限',
    permissions: [
      PM_PERMISSIONS.PROJECT_READ,
      PM_PERMISSIONS.TASK_READ,
      PM_PERMISSIONS.TASK_WRITE,
      PM_PERMISSIONS.TIMESHEET_READ,
      PM_PERMISSIONS.TIMESHEET_WRITE
    ]
  },
  {
    key: 'finance',
    label: '财务 BP',
    description: '查看项目与工时，登记成本、确认收入与开票；无项目编辑与工时审批权限',
    permissions: [
      PM_PERMISSIONS.PROJECT_READ,
      PM_PERMISSIONS.TASK_READ,
      PM_PERMISSIONS.TIMESHEET_READ,
      PM_PERMISSIONS.COST_READ,
      PM_PERMISSIONS.COST_WRITE,
      PM_PERMISSIONS.REVENUE_READ,
      PM_PERMISSIONS.REVENUE_WRITE
    ]
  },
  {
    key: 'viewer',
    label: '只读查看',
    description: '仅可浏览项目、计划、工时、成本与收入，全部写操作隐藏或禁用',
    permissions: [
      PM_PERMISSIONS.PROJECT_READ,
      PM_PERMISSIONS.TASK_READ,
      PM_PERMISSIONS.TIMESHEET_READ,
      PM_PERMISSIONS.COST_READ,
      PM_PERMISSIONS.REVENUE_READ
    ]
  }
]

export const DEFAULT_PAGE_SIZE = 10
export const PAGE_SIZES = [10, 20, 50]
