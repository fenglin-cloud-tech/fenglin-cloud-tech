// 权限与控制视图：按 mom:bom:* / mom:plan:* 收缩入口与动作
// 支持三种授权写法：精确权限点、域通配（mom:bom:*）、全局通配（mom:* / *）
import { MODULES, MOM_PERMISSIONS, PERMISSION_LABELS } from './constants'

export { MOM_PERMISSIONS }

/** 真实登录态反查最接近的演示视角，仅用于展示说明，不参与鉴权 */
export function personaByPermissions(permissions = []) {
  const values = createPermissionSet(permissions)
  const all = Object.values(MOM_PERMISSIONS)
  if (all.every(item => values.has(item))) {
    return 'manager'
  }
  if (values.has(MOM_PERMISSIONS.COST_RUN)) {
    return 'cost'
  }
  if (values.has(MOM_PERMISSIONS.QUALITY_WRITE)) {
    return 'quality'
  }
  if (values.has(MOM_PERMISSIONS.EQUIPMENT_WRITE)) {
    return 'equipment'
  }
  if (values.has(MOM_PERMISSIONS.EXEC_WRITE)) {
    return 'shopfloor'
  }
  if (values.has(MOM_PERMISSIONS.BOM_RELEASE) && values.has(MOM_PERMISSIONS.PLAN_RUN)) {
    return 'manager'
  }
  if (values.has(MOM_PERMISSIONS.BOM_RELEASE)) {
    return 'engineer'
  }
  if (values.has(MOM_PERMISSIONS.PLAN_RUN)) {
    return 'planner'
  }
  if ([MOM_PERMISSIONS.BOM_READ, MOM_PERMISSIONS.PLAN_READ,
    MOM_PERMISSIONS.EXEC_READ, MOM_PERMISSIONS.QUALITY_READ,
    MOM_PERMISSIONS.EQUIPMENT_READ, MOM_PERMISSIONS.COST_READ].some(item => values.has(item))) {
    return 'viewer'
  }
  return 'denied'
}

/**
 * 权限集合：
 * - has(permission)：精确命中，或命中域通配 mom:<domain>:*，或命中 mom:* / *
 * - readCount：已授权的顶层页签数量
 */
export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions.filter(Boolean) : []
  const set = new Set(values)
  const wildcards = new Set(
    values
      .filter(item => item === '*' || String(item).endsWith(':*'))
      .map(item => String(item).replace(/\*$/, ''))
  )

  function granted(permission) {
    if (!permission) {
      return false
    }
    if (set.has(permission)) {
      return true
    }
    const parts = String(permission).split(':')
    // mom:plan:run → 依次回退 mom:plan: / mom: / 全量通配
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
    any: () => values.some(item => String(item).startsWith('mom:') || item === '*'),
    readCount: () => MODULES.filter(module => granted(module.permission)).length
  }
}

/** denied：无任何 mom:* 权限；其余按读写组合派生 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const writes = can.values.some(item => /:(write|release|run)$/.test(item) || item.endsWith(':*') || item === '*')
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

/** BOM 动作：发布版本、发起 ECN */
export function bomActionStates(bom, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = bom?.status || 'DRAFT'
  return {
    release: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_RELEASE,
      allowed: status === 'DRAFT',
      missingReason: '缺少版本发布权限 mom:bom:release',
      denyReason: status === 'RELEASED' ? '当前版本已发布生效' : '已停用 BOM 不可发布'
    }),
    ecn: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_WRITE,
      allowed: status !== 'INACTIVE',
      missingReason: '缺少 BOM 维护权限 mom:bom:write',
      denyReason: '已停用 BOM 不可发起变更'
    })
  }
}

/** ECN 动作：发起、审批、驳回 */
export function ecnActionStates(ecn, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = ecn?.status || 'DRAFT'
  return {
    create: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_WRITE,
      missingReason: '缺少 BOM 维护权限 mom:bom:write'
    }),
    submit: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_WRITE,
      allowed: status === 'DRAFT',
      missingReason: '缺少 BOM 维护权限 mom:bom:write',
      denyReason: '仅草稿 ECN 可提交审批'
    }),
    approve: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_RELEASE,
      allowed: status === 'PENDING',
      missingReason: '缺少 ECN 审批权限 mom:bom:release',
      denyReason: '仅待审批 ECN 可执行审批'
    }),
    reject: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_RELEASE,
      allowed: status === 'PENDING',
      missingReason: '缺少 ECN 审批权限 mom:bom:release',
      denyReason: '仅待审批 ECN 可驳回'
    }),
    apply: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_RELEASE,
      allowed: status === 'APPROVED',
      missingReason: '缺少 ECN 生效权限 mom:bom:release',
      denyReason: '仅审批通过的 ECN 可生效'
    })
  }
}

/** 工艺路线动作：编辑工序参数、发布路线 */
export function routingActionStates(route, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = route?.status || 'DRAFT'
  return {
    edit: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_WRITE,
      allowed: status === 'DRAFT',
      missingReason: '缺少工艺维护权限 mom:bom:write',
      denyReason: '只有草稿工艺路线可以修改（已发布版本请先新建草稿版本）'
    }),
    release: actionState({
      can: has,
      permission: MOM_PERMISSIONS.BOM_RELEASE,
      allowed: status === 'DRAFT',
      missingReason: '缺少版本发布权限 mom:bom:release',
      denyReason: '当前工艺路线已发布或已停用'
    })
  }
}

/** MPS 动作：新建、编辑、确认 */
export function mpsActionStates(row, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = row?.status || 'DRAFT'
  return {
    create: actionState({
      can: has,
      permission: MOM_PERMISSIONS.PLAN_WRITE,
      missingReason: '缺少主计划维护权限 mom:plan:write'
    }),
    edit: actionState({
      can: has,
      permission: MOM_PERMISSIONS.PLAN_WRITE,
      allowed: status !== 'CLOSED',
      missingReason: '缺少主计划维护权限 mom:plan:write',
      denyReason: '已关闭计划不可编辑'
    }),
    confirm: actionState({
      can: has,
      permission: MOM_PERMISSIONS.PLAN_WRITE,
      allowed: status === 'DRAFT',
      missingReason: '缺少主计划维护权限 mom:plan:write',
      denyReason: '仅草稿计划可确认'
    })
  }
}

/** MRP / APS 动作：需要运行权限 */
export function runActionState({ permissionSet, permission, label }) {
  const has = hasOf(permissionSet)
  return actionState({
    can: has,
    permission,
    missingReason: `缺少${label}权限 ${permission}`
  })
}

/** 工单动作：下达 */
export function workOrderActionStates(order, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = order?.status || 'PLANNED'
  return {
    release: actionState({
      can: has,
      permission: MOM_PERMISSIONS.PLAN_WRITE,
      allowed: status === 'PLANNED',
      missingReason: '缺少工单下达权限 mom:plan:write',
      denyReason: status === 'DONE' ? '已完工工单无需下达' : '该工单已下达'
    })
  }
}

/** 车间执行动作：派工、报工、安灯上报与处理 */
export function executionActionStates(task, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = task?.status || 'PENDING'
  return {
    dispatch: actionState({
      can: has,
      permission: MOM_PERMISSIONS.EXEC_WRITE,
      allowed: status === 'PENDING',
      missingReason: '缺少车间执行权限 mom:execution:write',
      denyReason: status === 'DONE' ? '已完工任务无需派工' : '该任务已派工'
    }),
    report: actionState({
      // 契约报工权限点为 mom:execution:report，写权限同时放行以兼容演示角色
      can: () => has(MOM_PERMISSIONS.EXEC_REPORT) || has(MOM_PERMISSIONS.EXEC_WRITE),
      permission: MOM_PERMISSIONS.EXEC_REPORT,
      allowed: ['DISPATCHED', 'IN_PROGRESS'].includes(status),
      missingReason: '缺少车间报工权限 mom:execution:report',
      denyReason: status === 'PENDING' ? '请先完成派工再报工' : '已完工任务不可继续报工'
    }),
    andon: actionState({
      can: has,
      permission: MOM_PERMISSIONS.EXEC_WRITE,
      missingReason: '缺少安灯上报权限 mom:execution:write'
    })
  }
}

/** 安灯动作：响应与关闭 */
export function andonActionStates(andon, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = andon?.status || 'OPEN'
  return {
    ack: actionState({
      can: has,
      permission: MOM_PERMISSIONS.EXEC_WRITE,
      allowed: status === 'OPEN',
      missingReason: '缺少安灯处理权限 mom:execution:write',
      denyReason: '该异常已被响应'
    }),
    close: actionState({
      can: has,
      permission: MOM_PERMISSIONS.EXEC_WRITE,
      allowed: ['OPEN', 'ACK'].includes(status),
      missingReason: '缺少安灯处理权限 mom:execution:write',
      denyReason: '该异常已关闭'
    })
  }
}

/** 质量动作：检验判定与 NCR / 8D 推进 */
export function qualityActionStates(row, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = row?.status || 'PENDING'
  return {
    judge: actionState({
      // 契约检验判定权限点为 mom:quality:inspect，写权限同时放行以兼容演示角色
      can: () => has(MOM_PERMISSIONS.QUALITY_INSPECT) || has(MOM_PERMISSIONS.QUALITY_WRITE),
      permission: MOM_PERMISSIONS.QUALITY_INSPECT,
      allowed: status === 'PENDING',
      missingReason: '缺少质量判定权限 mom:quality:inspect 或 mom:quality:write',
      denyReason: '该检验单已完成判定'
    }),
    createNcr: actionState({
      can: has,
      permission: MOM_PERMISSIONS.QUALITY_WRITE,
      missingReason: '缺少 NCR 发起权限 mom:quality:write'
    }),
    advance: actionState({
      can: has,
      permission: MOM_PERMISSIONS.QUALITY_WRITE,
      allowed: status !== 'CLOSED',
      missingReason: '缺少 8D 推进权限 mom:quality:write',
      denyReason: 'NCR 已关闭'
    })
  }
}

/** 设备与 TPM 动作：点检执行、报修、完工与备件领用 */
export function equipmentActionStates(row, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = row?.status || 'PENDING'
  return {
    execute: actionState({
      // 契约点检回填权限点为 mom:equipment:maintain，写权限同时放行以兼容演示角色
      can: () => has(MOM_PERMISSIONS.EQUIPMENT_MAINTAIN) || has(MOM_PERMISSIONS.EQUIPMENT_WRITE),
      permission: MOM_PERMISSIONS.EQUIPMENT_MAINTAIN,
      allowed: ['PENDING', 'OVERDUE'].includes(status),
      missingReason: '缺少设备维护权限 mom:equipment:maintain',
      denyReason: '本期计划已完成'
    }),
    createRepair: actionState({
      can: has,
      permission: MOM_PERMISSIONS.EQUIPMENT_WRITE,
      missingReason: '缺少设备报修权限 mom:equipment:write'
    }),
    closeRepair: actionState({
      can: () => has(MOM_PERMISSIONS.EQUIPMENT_MAINTAIN) || has(MOM_PERMISSIONS.EQUIPMENT_WRITE),
      permission: MOM_PERMISSIONS.EQUIPMENT_MAINTAIN,
      allowed: status !== 'DONE',
      missingReason: '缺少维修完工权限 mom:equipment:maintain',
      denyReason: '该维修工单已完工'
    }),
    issueSpare: actionState({
      can: () => has(MOM_PERMISSIONS.EQUIPMENT_MAINTAIN) || has(MOM_PERMISSIONS.EQUIPMENT_WRITE),
      permission: MOM_PERMISSIONS.EQUIPMENT_MAINTAIN,
      missingReason: '缺少备件领用权限 mom:equipment:maintain'
    })
  }
}

/** 权限说明条：列出当前角色缺失的可写权限，解释入口为何隐藏/禁用 */
export function missingPermissionNotes(permissionSet, permissions = []) {
  const has = hasOf(permissionSet)
  return permissions
    .filter(item => !has(item))
    .map(item => ({
      permission: item,
      label: PERMISSION_LABELS[item] || item
    }))
}
