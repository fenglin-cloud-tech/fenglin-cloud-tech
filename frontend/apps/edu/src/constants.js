// 丰麟云教育 · 招生 / 学籍 / 教务 / 收费
// 权限码、导航、状态字典均与 docs/vertical-prd/contracts/education.openapi.yaml 对齐；
// 前端只做入口隐藏、按钮禁用与状态解释，最终以服务端鉴权为准。

export const EDU_PERMISSIONS = {
  ADMISSION_READ: 'edu:admission:read',
  ADMISSION_WRITE: 'edu:admission:write',
  ADMISSION_OFFER: 'edu:admission:offer',
  ADMISSION_CONFIRM: 'edu:admission:confirm',
  STUDENT_READ: 'edu:student:read',
  STUDENT_WRITE: 'edu:student:write',
  STUDENT_STATUS: 'edu:student:status',
  ACADEMIC_READ: 'edu:academic:read',
  ACADEMIC_WRITE: 'edu:academic:write',
  ACADEMIC_SCHEDULE: 'edu:academic:schedule',
  ACADEMIC_EXAM: 'edu:academic:exam',
  FIN_READ: 'fin:education:read',
  FIN_WRITE: 'fin:education:write',
  FIN_BILL: 'fin:education:bill',
  FIN_REFUND: 'fin:education:refund',
  // 退费审批独立权限点：与资金操作（确认退回/重试/红冲）分离，命名遵循 edu:*refund* 前缀
  EDU_REFUND_APPROVE: 'edu:tuition:refund:approve'
}

const P = EDU_PERMISSIONS

export const NAV_GROUPS = [
  {
    key: 'admission',
    label: '招生录取',
    seal: '壹',
    caption: 'ADMISSION',
    tabs: [
      { key: 'admission-funnel', label: '招生漏斗', rv: 'funnel', permission: P.ADMISSION_READ },
      { key: 'admission-plans', label: '招生计划', rv: 'plans', permission: P.ADMISSION_READ },
      { key: 'admission-applications', label: '报名与审核', rv: 'applications', permission: P.ADMISSION_READ },
      { key: 'admission-exams', label: '考试与面试', rv: 'exams', permission: P.ADMISSION_READ },
      { key: 'admission-offers', label: '录取与确认', rv: 'offers', permission: P.ADMISSION_READ },
      { key: 'admission-enrollments', label: '报到注册', rv: 'enrollment', permission: P.ADMISSION_READ }
    ]
  },
  {
    key: 'student',
    label: '学籍异动',
    seal: '贰',
    caption: 'REGISTRAR',
    tabs: [
      { key: 'student-roster', label: '学籍花名册', rv: 'roster', permission: P.STUDENT_READ },
      { key: 'student-changes', label: '异动办理', rv: 'changes', permission: P.STUDENT_READ },
      { key: 'student-register', label: '学期注册', rv: 'register', permission: P.STUDENT_STATUS },
      { key: 'student-stats', label: '学籍统计', rv: 'stats', permission: P.STUDENT_READ }
    ]
  },
  {
    key: 'academic',
    label: '教务考务',
    seal: '叁',
    caption: 'ACADEMIC',
    tabs: [
      { key: 'academic-courses', label: '课程库', rv: 'courses', permission: P.ACADEMIC_READ },
      { key: 'academic-plans', label: '教学计划', rv: 'plans', permission: P.ACADEMIC_READ },
      { key: 'academic-classes', label: '班级与名单', rv: 'classes', permission: P.ACADEMIC_READ },
      { key: 'academic-schedule', label: '排课与课表', rv: 'schedule', permission: P.ACADEMIC_READ },
      { key: 'academic-exams', label: '考试安排', rv: 'exams', permission: P.ACADEMIC_READ }
    ]
  },
  {
    key: 'finance',
    label: '收费退费',
    seal: '肆',
    caption: 'TUITION',
    tabs: [
      { key: 'finance-fee-items', label: '收费项目', rv: 'fee-items', permission: P.FIN_READ },
      { key: 'finance-bills', label: '账单管理', rv: 'bills', permission: P.FIN_READ },
      { key: 'finance-bill-batch', label: '学期出账', rv: 'bill-batch', permission: P.FIN_BILL },
      { key: 'finance-payment', label: '收费台', rv: 'payment', permission: P.FIN_READ },
      { key: 'finance-deduct', label: '批量扣款', rv: 'deduct', permission: P.FIN_BILL },
      { key: 'finance-reductions', label: '减免奖助', rv: 'reductions', permission: P.FIN_READ },
      { key: 'finance-refunds', label: '退费与审批', rv: 'refunds', permission: P.FIN_READ },
      { key: 'finance-arrears', label: '欠费催缴', rv: 'arrears', permission: P.FIN_READ },
      { key: 'finance-invoices', label: '票据中心', rv: 'invoices', permission: P.FIN_READ }
    ]
  }
]

export const TABS = NAV_GROUPS.flatMap(group =>
  group.tabs.map(tab => ({ ...tab, group: group.key, groupLabel: group.label }))
)

export const TAB_MAP = Object.fromEntries(TABS.map(tab => [tab.key, tab]))

export const PERSONAS = [
  {
    key: 'admin',
    label: '教务信息中心（全量）',
    description: '租户管理员，可见全部校区与全部业务',
    permissions: Object.values(P)
  },
  {
    key: 'admission',
    label: '招生专员',
    description: '招生计划、报名审核、录取与报到；学籍与收费只读',
    permissions: [
      P.ADMISSION_READ, P.ADMISSION_WRITE, P.ADMISSION_OFFER, P.ADMISSION_CONFIRM,
      P.STUDENT_READ, P.ACADEMIC_READ, P.FIN_READ
    ]
  },
  {
    key: 'registrar',
    label: '学籍管理员',
    description: '学籍建档、异动审批、学期注册与毕业审核',
    permissions: [
      P.STUDENT_READ, P.STUDENT_WRITE, P.STUDENT_STATUS,
      P.ADMISSION_READ, P.ADMISSION_CONFIRM, P.ACADEMIC_READ, P.FIN_READ
    ]
  },
  {
    key: 'academic',
    label: '教务管理员',
    description: '课程、教学计划、班级、排课与考务',
    permissions: [
      P.ACADEMIC_READ, P.ACADEMIC_WRITE, P.ACADEMIC_SCHEDULE, P.ACADEMIC_EXAM,
      P.STUDENT_READ, P.ADMISSION_READ, P.FIN_READ
    ]
  },
  {
    key: 'finance',
    label: '收费主管',
    description: '收费项目、出账、收费、减免、退费审批与票据',
    permissions: [
      P.FIN_READ, P.FIN_WRITE, P.FIN_BILL, P.FIN_REFUND,
      P.STUDENT_READ, P.ADMISSION_READ, P.ACADEMIC_READ
    ]
  },
  {
    key: 'teacher',
    label: '任课教师',
    description: '本人教学班课表与学籍只读，无招生与收费权限',
    permissions: [P.ACADEMIC_READ, P.STUDENT_READ]
  },
  {
    key: 'readonly',
    label: '校领导（只读）',
    description: '四域只读，不含任何写入与审批权限',
    permissions: [P.ADMISSION_READ, P.STUDENT_READ, P.ACADEMIC_READ, P.FIN_READ]
  }
]

export const PERSONA_MAP = Object.fromEntries(PERSONAS.map(item => [item.key, item]))

export const LEVELS = [
  { value: 'SECONDARY_VOCATIONAL', label: '中职' },
  { value: 'HIGHER_VOCATIONAL', label: '高职' },
  { value: 'UNDERGRADUATE', label: '本科' },
  { value: 'TRAINING', label: '培训' }
]

export const STUDY_FORMS = [
  { value: 'FULL_TIME', label: '全日制' },
  { value: 'PART_TIME', label: '非全日制' },
  { value: 'ONLINE', label: '在线' }
]

export const APPLICATION_CHANNELS = [
  { value: 'ONLINE', label: '线上报名' },
  { value: 'ONSITE', label: '现场报名' },
  { value: 'PARTNER', label: '合作渠道' },
  { value: 'CRM_LEAD', label: 'CRM 线索' }
]

export const ADMISSION_EXAM_TYPES = [
  { value: 'WRITTEN', label: '笔试' },
  { value: 'INTERVIEW', label: '面试' },
  { value: 'PRACTICAL', label: '实操' }
]

export const COURSE_TYPES = [
  { value: 'PUBLIC', label: '公共课' },
  { value: 'REQUIRED', label: '必修' },
  { value: 'ELECTIVE', label: '选修' },
  { value: 'PRACTICE', label: '实践' }
]

export const ASSESSMENT_TYPES = [
  { value: 'EXAM', label: '考试' },
  { value: 'CHECK', label: '考查' },
  { value: 'THESIS', label: '论文' }
]

export const WEEK_PATTERNS = [
  { value: 'ALL', label: '全周' },
  { value: 'ODD', label: '单周' },
  { value: 'EVEN', label: '双周' },
  { value: 'CUSTOM', label: '自定义' }
]

export const EXAM_TYPES = [
  { value: 'MIDTERM', label: '期中' },
  { value: 'FINAL', label: '期末' },
  { value: 'MAKEUP', label: '补考' },
  { value: 'RETAKE', label: '重修' }
]

export const STATUS_CHANGE_TYPES = [
  { value: 'MAJOR_TRANSFER', label: '转专业' },
  { value: 'CLASS_ADJUST', label: '调班' },
  { value: 'SUSPEND', label: '休学' },
  { value: 'RESUME', label: '复学' },
  { value: 'WITHDRAW', label: '退学' },
  { value: 'EXTEND', label: '延长学制' },
  { value: 'TRANSFER_IN', label: '转入' },
  { value: 'TRANSFER_OUT', label: '转出' },
  { value: 'STATUS_CORRECT', label: '状态纠错' }
]

export const REDUCTION_TYPES = [
  { value: 'SCHOLARSHIP', label: '奖学金' },
  { value: 'GRANT', label: '助学金' },
  { value: 'EXEMPTION', label: '学费减免' },
  { value: 'DEFER', label: '缓缴' }
]

export const FEE_TYPES = [
  { value: 'TUITION', label: '学费' },
  { value: 'ACCOMMODATION', label: '住宿费' },
  { value: 'MISC', label: '代收代管' },
  { value: 'BOOK', label: '教材费' },
  { value: 'EXAM', label: '考试费' },
  { value: 'OTHER', label: '其他' }
]

export const PAYMENT_CHANNELS = [
  { value: 'CASH', label: '现金' },
  { value: 'POS', label: 'POS' },
  { value: 'BANK_TRANSFER', label: '银行转账' },
  { value: 'AGGREGATE', label: '聚合支付' },
  { value: 'BATCH_DEDUCT', label: '批量代扣' },
  { value: 'OTHER', label: '其他' }
]

export const REFUND_TYPES = [
  { value: 'WITHDRAW', label: '退学退费' },
  { value: 'SUSPEND', label: '休学退费' },
  { value: 'TRANSFER', label: '转学退费' },
  { value: 'COURSE_DROP', label: '退课退费' },
  { value: 'OVERPAY', label: '超缴退回' },
  { value: 'SCHOOL_FAULT', label: '校方原因' },
  { value: 'OTHER', label: '其他' }
]

export const REFUND_CALC_MODES = [
  { value: 'BY_COURSE_HOURS', label: '按课时折算' },
  { value: 'BY_TERM_RATIO', label: '按学期比例' },
  { value: 'FULL', label: '全额退还' },
  { value: 'CUSTOM', label: '人工核定' }
]

export const INVOICE_TYPES = [
  { value: 'FINANCIAL_RECEIPT', label: '财政票据' },
  { value: 'VAT_INVOICE', label: '增值税发票' },
  { value: 'NONE', label: '不开票' }
]

export const AGING_BUCKETS = [
  { value: 'D0_30', label: '0-30 天' },
  { value: 'D31_60', label: '31-60 天' },
  { value: 'D61_90', label: '61-90 天' },
  { value: 'D90_PLUS', label: '90 天以上' }
]

export const WEEKDAY_LABELS = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

export const PERIOD_LABELS = [
  '第 1 节', '第 2 节', '第 3 节', '第 4 节', '第 5 节', '第 6 节',
  '第 7 节', '第 8 节', '第 9 节', '第 10 节', '第 11 节', '第 12 节'
]

const TONE_BY_STATUS = {
  DRAFT: 'muted',
  PUBLISHED: 'ok',
  CLOSED: 'muted',
  ARCHIVED: 'muted',
  SUBMITTED: 'info',
  UNDER_REVIEW: 'warn',
  RETURNED: 'warn',
  REVIEW_PASSED: 'ok',
  EXAM_SCHEDULED: 'info',
  REVIEW_REJECTED: 'danger',
  OFFERED: 'info',
  CONFIRMED: 'ok',
  CHECKED_IN: 'ok',
  WAITLISTED: 'warn',
  CANCELLED: 'muted',
  ISSUED: 'info',
  ACCEPTED: 'ok',
  DECLINED: 'danger',
  EXPIRED: 'muted',
  REVOKED: 'danger',
  PENDING: 'warn',
  DEFERRED: 'warn',
  PRE_ENROLLED: 'info',
  ENROLLED: 'ok',
  SUSPENDED: 'warn',
  WITHDRAWN: 'danger',
  GRADUATED: 'ok',
  COMPLETED: 'ok',
  INCOMPLETE: 'muted',
  UNREGISTERED: 'warn',
  REGISTERED: 'ok',
  CLEAR: 'ok',
  PARTIAL: 'warn',
  ARREARS: 'danger',
  PENDING_APPROVAL: 'warn',
  APPROVED: 'ok',
  EFFECTIVE: 'ok',
  REJECTED: 'danger',
  APPLIED: 'ok',
  ACTIVE: 'ok',
  DISABLED: 'muted',
  OPEN: 'ok',
  UNPUBLISHED: 'warn',
  ADJUSTED: 'warn',
  NONE: 'ok',
  DETECTED: 'danger',
  RESOLVED: 'ok',
  SKIPPED_EAM_UNAVAILABLE: 'warn',
  PLANNED: 'info',
  FINISHED: 'muted',
  PAID: 'ok',
  PARTIALLY_PAID: 'warn',
  OVERDUE: 'danger',
  REFUNDING: 'warn',
  PARTIALLY_REFUNDED: 'warn',
  REFUNDED: 'muted',
  REFUND_PENDING: 'warn',
  SUCCESS: 'ok',
  FAILED: 'danger',
  CLOSED_PAYMENT: 'muted',
  REVERSED: 'muted',
  SUBMITTED_BATCH: 'info',
  PROCESSING: 'info',
  PARTIAL_FAILED: 'warn',
  RUNNING: 'info',
  COMPLETED_BATCH: 'ok',
  ISSUED_RECEIPT: 'ok',
  MANUAL: 'warn',
  RED_FLUSHED: 'muted',
  RED_FLUSH_FAILED: 'danger',
  NONE_RECEIPT: 'muted'
}

const LABELS = {
  // 招生计划 / 报名 / 录取 / 报到
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  CLOSED: '已关闭',
  ARCHIVED: '已归档',
  SUBMITTED: '已提交',
  UNDER_REVIEW: '审核中',
  RETURNED: '退回补正',
  REVIEW_PASSED: '审核通过',
  EXAM_SCHEDULED: '已排考试',
  REVIEW_REJECTED: '审核拒绝',
  OFFERED: '已录取',
  CONFIRMED: '已确认',
  CHECKED_IN: '已报到',
  WAITLISTED: '候补',
  CANCELLED: '已取消',
  ISSUED: '已发放',
  ACCEPTED: '已接受',
  DECLINED: '已放弃',
  EXPIRED: '已过期',
  REVOKED: '已撤回',
  PENDING: '待处理',
  DEFERRED: '已延期',
  // 学籍
  PRE_ENROLLED: '预注册',
  ENROLLED: '在籍',
  SUSPENDED: '休学',
  WITHDRAWN: '退学',
  GRADUATED: '已毕业',
  COMPLETED: '已结业',
  INCOMPLETE: '肄业',
  UNREGISTERED: '未注册',
  REGISTERED: '已注册',
  EXEMPT: '免注册',
  CLEAR: '已缴清',
  PARTIAL: '部分缴费',
  ARREARS: '欠费',
  // 审批 / 单据
  PENDING_APPROVAL: '待审批',
  APPROVED: '已通过',
  EFFECTIVE: '已生效',
  REJECTED: '已驳回',
  APPLIED: '已落账',
  ACTIVE: '启用',
  DISABLED: '停用',
  OPEN: '开放',
  UNPUBLISHED: '未发布',
  ADJUSTED: '已调课',
  NONE: '无冲突',
  DETECTED: '检测到冲突',
  RESOLVED: '已解决',
  SKIPPED_EAM_UNAVAILABLE: '教室未校验',
  PLANNED: '已计划',
  FINISHED: '已结束',
  // 收费
  PAID: '已缴清',
  PARTIALLY_PAID: '部分缴费',
  OVERDUE: '已逾期',
  REFUNDING: '退费中',
  PARTIALLY_REFUNDED: '部分退费',
  REFUNDED: '已退费',
  REFUND_PENDING: '退款处理中',
  SUCCESS: '成功',
  FAILED: '失败',
  CLOSED_PAYMENT: '已关闭',
  REVERSED: '已冲正',
  PROCESSING: '处理中',
  PARTIAL_FAILED: '部分失败',
  RUNNING: '进行中',
  MANUAL: '手工票号',
  RED_FLUSHED: '已红冲',
  RED_FLUSH_FAILED: '红冲失败'
}

export function statusLabel(status) {
  return LABELS[status] || status || '—'
}

export function statusTone(status) {
  return TONE_BY_STATUS[status] || 'info'
}

export function optionLabel(options, value) {
  const hit = options.find(item => item.value === value)
  return hit ? hit.label : value || '—'
}

export const PAGE_META = {
  'admission-funnel': {
    kicker: 'ADMISSION FUNNEL',
    title: '招生漏斗',
    desc: '报名、审核、录取、缴费确认与报到五段计数同源，按计划与渠道拆解转化率。'
  },
  'admission-plans': {
    kicker: 'ADMISSION PLAN',
    title: '招生计划',
    desc: '按学年、批次、校区、专业与层次维护招生计划，名额占用实时核对，不超录。'
  },
  'admission-applications': {
    kicker: 'APPLICATION DESK',
    title: '报名与审核',
    desc: '报名受理、资料审核、考试/面试成绩录入与取消，全流程留痕可追溯。'
  },
  'admission-exams': {
    kicker: 'ADMISSION EXAM',
    title: '考试与面试',
    desc: '创建入学考试场次、安排监考与容量，发布后录入笔试与面试成绩。'
  },
  'admission-offers': {
    kicker: 'OFFER & CONFIRM',
    title: '录取与缴费确认',
    desc: '按分数线批量发放录取通知，登记线下缴费确认，处理放弃与撤回名额回退。'
  },
  'admission-enrollments': {
    kicker: 'ENROLLMENT',
    title: '报到注册',
    desc: '报到单一次生成学籍、首学期快照与首期账单；未缴费与资格保留单独处理。'
  },
  'student-roster': {
    kicker: 'STUDENT ROSTER',
    title: '学籍花名册',
    desc: '按校区、院系、专业、年级、班级与状态检索学籍，进入学籍卡查看四块核心状态。'
  },
  'student-changes': {
    kicker: 'STATUS CHANGE',
    title: '异动办理',
    desc: '转专业、调班、休学、复学、退学与状态纠错，按生效日期生效且只生效一次。'
  },
  'student-register': {
    kicker: 'TERM REGISTRATION',
    title: '学期注册',
    desc: '按校区、年级、专业与班级批量注册，欠费拦截清单与部分失败明细同步返回。'
  },
  'student-stats': {
    kicker: 'STUDENT STATS',
    title: '学籍统计',
    desc: '在籍、休学、退学、毕业与学期注册分布，支持按院系、专业、年级、班级与状态分组。'
  },
  'academic-courses': {
    kicker: 'COURSE LIBRARY',
    title: '课程库',
    desc: '维护课程编码、学分、课时结构、考核方式与开停用状态，作为教学计划的基础。'
  },
  'academic-plans': {
    kicker: 'TEACHING PLAN',
    title: '教学计划',
    desc: '按学期、专业与年级编制课程计划，核对课时结构并完成审核后生成教学班。'
  },
  'academic-classes': {
    kicker: 'CLASS & MEMBER',
    title: '班级与名单',
    desc: '行政班与教学班统一管理，编入/移出学生、容量告警与教师调整。'
  },
  'academic-schedule': {
    kicker: 'TIMETABLE BOARD',
    title: '排课与课表',
    desc: '星期 × 节次周课表，教师/班级/教室三唯一冲突检测，调课代课与发布门禁。'
  },
  'academic-exams': {
    kicker: 'EXAM ARRANGEMENT',
    title: '考试安排',
    desc: '按课程与教学班安排考场、监考与考试时间，发布后进入只读状态。'
  },
  'finance-fee-items': {
    kicker: 'FEE STANDARD',
    title: '收费项目',
    desc: '按学期、层次与专业维护收费标准、票据类型与退费规则，启停留痕。'
  },
  'finance-bills': {
    kicker: 'BILL LEDGER',
    title: '账单管理',
    desc: '账单明细、缴费、减免与退费同屏核对，支持作废与减免后重算。'
  },
  'finance-bill-batch': {
    kicker: 'BILL BATCH',
    title: '学期出账',
    desc: '按校区、年级、专业、班级或指定学生批量出账，先试算人数与金额再提交。'
  },
  'finance-payment': {
    kicker: 'PAYMENT DESK',
    title: '收费台',
    desc: '学号查询账单、窗口收款、票据补录，键盘流完成「查 → 收 → 打」。'
  },
  'finance-deduct': {
    kicker: 'BATCH DEDUCT',
    title: '批量扣款',
    desc: '按学期生成代扣批次，成功率与失败明细可导出，失败笔单独重试且不重复入账。'
  },
  'finance-reductions': {
    kicker: 'REDUCTION',
    title: '减免奖助',
    desc: '奖学金、助学金、学费减免与缓缴登记，审批后落账并触发账单重算。'
  },
  'finance-refunds': {
    kicker: 'REFUND',
    title: '退费与审批',
    desc: '先试算后申请，审批链与原路退回、票据红冲同屏展示，金额可追溯。'
  },
  'finance-arrears': {
    kicker: 'ARREARS',
    title: '欠费催缴',
    desc: '按账龄区间汇总欠费金额与学生数，支持明细导出与批量催缴。'
  },
  'finance-invoices': {
    kicker: 'RECEIPT CENTER',
    title: '票据中心',
    desc: '按缴费流水开票、红冲与手工票号补录；连接器不可用时降级为手工登记。'
  }
}
