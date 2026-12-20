// 权限与控制视图：按 bi:dashboard:* / bi:report:* / bi:metric:* / bi:asset:read 收缩入口与动作
// 支持三种授权写法：精确权限点、域通配（bi:report:*）、全局通配（bi:* / *）
import { MODULES, PERSONAS, PERMISSION_LABELS, permissionLabel } from './constants'

export function findPersona(key) {
  return PERSONAS.find(item => item.key === key) || PERSONAS[0]
}

/** 真实登录态反查最接近的演示视角，仅用于展示说明，不参与鉴权 */
export function personaByPermissions(permissions = []) {
  const values = new Set(permissions)
  let best = PERSONAS[PERSONAS.length - 1]
  let bestScore = -1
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
 * - has(permission)：精确命中，或命中域通配 bi:<domain>:*，或命中 bi:* / *
 * - hasDomain(domain)：该域存在任意读权限入口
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
    // bi:report:export → 依次回退 bi:report: / bi: / 全量通配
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
    any: () => values.some(item => String(item).startsWith('bi:') || item === '*'),
    readCount: () => MODULES.filter(module => granted(module.permission)).length
  }
}

/** denied：无任何 bi:* 权限；其余按模块读权限组合派生 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const writes = can.values.some(item => /:(write|publish)$/.test(item) || item.endsWith(':*') || item === '*')
  if (can.readCount() === MODULES.length && writes) {
    return 'full'
  }
  if (writes) {
    return 'operator'
  }
  return 'readonly'
}

/**
 * 通用动作可用性：
 * - 缺少权限点：visible=false（入口不渲染，配合权限说明条告知原因）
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

/** 驾驶舱动作：刷新、发布 */
export function dashboardActionStates(dashboard, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = dashboard?.status || 'DRAFT'
  return {
    refresh: actionState({
      can: has,
      permission: 'bi:dashboard:write',
      missingReason: '缺少驾驶舱维护权限 bi:dashboard:write，无法刷新数据'
    }),
    publish: actionState({
      can: has,
      permission: 'bi:dashboard:publish',
      allowed: status !== 'PUBLISHED',
      missingReason: '缺少驾驶舱发布权限 bi:dashboard:publish',
      denyReason: '驾驶舱已发布，如需更新请先回到草稿版本'
    })
  }
}

/** 自助分析动作：保存、导出、订阅
 * 导出与订阅复用契约已有的读/写权限点（bi.yaml 未单列 export/subscribe 权限）。
 */
export function reportActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    save: actionState({
      can: has,
      permission: 'bi:report:write',
      missingReason: '缺少报表保存权限 bi:report:write'
    }),
    export: actionState({
      can: has,
      permission: 'bi:report:read',
      missingReason: '缺少报表读取权限 bi:report:read，无法导出'
    }),
    subscribe: actionState({
      can: has,
      permission: 'bi:report:write',
      missingReason: '缺少定时报表订阅权限 bi:report:write'
    })
  }
}

/** 指标动作：登记新版本 */
export function metricActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    edit: actionState({
      can: has,
      permission: 'bi:metric:write',
      missingReason: '缺少指标维护权限 bi:metric:write'
    })
  }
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
