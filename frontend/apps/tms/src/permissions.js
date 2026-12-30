// 权限与视图模式：按契约权限码收缩入口，兼容后端细分权限码
import { PERMISSION_ALIASES, PERSONAS, TMS_PERMISSIONS } from './constants'

export { TMS_PERMISSIONS }

export function findPersona(key) {
  return PERSONAS.find(item => item.key === key) || PERSONAS[0]
}

export function personaByPermissions(permissions = []) {
  const set = new Set(permissions)
  let best = PERSONAS[PERSONAS.length - 1]
  let bestScore = -1
  PERSONAS.forEach(persona => {
    const score = persona.permissions.filter(item => set.has(item)).length
    if (score > bestScore) {
      best = persona
      bestScore = score
    }
  })
  return best
}

/**
 * 权限集合：has(契约权限码) 时同时检查后端细分权限码别名。
 * 例：has('scm:tms:read') 在仅有 scm:tms:order:read 的真实会话中同样成立。
 */
export function createPermissionSet(permissions = []) {
  const values = new Set((Array.isArray(permissions) ? permissions : []).filter(Boolean))
  function has(permission) {
    if (!permission) {
      return true
    }
    if (values.has(permission)) {
      return true
    }
    return (PERMISSION_ALIASES[permission] || []).some(item => values.has(item))
  }
  return {
    values: [...values],
    has,
    any: () => [...values].some(item => item.startsWith('scm:tms:') || item.startsWith('scm:freight:'))
  }
}

export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const moduleCount = [
    can.has(TMS_PERMISSIONS.TMS_READ),
    can.has(TMS_PERMISSIONS.TRACK_READ),
    can.has(TMS_PERMISSIONS.FREIGHT_READ)
  ].filter(Boolean).length
  const writes = can.values.some(item =>
    /:(write|reassign|calc|reconcile)$/.test(item) && !item.endsWith(':read'))
  if (moduleCount === 3 && writes) {
    return 'full'
  }
  if (writes) {
    return 'operator'
  }
  return 'readonly'
}

/**
 * 动作可见性：
 * - 缺少权限：visible=false，入口不渲染；
 * - 状态不满足：visible=true / allowed=false，按钮禁用并说明原因。
 */
export function actionState({
  can,
  permission,
  allowed = true,
  missingReason = '',
  denyReason = ''
} = {}) {
  const granted = typeof can === 'function' ? can(permission) : true
  if (!granted) {
    return { visible: false, allowed: false, reason: missingReason || `缺少权限 ${permission}` }
  }
  if (!allowed) {
    return { visible: true, allowed: false, reason: denyReason }
  }
  return { visible: true, allowed: true, reason: '' }
}

export function orderActionStates(order, { can } = {}) {
  const status = order?.status || 'DRAFT'
  const has = permission => (typeof can === 'function' ? can(permission) : false)
  return {
    submit: actionState({
      can: has,
      permission: TMS_PERMISSIONS.ORDER_WRITE,
      allowed: status === 'DRAFT',
      missingReason: '缺少订单维护权限 scm:tms:order:write',
      denyReason: '仅草稿订单可提交确认'
    }),
    confirm: actionState({
      can: has,
      permission: TMS_PERMISSIONS.ORDER_WRITE,
      allowed: ['DRAFT', 'SUBMITTED'].includes(status),
      missingReason: '缺少订单维护权限 scm:tms:order:write',
      denyReason: '仅草稿或待确认订单可确认'
    }),
    cancel: actionState({
      can: has,
      permission: TMS_PERMISSIONS.ORDER_WRITE,
      allowed: ['DRAFT', 'SUBMITTED', 'CONFIRMED'].includes(status),
      missingReason: '缺少订单维护权限 scm:tms:order:write',
      denyReason: '已派车及之后状态不可取消，请走异常/改派流程'
    }),
    split: actionState({
      can: has,
      permission: TMS_PERMISSIONS.ORDER_WRITE,
      allowed: ['DRAFT', 'SUBMITTED', 'CONFIRMED'].includes(status),
      missingReason: '缺少订单维护权限 scm:tms:order:write',
      denyReason: '当前状态不可拆单'
    }),
    resync: actionState({
      can: has,
      permission: TMS_PERMISSIONS.ORDER_WRITE,
      allowed: Boolean(order?.shipmentId),
      missingReason: '缺少订单维护权限 scm:tms:order:write',
      denyReason: '尚未关联 SCM 运单，无需同步'
    })
  }
}

export function dispatchActionStates(dispatch, { can } = {}) {
  const status = dispatch?.status || 'DRAFT'
  const has = permission => (typeof can === 'function' ? can(permission) : false)
  return {
    assign: actionState({
      can: has,
      permission: TMS_PERMISSIONS.DISPATCH_WRITE,
      allowed: ['DRAFT', 'ASSIGNED'].includes(status),
      missingReason: '缺少调度派车权限 scm:tms:dispatch:write',
      denyReason: '仅待派车或已派车状态可调整车辆/司机'
    }),
    reassign: actionState({
      can: has,
      permission: TMS_PERMISSIONS.DISPATCH_REASSIGN,
      allowed: ['DRAFT', 'ASSIGNED', 'IN_PROGRESS'].includes(status),
      missingReason: '缺少改派权限 scm:tms:dispatch:reassign',
      denyReason: '已完成或已取消的派车单不可改派'
    }),
    start: actionState({
      can: has,
      permission: TMS_PERMISSIONS.DISPATCH_WRITE,
      allowed: status === 'ASSIGNED',
      missingReason: '缺少调度派车权限 scm:tms:dispatch:write',
      denyReason: '仅已派车状态可出车'
    }),
    complete: actionState({
      can: has,
      permission: TMS_PERMISSIONS.DISPATCH_WRITE,
      allowed: status === 'IN_PROGRESS',
      missingReason: '缺少调度派车权限 scm:tms:dispatch:write',
      denyReason: '仅运输中派车单可回场完结'
    }),
    cancel: actionState({
      can: has,
      permission: TMS_PERMISSIONS.DISPATCH_WRITE,
      allowed: ['DRAFT', 'ASSIGNED'].includes(status),
      missingReason: '缺少调度派车权限 scm:tms:dispatch:write',
      denyReason: '运输中及之后状态不可取消'
    })
  }
}
