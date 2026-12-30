// 权限与控制视图：按 crm:retail / crm:pos / crm:promo / crm:omni / crm:inventory 收缩入口与动作
// 支持精确权限点、域通配（crm:pos:*）与全局通配（crm:* / *）
import { POS_PERMISSIONS, MODULES, PERSONAS } from './constants'

export { POS_PERMISSIONS }

export function findPersona(key) {
  return PERSONAS.find(item => item.key === key) || PERSONAS[0]
}

/** 真实登录态反查最接近的演示视角，仅用于展示说明，不参与鉴权 */
export function personaByPermissions(permissions = []) {
  const values = new Set(permissions)
  let best = PERSONAS[PERSONAS.length - 1]
  let bestScore = -Infinity
  PERSONAS.forEach(persona => {
    const matched = persona.permissions.filter(item => values.has(item)).length
    // 命中数优先，其次选择多余权限更少的视角，避免拥有全部权限的管理员被判定为收银员
    const score = matched * 100 - (persona.permissions.length - matched)
    if (score > bestScore) {
      best = persona
      bestScore = score
    }
  })
  return best
}

export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions.filter(Boolean) : []
  const set = new Set(values)
  const wildcards = new Set(
    values.filter(item => item === '*' || item.endsWith(':*')).map(item => item.replace(/\*$/, ''))
  )

  function has(permission) {
    if (!permission) {
      return false
    }
    if (set.has(permission)) {
      return true
    }
    const parts = String(permission).split(':')
    for (let index = parts.length - 1; index > 0; index -= 1) {
      if (wildcards.has(`${parts.slice(0, index).join(':')}:`)) {
        return true
      }
    }
    return wildcards.has('')
  }

  return {
    values: [...set],
    has,
    any: () => values.some(item => String(item).startsWith('crm:') || item === '*'),
    readCount: () => MODULES.filter(module => has(module.permission)).length
  }
}

export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const writes = can.values.some(item =>
    /:(write|checkout|refund|shift|dayclose|split|fulfill|reconcile)$/.test(item)
    || item.endsWith(':*') || item === '*')
  if (can.readCount() === MODULES.length && writes) {
    return 'full'
  }
  return writes ? 'operator' : 'readonly'
}

/**
 * 通用动作可用性：
 * - 缺少权限点：visible=false（入口不渲染）
 * - 状态不满足：visible=true, allowed=false（按钮禁用并展示原因）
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

function hasOf(permissionSet, can) {
  return permission => (permissionSet ? permissionSet.has(permission) : Boolean(can?.(permission)))
}

/** 收银动作：开班、交班、日结、开单、收款、退货 */
export function cashierActionStates({ shift, order, register, permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const shiftStatus = shift?.status || ''
  const orderStatus = order?.status || ''
  const registerActive = !register || register.status === 'ACTIVE'
  return {
    openShift: actionState({
      can: has,
      permission: POS_PERMISSIONS.RETAIL_WRITE,
      allowed: Boolean(register) && registerActive && shiftStatus !== 'OPEN',
      missingReason: '缺少开班权限 crm:retail:write',
      denyReason: !register ? '请先选择收银台' : (!registerActive ? '收银台已停用，不可开班' : '该收银台已有当班班次')
    }),
    closeShift: actionState({
      can: has,
      permission: POS_PERMISSIONS.POS_SHIFT,
      allowed: shiftStatus === 'OPEN',
      missingReason: '缺少交班权限 crm:pos:shift',
      denyReason: '仅当班中的班次可交班'
    }),
    dayclose: actionState({
      can: has,
      permission: POS_PERMISSIONS.POS_DAYCLOSE,
      missingReason: '缺少日结权限 crm:pos:dayclose'
    }),
    createOrder: actionState({
      can: has,
      permission: POS_PERMISSIONS.POS_WRITE,
      missingReason: '缺少开单权限 crm:pos:write'
    }),
    checkout: actionState({
      can: has,
      permission: POS_PERMISSIONS.POS_CHECKOUT,
      allowed: orderStatus === 'PENDING_PAYMENT',
      missingReason: '缺少收款权限 crm:pos:checkout',
      denyReason: '仅待支付订单可收款'
    }),
    refund: actionState({
      can: has,
      permission: POS_PERMISSIONS.POS_REFUND,
      allowed: ['PAID', 'PARTIALLY_REFUNDED'].includes(orderStatus),
      missingReason: '缺少退货权限 crm:pos:refund',
      denyReason: '仅已支付或部分退货订单可发起退货'
    })
  }
}

/** 促销动作：新建草稿、发布 */
export function promoActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    create: actionState({
      can: has,
      permission: POS_PERMISSIONS.PROMO_WRITE,
      missingReason: '缺少促销维护权限 crm:promo:write'
    }),
    publish: actionState({
      can: has,
      permission: POS_PERMISSIONS.PROMO_WRITE,
      missingReason: '缺少促销发布权限 crm:promo:write'
    })
  }
}

/** 全渠道动作：接单、路由、拆单、发货、自提备货与核销 */
export function omniActionStates(order = {}, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = order?.status || ''
  // 路由/拆单后履约单挂在 splits 下，兼容接口偶发返回顶层 fulfillments 的情况
  const fulfillments = Array.isArray(order?.fulfillments) && order.fulfillments.length
    ? order.fulfillments
    : (Array.isArray(order?.splits)
        ? order.splits.flatMap(split => split.fulfillments || [])
        : [])
  const hasReserved = fulfillments.some(item => item.status === 'RESERVED' && item.type !== 'PICKUP')
  const hasReservedPickup = fulfillments.some(item => item.type === 'PICKUP' && item.status === 'RESERVED')
  return {
    accept: actionState({
      can: has,
      permission: POS_PERMISSIONS.OMNI_WRITE,
      missingReason: '缺少全渠道接入权限 crm:omni:write'
    }),
    route: actionState({
      can: has,
      permission: POS_PERMISSIONS.OMNI_WRITE,
      allowed: status === 'ACCEPTED',
      missingReason: '缺少全渠道路由权限 crm:omni:write',
      denyReason: '仅已接单订单可路由锁库'
    }),
    split: actionState({
      can: has,
      permission: POS_PERMISSIONS.OMNI_SPLIT,
      allowed: status === 'ACCEPTED',
      missingReason: '缺少拆单权限 crm:omni:split',
      denyReason: '仅已接单订单可拆单'
    }),
    ship: actionState({
      can: has,
      permission: POS_PERMISSIONS.OMNI_FULFILL,
      allowed: hasReserved,
      missingReason: '缺少履约发货权限 crm:omni:fulfill',
      denyReason: '当前没有待发货的履约单'
    }),
    readyPickup: actionState({
      can: has,
      permission: POS_PERMISSIONS.OMNI_FULFILL,
      allowed: hasReservedPickup,
      missingReason: '缺少履约发货权限 crm:omni:fulfill',
      denyReason: '当前没有待备货的自提履约单'
    }),
    verify: actionState({
      can: has,
      permission: POS_PERMISSIONS.OMNI_FULFILL,
      missingReason: '缺少自提核销权限 crm:omni:fulfill'
    })
  }
}

/** 库存动作：调整库存、创建对账、确认回写 */
export function stockActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    adjust: actionState({
      can: has,
      permission: POS_PERMISSIONS.INVENTORY_WRITE,
      missingReason: '缺少库存维护权限 crm:inventory:write'
    }),
    reconcile: actionState({
      can: has,
      permission: POS_PERMISSIONS.INVENTORY_RECONCILE,
      missingReason: '缺少库存对账权限 crm:inventory:reconcile'
    }),
    confirm: actionState({
      can: has,
      permission: POS_PERMISSIONS.INVENTORY_RECONCILE,
      missingReason: '缺少库存对账确认权限 crm:inventory:reconcile'
    })
  }
}

/** 门店与收银台动作：新建门店、新增收银台 */
export function retailActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    createStore: actionState({
      can: has,
      permission: POS_PERMISSIONS.RETAIL_WRITE,
      missingReason: '缺少门店维护权限 crm:retail:write'
    }),
    createRegister: actionState({
      can: has,
      permission: POS_PERMISSIONS.RETAIL_WRITE,
      missingReason: '缺少收银台维护权限 crm:retail:write'
    })
  }
}

const PERMISSION_LABEL_FALLBACK = {
  'crm:retail:write': '维护门店、收银台与开班',
  'crm:pos:write': '扫码开单与离线补传',
  'crm:pos:checkout': '聚合支付收款',
  'crm:pos:refund': '退货冲正',
  'crm:pos:shift': '交班与现金清点',
  'crm:pos:dayclose': '门店日结',
  'crm:promo:write': '创建与发布促销活动',
  'crm:omni:write': '接入与路由全渠道订单',
  'crm:omni:split': '多门店拆单',
  'crm:omni:fulfill': '履约发货与自提核销',
  'crm:inventory:write': '调整门店库存',
  'crm:inventory:reconcile': '渠道库存对账与确认'
}

export function missingPermissionNotes(permissionSet, permissions = []) {
  const has = hasOf(permissionSet)
  return permissions
    .filter(item => !has(item))
    .map(item => ({
      permission: item,
      label: PERMISSION_LABEL_FALLBACK[item] || item
    }))
}
