// 权限与控制视图：按 ai:forecast:* / ai:risk:read / ai:audit:* / ai:assistant:ask 收缩入口与动作
// 支持三种授权写法：精确权限点、域通配（ai:audit:*）、全局通配（ai:* / *）
import { AI_PERMISSIONS, MODULES, PERMISSION_LABELS, PERSONAS, permissionLabel } from './constants'

export function findPersona(key) {
  return PERSONAS.find(item => item.key === key) || PERSONAS[0]
}

/** 真实登录态反查最接近的演示视角，仅用于展示说明，不参与鉴权 */
export function personaByPermissions(permissions = []) {
  const values = new Set(permissions)
  if (!values.size) {
    return PERSONAS.find(item => item.key === 'none') || PERSONAS[PERSONAS.length - 1]
  }
  let best = PERSONAS[PERSONAS.length - 1]
  let bestScore = 0
  PERSONAS.forEach(persona => {
    const score = persona.permissions.filter(item => values.has(item)).length
    if (score > bestScore) {
      best = persona
      bestScore = score
    }
  })
  return best
}

/**
 * 权限集合：
 * - has(permission)：精确命中，或命中域通配 ai:<domain>:*，或命中 ai:* / *
 * - any()：是否存在任意 ai:* 权限
 */
export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions.filter(Boolean) : []
  const set = new Set(values)
  const wildcards = new Set(
    values.filter(item => item === '*' || item.endsWith(':*')).map(item => item.replace(/\*$/, ''))
  )

  function granted(permission) {
    if (!permission) {
      return false
    }
    if (set.has(permission)) {
      return true
    }
    const parts = String(permission).split(':')
    // ai:audit:review → 依次回退 ai:audit: / ai: / 全量通配
    for (let index = parts.length - 1; index > 0; index -= 1) {
      if (wildcards.has(`${parts.slice(0, index).join(':')}:`)) {
        return true
      }
    }
    return wildcards.has('')
  }

  return {
    values: [...set],
    has: granted,
    any: () => values.some(item => String(item).startsWith('ai:') || item === '*'),
    readCount: () => MODULES.filter(module => granted(module.permission)).length
  }
}

/** 页签可见性：严格按各模块 read / ask 权限点过滤 */
export function visibleModules(permissionSet) {
  return MODULES.filter(module => permissionSet.has(module.permission))
}

/** denied：无任何 ai:* 权限；其余按模块读权限组合派生 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const canRun = can.has(AI_PERMISSIONS.FORECAST_RUN)
  const canReview = can.has(AI_PERMISSIONS.AUDIT_REVIEW)
  if (can.readCount() === MODULES.length && canRun && canReview) {
    return 'full'
  }
  if (canRun || canReview) {
    return 'operator'
  }
  return 'readonly'
}

/**
 * 通用动作可用性：
 * - 缺少权限点：visible=false，reason 说明所需权限点（按钮同时禁用并展示 title）
 * - 状态不满足：visible=true, allowed=false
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

function hasOf(permissionSet) {
  return permission => (permissionSet ? permissionSet.has(permission) : false)
}

/** 预测动作：手动重算模型 */
export function forecastActionStates({ permissionSet, busy = false } = {}) {
  const has = hasOf(permissionSet)
  return {
    run: actionState({
      can: has,
      permission: AI_PERMISSIONS.FORECAST_RUN,
      allowed: !busy,
      missingReason: '缺少权限点 ai:forecast:run，无法手动重算预测模型',
      denyReason: '正在运行预测任务，请等待本次重算完成'
    })
  }
}

/** 审单动作：通过 / 退回 / 转人工 / 批量 */
export function auditActionStates({ permissionSet, ticket, selectedCount = 0, busy = false } = {}) {
  const has = hasOf(permissionSet)
  const pending = !ticket || ticket.status === 'PENDING'
  return {
    approve: actionState({
      can: has,
      permission: AI_PERMISSIONS.AUDIT_REVIEW,
      allowed: pending && !busy,
      missingReason: '缺少权限点 ai:audit:review，无法复核单据',
      denyReason: ticket ? '该单据已完成复核，不能重复处理' : '请先选择待审单据'
    }),
    return: actionState({
      can: has,
      permission: AI_PERMISSIONS.AUDIT_REVIEW,
      allowed: pending && !busy,
      missingReason: '缺少权限点 ai:audit:review，无法退回单据',
      denyReason: ticket ? '该单据已完成复核，不能重复处理' : '请先选择待审单据'
    }),
    escalate: actionState({
      can: has,
      permission: AI_PERMISSIONS.AUDIT_REVIEW,
      allowed: pending && !busy,
      missingReason: '缺少权限点 ai:audit:review，无法转人工',
      denyReason: ticket ? '该单据已完成复核，不能重复处理' : '请先选择待审单据'
    }),
    batch: actionState({
      can: has,
      permission: AI_PERMISSIONS.AUDIT_REVIEW,
      allowed: selectedCount > 0 && !busy,
      missingReason: '缺少权限点 ai:audit:review，无法批量处理',
      denyReason: '请先勾选至少一张待审单据'
    })
  }
}

/** 风险跟进：风险域仅开放读权限，跟进记录受单据状态约束 */
export function riskFollowUpState({ customer } = {}) {
  const closed = customer?.status === 'RESOLVED'
  return actionState({
    can: () => true,
    permission: AI_PERMISSIONS.RISK_READ,
    allowed: !closed,
    denyReason: '该客户风险已关闭，如需继续跟进请先重新开启风险项'
  })
}

/** 权限说明条：列出当前角色缺失的权限，解释入口为何隐藏/禁用 */
export function missingPermissionNotes(permissionSet, permissions = []) {
  const has = hasOf(permissionSet)
  return permissions
    .filter(item => !has(item))
    .map(item => ({
      permission: item,
      label: PERMISSION_LABELS[item] || permissionLabel(item)
    }))
}
