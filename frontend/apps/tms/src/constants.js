// 丰麟云枢 · 物流运输控制塔：权限点、模块导航、状态字典与演示视角
// 字段口径以 docs/vertical-prd/contracts/logistics.openapi.yaml 为准；
// 后端已有实现使用更细的权限码，前端通过 alias 兼容两套口径。

export const TMS_PERMISSIONS = {
  TMS_READ: 'scm:tms:read',
  ORDER_WRITE: 'scm:tms:order:write',
  DISPATCH_WRITE: 'scm:tms:dispatch:write',
  DISPATCH_REASSIGN: 'scm:tms:dispatch:reassign',
  TRACK_READ: 'scm:tms:track:read',
  GEOFENCE_WRITE: 'scm:tms:geofence:write',
  FREIGHT_READ: 'scm:freight:read',
  FREIGHT_CALC: 'scm:freight:calc',
  FREIGHT_RULE_WRITE: 'scm:freight:rule:write',
  FREIGHT_RECONCILE: 'scm:freight:reconcile'
}

// 契约权限码 ← 后端已实现的细分权限码；前端只做入口收缩，不替代后端鉴权
export const PERMISSION_ALIASES = {
  [TMS_PERMISSIONS.TMS_READ]: [
    'scm:tms:read',
    'scm:tms:order:read',
    'scm:tms:dispatch:read',
    'scm:tms:vehicle:read',
    'scm:tms:shift:read',
    'scm:tms:track:read',
    'scm:tms:alert:read',
    'scm:tms:geofence:read'
  ],
  [TMS_PERMISSIONS.TRACK_READ]: ['scm:tms:track:read', 'scm:tms:alert:read'],
  [TMS_PERMISSIONS.DISPATCH_WRITE]: [
    'scm:tms:dispatch:write',
    'scm:tms:vehicle:write',
    'scm:tms:shift:write'
  ],
  [TMS_PERMISSIONS.FREIGHT_READ]: [
    'scm:freight:read',
    'scm:freight:rule:read',
    'scm:freight:calc:read',
    'scm:freight:recon:read'
  ],
  [TMS_PERMISSIONS.FREIGHT_CALC]: ['scm:freight:calc', 'scm:freight:calc:write', 'scm:freight:calc:confirm'],
  [TMS_PERMISSIONS.FREIGHT_RULE_WRITE]: [
    'scm:freight:rule:write',
    'scm:freight:rule:publish'
  ],
  [TMS_PERMISSIONS.FREIGHT_RECONCILE]: [
    'scm:freight:reconcile',
    'scm:freight:recon:write',
    'scm:freight:recon:confirm'
  ]
}

export const PERMISSION_LABELS = {
  'scm:tms:read': '查看运输订单与调度',
  'scm:tms:order:write': '受理、确认与取消运输订单',
  'scm:tms:dispatch:write': '调度派车、车辆与班次维护',
  'scm:tms:dispatch:reassign': '改派与越权放行',
  'scm:tms:track:read': '查看轨迹、围栏与温控告警',
  'scm:tms:geofence:write': '维护电子围栏',
  'scm:freight:read': '查看计费单、运价规则与对账',
  'scm:freight:calc': '执行运费计算与确认',
  'scm:freight:rule:write': '维护与发布运价规则',
  'scm:freight:reconcile': '对账差异处理与确认抛账'
}

export const MODULES = [
  {
    key: 'order',
    label: 'TMS 订单',
    icon: '单',
    permission: TMS_PERMISSIONS.TMS_READ,
    kicker: 'ORDER INTAKE',
    desc: '运输需求受理、报价试算、提交确认，确认后关联 SCM-04 运输计划与运单；TMS 不另造运单主数据。',
    tabs: [{ key: 'orders', label: '运输订单', permission: TMS_PERMISSIONS.TMS_READ }]
  },
  {
    key: 'dispatch',
    label: '调度派车',
    icon: '调',
    permission: TMS_PERMISSIONS.TMS_READ,
    kicker: 'DISPATCH BOARD',
    desc: '调度池、候选车辆评分、人工派车与改派、出车与回场，车辆与司机快照回写 SCM 运单。',
    tabs: [
      { key: 'pool', label: '调度池', permission: TMS_PERMISSIONS.TMS_READ },
      { key: 'dispatches', label: '派车单', permission: TMS_PERMISSIONS.TMS_READ },
      { key: 'fleet', label: '车辆与班次', permission: TMS_PERMISSIONS.TMS_READ }
    ]
  },
  {
    key: 'tracking',
    label: '轨迹与温控',
    icon: '控',
    permission: TMS_PERMISSIONS.TRACK_READ,
    kicker: 'TRACK & CONTROL',
    desc: 'GPS 轨迹、节点回放、电子围栏、异常告警与冷链温度曲线；运单节点仍写 SCM-04 唯一运单。',
    tabs: [
      { key: 'monitor', label: '轨迹监控', permission: TMS_PERMISSIONS.TRACK_READ },
      { key: 'geofence', label: '围栏与告警', permission: TMS_PERMISSIONS.TRACK_READ },
      { key: 'temperature', label: '温控曲线', permission: TMS_PERMISSIONS.TRACK_READ }
    ]
  },
  {
    key: 'freight',
    label: '计费对账',
    icon: '费',
    permission: TMS_PERMISSIONS.FREIGHT_READ,
    kicker: 'FREIGHT SETTLEMENT',
    desc: '运价规则、运费计算、客户/承运商双向对账与差异处理，确认后输出应收应付结算行。',
    tabs: [
      { key: 'calcs', label: '计费单', permission: TMS_PERMISSIONS.FREIGHT_READ },
      { key: 'rules', label: '运价规则', permission: TMS_PERMISSIONS.FREIGHT_READ },
      { key: 'recons', label: '对账单', permission: TMS_PERMISSIONS.FREIGHT_READ }
    ]
  }
]

export const MODULE_MAP = Object.fromEntries(MODULES.map(module => [module.key, module]))

export const ORDER_STATUS = {
  DRAFT: { label: '草稿', tone: 'muted' },
  SUBMITTED: { label: '待确认', tone: 'warn' },
  CONFIRMED: { label: '已确认', tone: 'info' },
  DISPATCHED: { label: '已派车', tone: 'info' },
  IN_TRANSIT: { label: '在途', tone: 'accent' },
  DELIVERED: { label: '已签收', tone: 'ok' },
  CLOSED: { label: '已关单', tone: 'ok' },
  CANCELLED: { label: '已取消', tone: 'danger' }
}

export const ORDER_STATUS_ORDER = [
  'DRAFT', 'SUBMITTED', 'CONFIRMED', 'DISPATCHED', 'IN_TRANSIT', 'DELIVERED', 'CLOSED', 'CANCELLED'
]

export const DISPATCH_STATUS = {
  DRAFT: { label: '待派车', tone: 'warn' },
  ASSIGNED: { label: '已派车', tone: 'info' },
  IN_PROGRESS: { label: '运输中', tone: 'accent' },
  COMPLETED: { label: '已完成', tone: 'ok' },
  CANCELLED: { label: '已取消', tone: 'danger' }
}

export const VEHICLE_STATUS = {
  AVAILABLE: { label: '可用', tone: 'ok' },
  IN_USE: { label: '在用', tone: 'accent' },
  MAINTENANCE: { label: '维保', tone: 'warn' },
  RETIRED: { label: '停用', tone: 'muted' }
}

export const SHIFT_STATUS = {
  PLANNED: { label: '计划', tone: 'info' },
  ACTIVE: { label: '执行中', tone: 'accent' },
  CLOSED: { label: '已收班', tone: 'muted' },
  CANCELLED: { label: '已取消', tone: 'danger' }
}

export const VEHICLE_TYPE = {
  VAN: '厢式货车',
  BOX_TRUCK: '厢式卡车',
  FLATBED: '平板车',
  REFRIGERATED: '冷藏车',
  CONTAINER: '集装箱车'
}

export const FREIGHT_MODE = {
  BY_WEIGHT: '按重量',
  BY_VOLUME: '按体积',
  BY_VOLUME_WEIGHT: '体积重取大',
  BY_KM: '按里程',
  BY_TRIP: '按趟',
  STAIR: '阶梯运价'
}

export const SOURCE_TYPE = {
  MANUAL: '手工建单',
  CONTRACT: '合同订单',
  CRM_ORDER: 'CRM 订单',
  EDI: 'EDI 接入'
}

export const ALERT_TYPE = {
  GEOFENCE_ENTER: '进入围栏',
  GEOFENCE_EXIT: '驶出围栏',
  GEOFENCE_RESTRICTED: '闯入禁行区',
  DEVIATION: '路线偏航',
  DWELL_OVER: '停留超时',
  GPS_LOST: 'GPS 丢失',
  TEMP_EXCURSION: '温度越界',
  DRIVING_LIMIT: '驾驶超时'
}

export const ALERT_STATUS = {
  OPEN: { label: '待处理', tone: 'danger' },
  ACKED: { label: '已响应', tone: 'warn' },
  CLOSED: { label: '已关闭', tone: 'ok' }
}

export const ALERT_SEVERITY = {
  LOW: { label: '低', tone: 'muted' },
  MEDIUM: { label: '中', tone: 'warn' },
  HIGH: { label: '高', tone: 'danger' }
}

export const FREIGHT_DIRECTION = {
  CUSTOMER: { label: '客户应收', tone: 'info' },
  CARRIER: { label: '承运商应付', tone: 'accent' }
}

export const FREIGHT_RULE_STATUS = {
  DRAFT: { label: '草稿', tone: 'muted' },
  PUBLISHED: { label: '已发布', tone: 'ok' },
  SUPERSEDED: { label: '已替代', tone: 'info' },
  DISABLED: { label: '已停用', tone: 'danger' }
}

export const FREIGHT_CALC_STATUS = {
  DRAFT: { label: '待确认', tone: 'warn' },
  CONFIRMED: { label: '已确认', tone: 'ok' },
  VOID: { label: '已作废', tone: 'muted' }
}

export const FREIGHT_RECON_STATUS = {
  DRAFT: { label: '草稿', tone: 'muted' },
  MATCHING: { label: '匹配中', tone: 'warn' },
  CONFIRMING: { label: '待确认', tone: 'info' },
  CONFIRMED: { label: '已确认', tone: 'ok' },
  DISPUTED: { label: '有争议', tone: 'danger' }
}

export const RESOLUTION = {
  OPEN: { label: '待处理', tone: 'danger' },
  ACCEPTED_PARTY: { label: '接受对方', tone: 'warn' },
  ADJUSTED_PARTY: { label: '按对方调整', tone: 'info' },
  WRITTEN_OFF: { label: '差异核销', tone: 'ok' },
  REJECTED: { label: '驳回', tone: 'danger' },
  HOLD: { label: '挂起', tone: 'muted' }
}

export const DIFF_TYPE = {
  AMOUNT_DIFF: '金额差异',
  WEIGHT_DIFF: '重量差异',
  RULE_DIFF: '规则差异',
  MISSING_IN_PARTY: '对方缺失',
  MISSING_IN_SYSTEM: '系统缺失',
  SURCHARGE_DIFF: '附加费差异'
}

export const SURCHARGE_TYPE = {
  FUEL: '燃油附加费',
  WAITING: '等待费',
  LOADING: '装货费',
  UNLOADING: '卸货费',
  MULTI_STOP: '多点停靠',
  TEMP_CONTROL: '温控费',
  OTHER: '其他'
}

export const GEOFENCE_PURPOSE = {
  PICKUP: '提货点',
  DELIVERY: '交付点',
  WAREHOUSE: '仓库',
  RESTRICTED: '禁行区',
  CUSTOM: '自定义'
}

export const PERSONAS = [
  {
    key: 'dispatcher',
    label: '调度主管',
    desc: '订单受理 + 派车 + 轨迹查看',
    permissions: [
      TMS_PERMISSIONS.TMS_READ,
      TMS_PERMISSIONS.ORDER_WRITE,
      TMS_PERMISSIONS.DISPATCH_WRITE,
      TMS_PERMISSIONS.DISPATCH_REASSIGN,
      TMS_PERMISSIONS.TRACK_READ,
      TMS_PERMISSIONS.GEOFENCE_WRITE,
      TMS_PERMISSIONS.FREIGHT_READ
    ]
  },
  {
    key: 'order',
    label: '单证员',
    desc: '接单、确认与取消，不可改派',
    permissions: [
      TMS_PERMISSIONS.TMS_READ,
      TMS_PERMISSIONS.ORDER_WRITE,
      TMS_PERMISSIONS.TRACK_READ
    ]
  },
  {
    key: 'fleet',
    label: '车队主管',
    desc: '派车改派、车辆班次与围栏',
    permissions: [
      TMS_PERMISSIONS.TMS_READ,
      TMS_PERMISSIONS.DISPATCH_WRITE,
      TMS_PERMISSIONS.DISPATCH_REASSIGN,
      TMS_PERMISSIONS.TRACK_READ,
      TMS_PERMISSIONS.GEOFENCE_WRITE
    ]
  },
  {
    key: 'freight',
    label: '运费会计',
    desc: '计费、规则与对账',
    permissions: [
      TMS_PERMISSIONS.TMS_READ,
      TMS_PERMISSIONS.TRACK_READ,
      TMS_PERMISSIONS.FREIGHT_READ,
      TMS_PERMISSIONS.FREIGHT_CALC,
      TMS_PERMISSIONS.FREIGHT_RULE_WRITE,
      TMS_PERMISSIONS.FREIGHT_RECONCILE
    ]
  },
  {
    key: 'viewer',
    label: '只读观察',
    desc: '仅查看，不执行任何写操作',
    permissions: [
      TMS_PERMISSIONS.TMS_READ,
      TMS_PERMISSIONS.TRACK_READ,
      TMS_PERMISSIONS.FREIGHT_READ
    ]
  }
]

export const ORDER_SOURCE_FILTERS = [
  { value: '', label: '全部来源' },
  ...Object.entries(SOURCE_TYPE).map(([value, label]) => ({ value, label }))
]
