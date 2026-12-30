// 权限与控制视图：按 pm:project:* / pm:task:* / pm:timesheet:* / pm:cost:* / pm:revenue:* 收缩入口与动作
// 支持三种授权写法：精确权限点、域通配（pm:cost:*）、全局通配（pm:* / *）
import { MODULES, PERSONAS, PM_PERMISSIONS } from './constants'

export { PM_PERMISSIONS }

/** 演示视角解析：未知 key 回落到项目总监，保证 mock 始终有可操作角色 */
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
 * - has(permission)：精确命中，或命中域通配 pm:<domain>:*，或命中 pm:* / *
 * - hasDomain(domain)：该域存在任意读权限入口
 */
// IAM V22 以 pm:project:read 授权任务/成本/收入的读接口，基线冻结复用 pm:project:write；
// 前端保留细粒度读权限词汇，未单独下发时回落到后端实际生效的权限点。
const PERMISSION_ALIASES = {
  'pm:task:read': ['pm:project:read'],
  'pm:cost:read': ['pm:project:read'],
  'pm:revenue:read': ['pm:project:read'],
  'pm:project:baseline': ['pm:project:write']
}

export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions.filter(Boolean) : []
  const set = new Set(values)
  const wildcards = new Set(
    values.filter(item => item === '*' || item.endsWith(':*')).map(item => item.replace(/\*$/, ''))
  )

  // 精确权限点或通配命中（不含别名），用于视图模式等「细粒度覆盖度」判定
  function granted(permission) {
    if (!permission) {
      return false
    }
    if (set.has(permission)) {
      return true
    }
    const parts = String(permission).split(':')
    // pm:cost:write → 依次回退 pm:cost: / pm: / 全量通配
    for (let index = parts.length - 1; index > 0; index -= 1) {
      if (wildcards.has(`${parts.slice(0, index).join(':')}:`)) {
        return true
      }
    }
    return wildcards.has('')
  }

  function has(permission) {
    if (!permission) {
      return false
    }
    if (granted(permission)) {
      return true
    }
    const aliases = PERMISSION_ALIASES[permission]
    return Boolean(aliases && aliases.some(item => granted(item)))
  }

  return {
    values: [...set],
    has,
    any: () => values.some(item => String(item).startsWith('pm:') || item === '*'),
    readCount: () => MODULES.filter(module => granted(module.permission)).length
  }
}

/** denied：无任何 pm:* 权限；其余按模块读权限组合派生 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  const writes = can.values.some(item => /:(write|approve|baseline)$/.test(item) || item.endsWith(':*') || item === '*')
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

/** 项目动作：新建/编辑、提交审批、立项审批、章程编辑、基线冻结 */
export function projectActionStates(project, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = project?.status || 'DRAFT'
  const editable = ['DRAFT', 'REJECTED', 'APPROVED', 'ACTIVE', 'ON_HOLD'].includes(status)
  return {
    create: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_WRITE,
      missingReason: '缺少项目维护权限 pm:project:write'
    }),
    edit: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_WRITE,
      allowed: editable && status !== 'CLOSED',
      missingReason: '缺少项目维护权限 pm:project:write',
      denyReason: '已结项项目不可编辑'
    }),
    submit: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_WRITE,
      allowed: ['DRAFT', 'REJECTED'].includes(status),
      missingReason: '缺少项目维护权限 pm:project:write',
      denyReason: '仅草稿或已驳回项目可提交立项审批'
    }),
    approve: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_APPROVE,
      allowed: status === 'PENDING_APPROVAL',
      missingReason: '缺少立项审批权限 pm:project:approve',
      denyReason: '仅待立项审批项目可执行审批'
    }),
    baseline: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_BASELINE,
      allowed: status !== 'CLOSED' && status !== 'DRAFT',
      missingReason: '缺少基线管理权限 pm:project:baseline',
      denyReason: '草稿或已结项项目不可冻结基线'
    }),
    charter: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_WRITE,
      allowed: status !== 'CLOSED',
      missingReason: '缺少项目维护权限 pm:project:write',
      denyReason: '已结项项目章程只读'
    })
  }
}

/** 任务动作：新建、编辑、推进状态 */
export function taskActionStates(task, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = task?.status || 'TODO'
  return {
    create: actionState({
      can: has,
      permission: PM_PERMISSIONS.TASK_WRITE,
      missingReason: '缺少任务维护权限 pm:task:write'
    }),
    edit: actionState({
      can: has,
      permission: PM_PERMISSIONS.TASK_WRITE,
      allowed: status !== 'DONE',
      missingReason: '缺少任务维护权限 pm:task:write',
      denyReason: '已完成任务需先回退状态才能修改'
    }),
    move: actionState({
      can: has,
      permission: PM_PERMISSIONS.TASK_WRITE,
      allowed: status !== 'DONE',
      missingReason: '缺少任务维护权限 pm:task:write',
      denyReason: '已完成任务不再推进'
    })
  }
}

/** 工时动作：填报、提交、审批、驳回 */
export function timesheetActionStates(entry, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = entry?.status || 'DRAFT'
  return {
    create: actionState({
      can: has,
      permission: PM_PERMISSIONS.TIMESHEET_WRITE,
      missingReason: '缺少工时填报权限 pm:timesheet:write'
    }),
    submit: actionState({
      can: has,
      permission: PM_PERMISSIONS.TIMESHEET_WRITE,
      allowed: status === 'DRAFT' || status === 'REJECTED',
      missingReason: '缺少工时填报权限 pm:timesheet:write',
      denyReason: '仅草稿或已驳回工时单可提交'
    }),
    approve: actionState({
      can: has,
      permission: PM_PERMISSIONS.TIMESHEET_APPROVE,
      allowed: status === 'SUBMITTED',
      missingReason: '缺少工时审批权限 pm:timesheet:approve',
      denyReason: '仅待审批工时单可审批'
    })
  }
}

/** 问题与风险动作：登记、跟进 */
export function issueActionStates(issue, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = issue?.status || 'OPEN'
  return {
    create: actionState({
      can: has,
      permission: PM_PERMISSIONS.TASK_WRITE,
      missingReason: '缺少执行维护权限 pm:task:write'
    }),
    update: actionState({
      can: has,
      permission: PM_PERMISSIONS.TASK_WRITE,
      allowed: status !== 'CLOSED',
      missingReason: '缺少执行维护权限 pm:task:write',
      denyReason: '已关闭问题不可再更新'
    })
  }
}

/** 变更请求动作：提出、审批 */
export function changeActionStates(change, { permissionSet } = {}) {
  const has = hasOf(permissionSet)
  const status = change?.status || 'PENDING'
  return {
    create: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_WRITE,
      missingReason: '缺少项目维护权限 pm:project:write'
    }),
    approve: actionState({
      can: has,
      permission: PM_PERMISSIONS.PROJECT_APPROVE,
      allowed: status === 'PENDING',
      missingReason: '缺少变更审批权限 pm:project:approve',
      denyReason: '仅待审批变更可执行审批'
    })
  }
}

/** 成本 / 收入动作 */
export function costActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    create: actionState({
      can: has,
      permission: PM_PERMISSIONS.COST_WRITE,
      missingReason: '缺少成本登记权限 pm:cost:write'
    })
  }
}

export function revenueActionStates({ permissionSet } = {}) {
  const has = hasOf(permissionSet)
  return {
    create: actionState({
      can: has,
      permission: PM_PERMISSIONS.REVENUE_WRITE,
      missingReason: '缺少收入确认权限 pm:revenue:write'
    }),
    invoice: actionState({
      can: has,
      permission: PM_PERMISSIONS.REVENUE_WRITE,
      missingReason: '缺少开票权限 pm:revenue:write'
    })
  }
}

/** 权限说明条：列出当前角色缺失的可写权限，解释入口为何隐藏/禁用 */
const PERMISSION_LABEL_FALLBACK = {
  'pm:project:write': '维护项目与章程',
  'pm:project:approve': '立项与变更审批',
  'pm:project:baseline': '冻结项目基线',
  'pm:task:write': '维护任务、问题与风险',
  'pm:timesheet:write': '填报工时',
  'pm:timesheet:approve': '工时审批',
  'pm:cost:write': '登记项目成本',
  'pm:revenue:write': '确认收入与开票'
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
