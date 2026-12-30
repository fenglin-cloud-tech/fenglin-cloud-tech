// 丰麟云资产 · 固定资产：权限点、导航、状态与演示视角常量
// 权限点与后端 /api/eam/** 的鉴权口径保持一致，前端仅做入口隐藏与按钮禁用

export const EAM_PERMISSIONS = {
  READ: 'eam:read',
  ASSET_WRITE: 'eam:asset:write',
  ASSET_DISPOSE: 'eam:asset:dispose',
  DEPRECIATION_RUN: 'eam:depreciation:run',
  INVENTORY_WRITE: 'eam:inventory:write',
  // 设施与空间：楼宇/工位/会议室/门禁/能耗/物业工单
  FACILITY_READ: 'eam:facility:read',
  FACILITY_WRITE: 'eam:facility:write',
  // 会议室预约与取消（契约 /bookings、/bookings/{id}/cancel 使用独立权限点）
  FACILITY_BOOK: 'eam:facility:book',
  // 访客：预约登记、审批放行与通行状态
  VISITOR_READ: 'eam:visitor:read',
  VISITOR_WRITE: 'eam:visitor:write',
  VISITOR_APPROVE: 'eam:visitor:write'
}

export const NAV_GROUPS = [
  {
    key: 'operation',
    label: '资产运营',
    tabs: [
      { key: 'overview', label: '资产总览', icon: '总', permission: EAM_PERMISSIONS.READ },
      { key: 'assets', label: '资产台账', icon: '账', permission: EAM_PERMISSIONS.READ },
      { key: 'inventory', label: '资产盘点', icon: '盘', permission: EAM_PERMISSIONS.READ }
    ]
  },
  {
    key: 'facility',
    label: '设施运营',
    tabs: [
      {
        key: 'facility',
        label: '设施与空间',
        icon: '设',
        permission: EAM_PERMISSIONS.FACILITY_READ
      }
    ]
  },
  {
    key: 'finance',
    label: '财务处理',
    tabs: [
      { key: 'depreciation', label: '折旧计提', icon: '折', permission: EAM_PERMISSIONS.READ }
    ]
  },
  {
    key: 'setting',
    label: '基础设置',
    tabs: [
      { key: 'master', label: '分类与地点', icon: '基', permission: EAM_PERMISSIONS.READ }
    ]
  }
]

export const TABS = NAV_GROUPS.flatMap(group => group.tabs)

export const ASSET_STATUSES = [
  { value: 'IDLE', label: '在库', tone: 'info' },
  { value: 'IN_USE', label: '在用', tone: 'ok' },
  { value: 'BORROWED', label: '借出', tone: 'warn' },
  { value: 'REPAIRING', label: '维修中', tone: 'warn' },
  { value: 'LOST', label: '盘亏待处置', tone: 'danger' },
  { value: 'DISPOSED', label: '已处置', tone: 'gray' }
]

export const ASSET_STATUS_MAP = ASSET_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const ASSET_STATUS_LABELS = ASSET_STATUSES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

// 折旧方法取后端 EamSupport.METHODS 支持的两类，前端不再展示未实现的算法
export const DEPRECIATION_METHODS = [
  { value: 'STRAIGHT_LINE', label: '直线法' },
  { value: 'DOUBLE_DECLINING', label: '双倍余额递减法' }
]

export const DEPRECIATION_METHOD_LABELS = DEPRECIATION_METHODS.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const INVENTORY_STATUSES = [
  { value: 'DRAFT', label: '待开始', tone: 'gray' },
  { value: 'IN_PROGRESS', label: '盘点中', tone: 'warn' },
  { value: 'COMPLETED', label: '已完成', tone: 'ok' }
]

// 盘点结果与后端 EamSupport.INVENTORY_RESULTS 一致；差异处理动作见 DIFFERENCE_ACTIONS
export const INVENTORY_TASK_RESULTS = [
  { value: 'PENDING', label: '待盘点', tone: 'gray' },
  { value: 'FOUND', label: '账实相符', tone: 'ok' },
  { value: 'MISSING', label: '盘亏', tone: 'danger' },
  { value: 'SURPLUS', label: '盘盈', tone: 'info' }
]

export const INVENTORY_RESULT_MAP = INVENTORY_TASK_RESULTS.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

/** 盘点差异处理动作：盘亏核销 / 盘盈入账，与 /inventory/plans/{id}/differences 一致 */
export const DIFFERENCE_ACTIONS = [
  { value: 'CONFIRM_LOSS', label: '盘亏核销', result: 'MISSING' },
  { value: 'CONFIRM_GAIN', label: '盘盈入账', result: 'SURPLUS' }
]

// 业务动作：key 即后端 /api/eam/assets/{id}/{action} 的动作名，form 为弹窗形态
export const ASSET_ACTIONS = [
  {
    key: 'issue',
    label: '领用',
    permission: EAM_PERMISSIONS.ASSET_WRITE,
    description: '登记使用人、使用部门与领用日期，资产由在库转为在用。'
  },
  {
    key: 'return',
    label: '退库',
    permission: EAM_PERMISSIONS.ASSET_WRITE,
    description: '使用人归还资产至指定地点，资产转为在库。'
  },
  {
    key: 'transfer',
    label: '调拨',
    permission: EAM_PERMISSIONS.ASSET_WRITE,
    description: '跨部门或跨地点转移资产，保留完整变更轨迹。'
  },
  {
    key: 'borrow',
    label: '借用',
    permission: EAM_PERMISSIONS.ASSET_WRITE,
    description: '临时借出资产并登记借用方。'
  },
  {
    key: 'give-back',
    label: '归还',
    permission: EAM_PERMISSIONS.ASSET_WRITE,
    description: '借用归还后资产恢复在用或在库状态。'
  },
  {
    key: 'repair',
    label: '维修',
    permission: EAM_PERMISSIONS.ASSET_WRITE,
    description: '登记维修服务商与维修原因，资产转为维修中。'
  },
  {
    key: 'dispose',
    label: '报废处置',
    permission: EAM_PERMISSIONS.ASSET_DISPOSE,
    description: '处置需具备处置权限，提交后资产直接转为已处置并写入时间线。'
  }
]

export const ACTION_MAP = ASSET_ACTIONS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

// 演示视角：仅 mock 模式下可切换，真实模式完全由登录态权限点决定
export const PERSONAS = [
  {
    key: 'admin',
    label: '资产管理员',
    description: '台账、业务办理、折旧、盘点、设施与访客全量权限',
    permissions: [
      EAM_PERMISSIONS.READ,
      EAM_PERMISSIONS.ASSET_WRITE,
      EAM_PERMISSIONS.ASSET_DISPOSE,
      EAM_PERMISSIONS.DEPRECIATION_RUN,
      EAM_PERMISSIONS.INVENTORY_WRITE,
      EAM_PERMISSIONS.FACILITY_READ,
      EAM_PERMISSIONS.FACILITY_WRITE,
      EAM_PERMISSIONS.FACILITY_BOOK,
      EAM_PERMISSIONS.VISITOR_READ,
      EAM_PERMISSIONS.VISITOR_WRITE,
      EAM_PERMISSIONS.VISITOR_APPROVE
    ]
  },
  {
    key: 'clerk',
    label: '资产专员',
    description: '可办理领用、退库、调拨、借用与维修，维护工位与物业工单',
    permissions: [
      EAM_PERMISSIONS.READ,
      EAM_PERMISSIONS.ASSET_WRITE,
      EAM_PERMISSIONS.FACILITY_READ,
      EAM_PERMISSIONS.FACILITY_WRITE,
      EAM_PERMISSIONS.VISITOR_READ
    ]
  },
  {
    key: 'finance',
    label: '财务折旧',
    description: '查看台账并执行折旧计提，查看设施占用与能耗分摊',
    permissions: [
      EAM_PERMISSIONS.READ,
      EAM_PERMISSIONS.DEPRECIATION_RUN,
      EAM_PERMISSIONS.INVENTORY_WRITE,
      EAM_PERMISSIONS.FACILITY_READ,
      EAM_PERMISSIONS.VISITOR_READ
    ]
  },
  {
    key: 'viewer',
    label: '只读查看',
    description: '仅可查看台账、折旧与盘点结果，无设施与访客权限',
    permissions: [EAM_PERMISSIONS.READ]
  },
  {
    key: 'facility',
    label: '行政物业',
    description: '楼宇工位、会议室、门禁、能耗与物业工单，访客预约审批与放行',
    permissions: [
      EAM_PERMISSIONS.READ,
      EAM_PERMISSIONS.FACILITY_READ,
      EAM_PERMISSIONS.FACILITY_WRITE,
      EAM_PERMISSIONS.FACILITY_BOOK,
      EAM_PERMISSIONS.VISITOR_READ,
      EAM_PERMISSIONS.VISITOR_WRITE,
      EAM_PERMISSIONS.VISITOR_APPROVE
    ]
  }
]

export const PERSONA_MAP = PERSONAS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const DEFAULT_PAGE_SIZE = 10

/* ---------- 设施与空间 ---------- */

// 设施页内部子视图：空间与工位 / 会议室 / 门禁 / 访客 / 能耗 / 物业工单
export const FACILITY_VIEWS = [
  { key: 'space', label: '空间与工位', icon: '空', permission: EAM_PERMISSIONS.FACILITY_READ },
  { key: 'booking', label: '会议室预约', icon: '会', permission: EAM_PERMISSIONS.FACILITY_READ },
  { key: 'access', label: '门禁与通行', icon: '门', permission: EAM_PERMISSIONS.FACILITY_READ },
  { key: 'visitor', label: '访客管理', icon: '访', permission: EAM_PERMISSIONS.VISITOR_READ },
  { key: 'energy', label: '能耗与分摊', icon: '能', permission: EAM_PERMISSIONS.FACILITY_READ },
  { key: 'workorder', label: '物业工单', icon: '工', permission: EAM_PERMISSIONS.FACILITY_READ }
]

export const FACILITY_VIEW_MAP = FACILITY_VIEWS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const SEAT_STATUSES = [
  { value: 'OCCUPIED', label: '已分配', tone: 'ok' },
  { value: 'VACANT', label: '空闲', tone: 'info' },
  { value: 'RESERVED', label: '预留', tone: 'warn' },
  { value: 'MAINTENANCE', label: '维修停用', tone: 'danger' }
]

export const SEAT_STATUS_MAP = SEAT_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const ROOM_TYPES = [
  { value: 'OFFICE', label: '办公区' },
  { value: 'MEETING', label: '会议室' },
  { value: 'LAB', label: '实验室' },
  { value: 'PUBLIC', label: '公共空间' }
]

export const ROOM_TYPE_MAP = ROOM_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 会议室日历按 08:00–20:00 展示，半小时为最小预约粒度
export const BOOKING_START_HOUR = 8
export const BOOKING_END_HOUR = 20
export const BOOKING_SLOT_MINUTES = 30

export const BOOKING_STATUSES = [
  { value: 'CONFIRMED', label: '已确认', tone: 'ok' },
  { value: 'PENDING', label: '待确认', tone: 'warn' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const BOOKING_STATUS_MAP = BOOKING_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const VISITOR_STATUSES = [
  { value: 'PENDING', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已通过', tone: 'info' },
  { value: 'CHECKED_IN', label: '已入场', tone: 'ok' },
  { value: 'CHECKED_OUT', label: '已离场', tone: 'gray' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' }
]

export const VISITOR_STATUS_MAP = VISITOR_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const ACCESS_RESULTS = [
  { value: 'PASS', label: '通行', tone: 'ok' },
  { value: 'DENIED', label: '拒绝', tone: 'danger' }
]

export const ENERGY_TYPES = [
  { value: 'ELECTRICITY', label: '电', unit: 'kWh', tone: 'warn' },
  { value: 'WATER', label: '水', unit: 't', tone: 'info' },
  { value: 'GAS', label: '燃气', unit: 'm³', tone: 'copper' },
  { value: 'AC', label: '空调冷量', unit: 'RT·h', tone: 'ok' }
]

export const ENERGY_TYPE_MAP = ENERGY_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const WORK_ORDER_TYPES = [
  { value: 'REPAIR', label: '报修', tone: 'info' },
  { value: 'CLEANING', label: '保洁', tone: 'ok' },
  { value: 'SECURITY', label: '安保', tone: 'warn' }
]

export const WORK_ORDER_TYPE_MAP = WORK_ORDER_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const WORK_ORDER_STATUSES = [
  { value: 'PENDING', label: '待接单', tone: 'warn' },
  { value: 'ACCEPTED', label: '已接单', tone: 'info' },
  { value: 'PROCESSING', label: '处理中', tone: 'copper' },
  { value: 'COMPLETED', label: '已完成', tone: 'ok' }
]

export const WORK_ORDER_STATUS_MAP = WORK_ORDER_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const WORK_ORDER_PRIORITIES = [
  { value: 'HIGH', label: '紧急', tone: 'danger' },
  { value: 'MEDIUM', label: '一般', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const WORK_ORDER_PRIORITY_MAP = WORK_ORDER_PRIORITIES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 工单按优先级约定响应时限（小时），用于列表超时提示
export const WORK_ORDER_SLA_HOURS = { HIGH: 4, MEDIUM: 24, LOW: 72 }
