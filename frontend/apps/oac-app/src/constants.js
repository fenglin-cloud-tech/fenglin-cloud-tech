// 丰麟云协同·协同办公：权限点、导航、状态与演示视角
// 权限点与 /api/oac/** 的鉴权口径一致，前端仅做入口隐藏、按钮禁用与只读提示

export const OAC_PERMISSIONS = {
  READ: 'oac:read',
  ANNOUNCEMENT_WRITE: 'oac:announcement:write',
  DOCUMENT_WRITE: 'oac:document:write',
  MEETING_WRITE: 'oac:meeting:write',
  TASK_WRITE: 'oac:task:write',
  ARCHIVE_READ: 'oac:archive:read',
  ARCHIVE_WRITE: 'oac:archive:write',
  // 与契约一致：借阅申请、审批、归还共用 oac:archive:borrow
  ARCHIVE_APPROVE: 'oac:archive:borrow',
  KNOWLEDGE_READ: 'oac:knowledge:read',
  KNOWLEDGE_WRITE: 'oac:knowledge:write',
  // 与契约一致：知识发布/驳回共用 oac:knowledge:publish
  KNOWLEDGE_REVIEW: 'oac:knowledge:publish',
  // 行政服务：与 backend/platform/iam/V34__oac_admin_permissions.sql 实际授予的权限点一致
  // 查询 oac:admin:read、提交与办理 oac:admin:write、审批与出库 oac:admin:approve
  ADMIN_READ: 'oac:admin:read',
  ADMIN_WRITE: 'oac:admin:write',
  ADMIN_APPROVE: 'oac:admin:approve'
}

export const ALL_OAC_PERMISSIONS = Object.values(OAC_PERMISSIONS)

export const PERMISSION_LABELS = {
  [OAC_PERMISSIONS.READ]: '协同办公访问',
  [OAC_PERMISSIONS.ANNOUNCEMENT_WRITE]: '公告发布',
  [OAC_PERMISSIONS.DOCUMENT_WRITE]: '文档维护',
  [OAC_PERMISSIONS.MEETING_WRITE]: '会议预约',
  [OAC_PERMISSIONS.TASK_WRITE]: '任务协作',
  [OAC_PERMISSIONS.ARCHIVE_READ]: '档案查阅',
  [OAC_PERMISSIONS.ARCHIVE_WRITE]: '档案著录与版本',
  [OAC_PERMISSIONS.ARCHIVE_APPROVE]: '借阅审批',
  [OAC_PERMISSIONS.KNOWLEDGE_READ]: '知识库访问',
  [OAC_PERMISSIONS.KNOWLEDGE_WRITE]: '知识创作',
  [OAC_PERMISSIONS.KNOWLEDGE_REVIEW]: '知识审核发布',
  [OAC_PERMISSIONS.ADMIN_READ]: '行政服务访问',
  [OAC_PERMISSIONS.ADMIN_WRITE]: '行政服务申请与办理',
  [OAC_PERMISSIONS.ADMIN_APPROVE]: '行政服务审批与出库'
}

export const NAV_GROUPS = [
  {
    key: 'desk',
    label: '协同工作台',
    tabs: [{ key: 'home', label: '协同首页', icon: '枢', permission: OAC_PERMISSIONS.READ }]
  },
  {
    key: 'info',
    label: '信息与知识',
    tabs: [
      { key: 'announcements', label: '公告中心', icon: '公', permission: OAC_PERMISSIONS.READ },
      { key: 'documents', label: '文档库', icon: '档', permission: OAC_PERMISSIONS.READ },
      { key: 'archive', label: '档案管理', icon: '案', permission: OAC_PERMISSIONS.ARCHIVE_READ },
      { key: 'knowledge', label: '知识库', icon: '知', permission: OAC_PERMISSIONS.KNOWLEDGE_READ }
    ]
  },
  {
    key: 'time',
    label: '会议与日程',
    tabs: [
      { key: 'meetings', label: '会议室与预约', icon: '会', permission: OAC_PERMISSIONS.READ },
      { key: 'schedules', label: '日程', icon: '程', permission: OAC_PERMISSIONS.READ }
    ]
  },
  {
    key: 'work',
    label: '协作执行',
    tabs: [{ key: 'tasks', label: '任务', icon: '任', permission: OAC_PERMISSIONS.READ }]
  },
  {
    key: 'admin',
    label: '行政与后勤',
    tabs: [{ key: 'admin', label: '行政服务', icon: '行', permission: OAC_PERMISSIONS.ADMIN_READ }]
  }
]

export const TABS = NAV_GROUPS.flatMap(group => group.tabs)
export const TAB_MAP = TABS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const PERSONAS = [
  {
    key: 'admin',
    label: '综合管理员视图',
    hint: '行政与协同管理员：公告、文档、档案、知识、会议与任务全部可写，行政服务全流程可审批与维护',
    permissions: ALL_OAC_PERMISSIONS
  },
  {
    key: 'manager',
    label: '部门负责人视图',
    hint: '部门负责人：可预约会议、推进团队任务并创作知识，档案查阅与借阅审批受限',
    permissions: [
      OAC_PERMISSIONS.READ,
      OAC_PERMISSIONS.MEETING_WRITE,
      OAC_PERMISSIONS.TASK_WRITE,
      OAC_PERMISSIONS.ARCHIVE_READ,
      OAC_PERMISSIONS.KNOWLEDGE_READ,
      OAC_PERMISSIONS.KNOWLEDGE_WRITE
    ]
  },
  {
    key: 'staff',
    label: '普通员工视图',
    hint: '普通员工：可查看公告、文档、档案与知识，提交借阅申请，不可维护与审核',
    permissions: [
      OAC_PERMISSIONS.READ,
      OAC_PERMISSIONS.ARCHIVE_READ,
      OAC_PERMISSIONS.KNOWLEDGE_READ
    ]
  },
  {
    key: 'adminops',
    label: '行政专员视图',
    hint: '行政专员：可进入行政服务并提交用车、用品、订餐、宿舍、费用与工单申请，审批与资源维护受限',
    permissions: [
      OAC_PERMISSIONS.ADMIN_READ,
      OAC_PERMISSIONS.ADMIN_WRITE
    ]
  }
]

export const PERSONA_MAP = PERSONAS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const ANNOUNCEMENT_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PUBLISHED', label: '已发布', tone: 'ok' },
  { value: 'WITHDRAWN', label: '已撤回', tone: 'danger' }
]

export const ANNOUNCEMENT_STATUS_MAP = ANNOUNCEMENT_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 类别 code 与 /api/oac/announcement-categories 返回的 code 保持一致（客户端按 code 换 categoryId 提交）
export const ANNOUNCEMENT_CATEGORIES = [
  { value: 'ALL', label: '全部类别' },
  { value: 'NOTICE', label: '公司通知' },
  { value: 'POLICY', label: '制度流程' },
  { value: 'ACTIVITY', label: '活动公告' }
]

export const ANNOUNCEMENT_CATEGORY_LABELS = ANNOUNCEMENT_CATEGORIES
  .filter(item => item.value !== 'ALL')
  .reduce((result, item) => {
    result[item.value] = item.label
    return result
  }, {})

export const ANNOUNCEMENT_PRIORITIES = [
  { value: 'NORMAL', label: '普通', tone: 'gray' },
  { value: 'IMPORTANT', label: '重要', tone: 'warn' },
  { value: 'URGENT', label: '紧急', tone: 'danger' }
]

export const ANNOUNCEMENT_PRIORITY_MAP = ANNOUNCEMENT_PRIORITIES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 与契约 Visibility 枚举一致：PUBLIC / DEPARTMENT / PRIVATE
export const DOCUMENT_PERMISSIONS = [
  { value: 'PUBLIC', label: '全员可见', tone: 'ok', mark: '全' },
  { value: 'DEPARTMENT', label: '部门可见', tone: 'warn', mark: '部' },
  { value: 'PRIVATE', label: '仅自己可见', tone: 'gray', mark: '私' }
]

export const DOCUMENT_PERMISSION_MAP = DOCUMENT_PERMISSIONS.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const DOCUMENT_TYPES = [
  { value: 'DOC', label: '文档' },
  { value: 'SHEET', label: '表格' },
  { value: 'PDF', label: 'PDF' },
  { value: 'SLIDE', label: '演示' }
]

export const DOCUMENT_TYPE_LABELS = DOCUMENT_TYPES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const MEETING_STATUSES = [
  { value: 'BOOKED', label: '已预约', tone: 'info' },
  { value: 'FINISHED', label: '已结束', tone: 'ok' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const MEETING_STATUS_MAP = MEETING_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const MEETING_ROOMS = [
  { id: 'room_yunshu', name: '云枢厅', capacity: 16, floor: '12F', equipment: '视频会议 · 双屏 · 白板' },
  { id: 'room_jianshan', name: '见山阁', capacity: 10, floor: '12F', equipment: '视频会议 · 投影' },
  { id: 'room_tingyu', name: '听雨轩', capacity: 6, floor: '11F', equipment: '白板 · 投屏' },
  { id: 'room_online', name: '线上会议室', capacity: 100, floor: '云会议', equipment: '云录制 · 实时字幕' }
]

// 参会人回执枚举与契约 attendanceStatus 一致：INVITED / ACCEPTED / DECLINED
export const RSVP_META = {
  INVITED: { label: '待回复', tone: 'warn' },
  ACCEPTED: { label: '已接受', tone: 'ok' },
  DECLINED: { label: '已拒绝', tone: 'gray' }
}

export const SCHEDULE_TYPES = [
  { value: 'MEETING', label: '会议', color: 'azure' },
  { value: 'FOCUS', label: '专注时间', color: 'indigo' },
  { value: 'REVIEW', label: '评审', color: 'vermilion' },
  { value: 'TRAVEL', label: '外出', color: 'brass' },
  { value: 'PERSONAL', label: '个人', color: 'green' }
]

export const SCHEDULE_TYPE_MAP = SCHEDULE_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 任务状态枚举与契约 TaskStatus 一致：TODO / IN_PROGRESS / REVIEW / DONE / CANCELLED
export const TASK_STATUSES = [
  { value: 'TODO', label: '待处理', tone: 'gray' },
  { value: 'IN_PROGRESS', label: '进行中', tone: 'info' },
  { value: 'REVIEW', label: '待验收', tone: 'warn' },
  { value: 'DONE', label: '已完成', tone: 'ok' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const TASK_STATUS_MAP = TASK_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const TASK_PRIORITIES = [
  { value: 'HIGH', label: '高', tone: 'danger' },
  { value: 'MEDIUM', label: '中', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const TASK_PRIORITY_MAP = TASK_PRIORITIES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 任务状态机与后端一致：待处理 → 进行中 → 待验收 → 已完成；待验收可退回进行中，已完成/已取消为终态
export const TASK_ACTIONS = [
  { value: 'start', label: '开始处理', from: 'TODO', to: 'IN_PROGRESS' },
  { value: 'submit', label: '提交验收', from: 'IN_PROGRESS', to: 'REVIEW' },
  { value: 'reject', label: '退回处理', from: 'REVIEW', to: 'IN_PROGRESS' },
  { value: 'complete', label: '验收通过', from: 'REVIEW', to: 'DONE' }
]

export function taskActionsOf(status) {
  return TASK_ACTIONS.filter(item => item.from === status)
}

export const TODO_TYPES = {
  ANNOUNCEMENT: '公告确认',
  TASK: '任务',
  MEETING: '会议',
  DOCUMENT: '文档',
  ARCHIVE: '档案借阅',
  KNOWLEDGE: '知识审核'
}

// ---------------------------------------------------------------- 档案管理
// 密级沿用等保三级档案分级口径：公开 / 内部 / 机密
export const ARCHIVE_SECURITY_LEVELS = [
  { value: 'PUBLIC', label: '公开', tone: 'ok', mark: '公' },
  { value: 'INTERNAL', label: '内部', tone: 'info', mark: '内' },
  // 契约密级枚举为 CONFIDENTIAL；SECRET 仅用于演示数据兼容
  { value: 'CONFIDENTIAL', label: '机密', tone: 'danger', mark: '密' },
  { value: 'SECRET', label: '机密', tone: 'danger', mark: '密' }
]

export const ARCHIVE_SECURITY_MAP = ARCHIVE_SECURITY_LEVELS.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const RETENTION_PERIODS = [
  { value: 'PERMANENT', label: '永久保管', short: '永久', tone: 'copper' },
  { value: '30Y', label: '30 年', short: '30年', tone: 'ok' },
  { value: '10Y', label: '10 年', short: '10年', tone: 'info' },
  { value: '5Y', label: '5 年', short: '5年', tone: 'warn' }
]

export const RETENTION_PERIOD_MAP = RETENTION_PERIODS.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 到期提醒阈值：到期前 30 天进入临期提醒
export const RETENTION_DUE_SOON_DAYS = 30

export const RETENTION_STATUSES = [
  { value: 'NORMAL', label: '保管正常', tone: 'ok' },
  { value: 'DUE_SOON', label: '临期提醒', tone: 'warn' },
  { value: 'EXPIRED', label: '已到期', tone: 'danger' }
]

export const RETENTION_STATUS_MAP = RETENTION_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 契约档案状态：DRAFT / ARCHIVED / DESTROYED；ACTIVE 等为演示数据兼容口径
export const ARCHIVE_VOLUME_STATUSES = [
  { value: 'DRAFT', label: '待归档', tone: 'warn' },
  { value: 'ARCHIVED', label: '已归档', tone: 'ok' },
  { value: 'ACTIVE', label: '在库', tone: 'ok' },
  { value: 'CLOSED', label: '已立卷', tone: 'info' },
  { value: 'TRANSFERRED', label: '已移交', tone: 'gray' },
  { value: 'DESTROYED', label: '已销毁', tone: 'danger' }
]

export const ARCHIVE_VOLUME_STATUS_MAP = ARCHIVE_VOLUME_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const BORROW_TYPES = [
  { value: 'VIEW', label: '查阅', hint: '在档案室或授权终端查阅，不可带走' },
  { value: 'COPY', label: '复制', hint: '复制纸质或电子件，需登记用途' },
  { value: 'ORIGINAL', label: '借出原件', hint: '原件借出，须按期归还并登记归还状态' }
]

export const BORROW_TYPE_MAP = BORROW_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const BORROW_STATUSES = [
  { value: 'PENDING', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '借阅中', tone: 'info' },
  { value: 'RETURNED', label: '已归还', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const BORROW_STATUS_MAP = BORROW_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const BORROW_ACTION_STATUSES = [
  { value: 'ALL', label: '全部借阅' },
  { value: 'PENDING', label: '待审批' },
  { value: 'APPROVED', label: '借阅中' },
  { value: 'RETURNED', label: '已归还' }
]

// ---------------------------------------------------------------- 知识库
// 契约知识状态为 IN_REVIEW；界面沿用 PENDING 作为待审核口径
export const KNOWLEDGE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING', label: '待审核', tone: 'warn' },
  { value: 'IN_REVIEW', label: '待审核', tone: 'warn' },
  { value: 'PUBLISHED', label: '已发布', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'ARCHIVED', label: '已归档', tone: 'info' }
]

export const KNOWLEDGE_STATUS_MAP = KNOWLEDGE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 可见性枚举与文档库一致：PUBLIC / DEPARTMENT / PRIVATE
export const KNOWLEDGE_VISIBILITIES = [
  { value: 'PUBLIC', label: '全员可见', tone: 'ok', mark: '全' },
  { value: 'DEPARTMENT', label: '部门可见', tone: 'warn', mark: '部' },
  { value: 'PRIVATE', label: '仅自己可见', tone: 'gray', mark: '私' }
]

export const KNOWLEDGE_VISIBILITY_MAP = KNOWLEDGE_VISIBILITIES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const KNOWLEDGE_STATUS_FILTERS = [
  { value: 'ALL', label: '全部状态' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'PENDING', label: '待审核' },
  { value: 'DRAFT', label: '草稿' },
  { value: 'REJECTED', label: '已驳回' }
]

export const KNOWLEDGE_SORTS = [
  { value: 'updated', label: '最近更新' },
  { value: 'published', label: '最近发布' },
  { value: 'views', label: '最多浏览' }
]

// ---------------------------------------------------------------- 行政服务
export const ADMIN_SECTIONS = [
  { key: 'vehicle', label: '用车与派车', short: '用车', icon: '车', permission: OAC_PERMISSIONS.ADMIN_READ },
  { key: 'supply', label: '办公用品', short: '用品', icon: '品', permission: OAC_PERMISSIONS.ADMIN_READ },
  { key: 'meal', label: '食堂订餐', short: '订餐', icon: '餐', permission: OAC_PERMISSIONS.ADMIN_READ },
  { key: 'dorm', label: '宿舍分配', short: '宿舍', icon: '舍', permission: OAC_PERMISSIONS.ADMIN_READ },
  { key: 'expense', label: '行政费用', short: '费用', icon: '费', permission: OAC_PERMISSIONS.ADMIN_READ },
  { key: 'desk', label: '行政服务台', short: '服务台', icon: '台', permission: OAC_PERMISSIONS.ADMIN_READ }
]

export const ADMIN_SECTION_MAP = ADMIN_SECTIONS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const VEHICLE_TYPES = [
  { value: 'SEDAN', label: '轿车' },
  { value: 'MPV', label: '商务车' },
  { value: 'BUS', label: '中巴车' },
  { value: 'CARGO', label: '厢式货车' }
]

export const VEHICLE_TYPE_MAP = VEHICLE_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 与契约 AdminVehicleTrip 状态机一致：PENDING/APPROVED/REJECTED/DISPATCHED/RETURNED/CANCELLED
export const VEHICLE_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'PENDING', label: '待派车', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'warn' },
  { value: 'DISPATCHED', label: '用车中', tone: 'info' },
  { value: 'RETURNED', label: '已归还', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const VEHICLE_STATUS_MAP = VEHICLE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const VEHICLE_RESOURCE_STATUSES = {
  AVAILABLE: { label: '可派', tone: 'ok' },
  DISPATCHED: { label: '出车中', tone: 'info' },
  MAINTENANCE: { label: '维保中', tone: 'warn' }
}

export const SUPPLY_CATEGORIES = [
  { value: 'ALL', label: '全部类别' },
  { value: 'STATIONERY', label: '文具耗材' },
  { value: 'PRINT', label: '打印耗材' },
  { value: 'LIFE', label: '劳保生活' },
  { value: 'IT', label: 'IT 配件' }
]

export const SUPPLY_CATEGORY_LABELS = SUPPLY_CATEGORIES
  .filter(item => item.value !== 'ALL')
  .reduce((result, item) => {
    result[item.value] = item.label
    return result
  }, {})

export const SUPPLY_REQUEST_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'PENDING', label: '待发放', tone: 'warn' },
  { value: 'ISSUED', label: '已发放', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const SUPPLY_REQUEST_STATUS_MAP = SUPPLY_REQUEST_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const MEAL_TYPES = [
  { value: 'BREAKFAST', label: '早餐', time: '07:30 - 09:00' },
  { value: 'LUNCH', label: '午餐', time: '11:30 - 13:00' },
  { value: 'DINNER', label: '晚餐', time: '17:30 - 19:00' }
]

export const MEAL_TYPE_MAP = MEAL_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const MEAL_ORDER_STATUSES = [
  { value: 'RESERVED', label: '已订餐', tone: 'ok' },
  { value: 'SERVED', label: '已用餐', tone: 'info' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const MEAL_ORDER_STATUS_MAP = MEAL_ORDER_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const DORM_ASSIGNMENT_STATUSES = [
  { value: 'ACTIVE', label: '在住', tone: 'ok' },
  { value: 'CHECKED_OUT', label: '已退宿', tone: 'gray' }
]

export const DORM_ASSIGNMENT_STATUS_MAP = DORM_ASSIGNMENT_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const DORM_ROOM_STATUSES = {
  AVAILABLE: { label: '可入住', tone: 'ok' },
  FULL: { label: '已满员', tone: 'warn' },
  MAINTENANCE: { label: '维修中', tone: 'danger' }
}

export const EXPENSE_CATEGORIES = [
  { value: 'ALL', label: '全部类别' },
  { value: 'OFFICE', label: '办公费' },
  { value: 'TRAVEL', label: '差旅费' },
  { value: 'RECEPTION', label: '业务招待' },
  { value: 'MEETING', label: '会议费' },
  { value: 'WELFARE', label: '员工福利' }
]

export const EXPENSE_CATEGORY_LABELS = EXPENSE_CATEGORIES
  .filter(item => item.value !== 'ALL')
  .reduce((result, item) => {
    result[item.value] = item.label
    return result
  }, {})

export const EXPENSE_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'PENDING', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已通过', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const EXPENSE_STATUS_MAP = EXPENSE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const TICKET_PRIORITIES = [
  { value: 'HIGH', label: '高', tone: 'danger' },
  { value: 'MEDIUM', label: '中', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const TICKET_PRIORITY_MAP = TICKET_PRIORITIES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const TICKET_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'OPEN', label: '待受理', tone: 'warn' },
  { value: 'ASSIGNED', label: '处理中', tone: 'info' },
  { value: 'RESOLVED', label: '已完成', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const TICKET_STATUS_MAP = TICKET_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const ADMIN_ASSIGNEES = ['沈聿', '苏见微', '罗嘉禾', '何知远']

