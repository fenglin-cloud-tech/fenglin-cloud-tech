// 权限校验与动作可用性：入口按权限点隐藏，状态不满足时禁用并给出原因
import {
  ASSET_ACTIONS,
  EAM_PERMISSIONS,
  FACILITY_VIEWS,
  PERSONAS,
  PERSONA_MAP,
  TABS
} from './constants'

export { EAM_PERMISSIONS }

export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions : []
  const set = new Set(values.filter(Boolean))
  return {
    values: [...set],
    has: permission => set.has(permission),
    any: () => [...set].some(item => item.startsWith('eam:'))
  }
}

/**
 * denied：无 eam:read，整个微应用拒绝访问
 * full：同时具备资产写与报废处置权限（资产管理员）
 * writer / disposer / depreciation / inventory / readonly：按权限点组合派生
 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.has(EAM_PERMISSIONS.READ)) {
    return 'denied'
  }
  if (can.has(EAM_PERMISSIONS.ASSET_WRITE) && can.has(EAM_PERMISSIONS.ASSET_DISPOSE)) {
    return 'full'
  }
  if (can.has(EAM_PERMISSIONS.ASSET_WRITE)) {
    return 'writer'
  }
  if (can.has(EAM_PERMISSIONS.ASSET_DISPOSE)) {
    return 'disposer'
  }
  if (can.has(EAM_PERMISSIONS.DEPRECIATION_RUN)) {
    return 'depreciation'
  }
  if (can.has(EAM_PERMISSIONS.INVENTORY_WRITE)) {
    return 'inventory'
  }
  return 'readonly'
}

export function findPersona(key) {
  return PERSONA_MAP[key] || PERSONAS[0]
}

export function personaByPermissions(permissions = []) {
  const mode = resolveViewMode(permissions)
  if (mode === 'full') {
    return PERSONAS[0]
  }
  if (mode === 'writer' || mode === 'disposer') {
    return PERSONAS[1]
  }
  const can = createPermissionSet(permissions)
  // 仅设施/访客权限的行政物业角色优先匹配，避免落回只读视角
  if (
    can.has(EAM_PERMISSIONS.FACILITY_WRITE) &&
    !can.has(EAM_PERMISSIONS.ASSET_WRITE) &&
    PERSONA_MAP.facility
  ) {
    return PERSONA_MAP.facility
  }
  if (mode === 'depreciation' || mode === 'inventory') {
    return PERSONAS[2]
  }
  return PERSONAS[3]
}

export function visibleFacilityViews(permissions = []) {
  const can = createPermissionSet(permissions)
  return FACILITY_VIEWS.filter(view => can.has(view.permission))
}

export function visibleTabs(permissions = []) {
  const can = createPermissionSet(permissions)
  return TABS.filter(tab => can.has(tab.permission))
}

const ALLOWED = { visible: true, allowed: true, reason: '' }

function denied(reason) {
  return { visible: true, allowed: false, reason }
}

const STATUS_TEXT = {
  IDLE: '在库',
  IN_USE: '在用',
  BORROWED: '借出',
  REPAIRING: '维修中',
  LOST: '盘亏待处置',
  DISPOSED: '已处置'
}

/**
 * 单个资产的业务动作可用性。
 * 返回 { issue: {visible, allowed, reason}, ... }，dispose 额外要求 eam:asset:dispose。
 */
export function assetActionState(asset, { can } = {}) {
  const status = asset?.status || 'IDLE'
  const has = permission => (can ? can(permission) : false)
  const permissionOf = action => ASSET_ACTIONS.find(item => item.key === action)?.permission
  const label = STATUS_TEXT[status] || status

  const missing = action => `缺少权限 ${permissionOf(action)}`
  const blocked = reason => denied(reason)

  const result = {}
  ASSET_ACTIONS.forEach(action => {
    const permitted = has(action.permission)
    if (!permitted) {
      result[action.key] = { visible: false, allowed: false, reason: missing(action.key) }
      return
    }
    if (status === 'DISPOSED') {
      result[action.key] = blocked('资产已处置，不可再办理业务')
      return
    }
    switch (action.key) {
      case 'issue':
        result[action.key] = status === 'IDLE' ? ALLOWED : blocked(`仅在库资产可领用，当前为${label}`)
        break
      case 'return':
        result[action.key] = status === 'IN_USE' ? ALLOWED : blocked(`仅在用的资产可退库，当前为${label}`)
        break
      case 'transfer':
        result[action.key] = ['IN_USE', 'IDLE'].includes(status)
          ? ALLOWED
          : blocked(`借出或维修中的资产不可调拨，当前为${label}`)
        break
      case 'borrow':
        result[action.key] = ['IN_USE', 'IDLE'].includes(status)
          ? ALLOWED
          : blocked(`仅在用或在库资产可借用，当前为${label}`)
        break
      case 'give-back':
        result[action.key] = status === 'BORROWED' ? ALLOWED : blocked('当前资产不在借出状态')
        break
      case 'repair':
        result[action.key] = status === 'REPAIRING'
          ? blocked('资产已在维修中')
          : status === 'BORROWED'
            ? blocked('借出中的资产不可发起维修，请先办理归还')
            : status === 'LOST'
              ? blocked('盘亏待处置资产不可发起维修')
              : ALLOWED
        break
      case 'dispose':
        result[action.key] = ALLOWED
        break
      default:
        result[action.key] = ALLOWED
    }
  })
  return result
}

/** 折旧计提：期间已关账或已计提时禁用执行入口 */
export function depreciationRunState({ can, periodStatus = 'OPEN', alreadyRun = false } = {}) {
  if (!(can ? can(EAM_PERMISSIONS.DEPRECIATION_RUN) : false)) {
    return { visible: false, allowed: false, reason: '缺少权限 eam:depreciation:run' }
  }
  if (periodStatus === 'CLOSED') {
    return denied('本期已关账，不可重复计提')
  }
  if (alreadyRun) {
    return denied('本期已完成计提，可在明细中查看结果')
  }
  return ALLOWED
}

/** 盘点：新建计划、录入结果与差异处理统一由 eam:inventory:write 控制 */
export function inventoryWriteState({ can, planStatus } = {}) {
  if (!(can ? can(EAM_PERMISSIONS.INVENTORY_WRITE) : false)) {
    return { visible: false, allowed: false, reason: '缺少权限 eam:inventory:write' }
  }
  if (planStatus === 'COMPLETED') {
    return denied('盘点计划已完成，不可继续录入')
  }
  return ALLOWED
}

/** 设施写操作：工位分配、会议室预约、能耗抄表、物业工单统一由 eam:facility:write 控制 */
export function facilityWriteState({ can } = {}) {
  if (!(can ? can(EAM_PERMISSIONS.FACILITY_WRITE) : false)) {
    return { visible: false, allowed: false, reason: '缺少权限 eam:facility:write' }
  }
  return ALLOWED
}

/** 会议室预约与取消：契约的 /bookings 使用独立权限点 eam:facility:book */
export function facilityBookState({ can } = {}) {
  if (!(can ? can(EAM_PERMISSIONS.FACILITY_BOOK) : false)) {
    return { visible: false, allowed: false, reason: '缺少权限 eam:facility:book' }
  }
  return ALLOWED
}

/** 单个工位的分配 / 释放可用性：状态不满足时禁用并给出原因 */
export function seatActionState(seat, { can } = {}) {
  const status = seat?.status || 'VACANT'
  const permitted = can ? can(EAM_PERMISSIONS.FACILITY_WRITE) : false
  if (!permitted) {
    const reason = '缺少权限 eam:facility:write'
    return { assign: { visible: false, allowed: false, reason }, release: { visible: false, allowed: false, reason } }
  }
  if (status === 'MAINTENANCE') {
    const reason = '工位维修停用中，暂不可分配或释放'
    return {
      assign: { visible: true, allowed: false, reason },
      release: { visible: true, allowed: false, reason }
    }
  }
  if (status === 'OCCUPIED') {
    return {
      assign: { visible: true, allowed: false, reason: '工位已分配，请先释放后再分配' },
      release: { visible: true, allowed: true, reason: '' }
    }
  }
  return {
    assign: { visible: true, allowed: true, reason: '' },
    release: { visible: true, allowed: false, reason: '仅已分配工位可释放' }
  }
}

/** 访客登记：eam:visitor:write 控制预约登记与取消 */
export function visitorWriteState({ can } = {}) {
  if (!(can ? can(EAM_PERMISSIONS.VISITOR_WRITE) : false)) {
    return { visible: false, allowed: false, reason: '缺少权限 eam:visitor:write' }
  }
  return ALLOWED
}

/** 访客审批与放行：eam:visitor:write 控制通过、驳回、入场与离场 */
export function visitorApproveState({ can } = {}) {
  if (!(can ? can(EAM_PERMISSIONS.VISITOR_APPROVE) : false)) {
    return { visible: false, allowed: false, reason: '缺少权限 eam:visitor:write' }
  }
  return ALLOWED
}

/** 访客按状态派生可用动作，页面据此隐藏或禁用按钮 */
export function visitorActionState(visitor, { can } = {}) {
  const status = visitor?.status || 'PENDING'
  const hasWrite = can ? can(EAM_PERMISSIONS.VISITOR_WRITE) : false
  const hasApprove = can ? can(EAM_PERMISSIONS.VISITOR_APPROVE) : false
  const missingApprove = '缺少权限 eam:visitor:write'
  const missingWrite = '缺少权限 eam:visitor:write'
  return {
    approve: {
      visible: hasApprove && status === 'PENDING',
      allowed: hasApprove && status === 'PENDING',
      reason: hasApprove ? '' : missingApprove
    },
    reject: {
      visible: hasApprove && status === 'PENDING',
      allowed: hasApprove && status === 'PENDING',
      reason: hasApprove ? '' : missingApprove
    },
    checkIn: {
      visible: hasApprove && status === 'APPROVED',
      allowed: hasApprove && status === 'APPROVED',
      reason: hasApprove ? '' : missingApprove
    },
    checkOut: {
      visible: hasApprove && status === 'CHECKED_IN',
      allowed: hasApprove && status === 'CHECKED_IN',
      reason: hasApprove ? '' : missingApprove
    },
    cancel: {
      visible: hasWrite && ['PENDING', 'APPROVED'].includes(status),
      allowed: hasWrite && ['PENDING', 'APPROVED'].includes(status),
      reason: hasWrite ? '' : missingWrite
    }
  }
}
