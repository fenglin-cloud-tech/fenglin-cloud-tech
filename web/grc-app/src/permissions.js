// 权限校验与动作可用性：入口按权限点隐藏，状态不满足时禁用并给出原因
import {
  AUDIT_PLAN_STATUS_MAP,
  CONTRACT_ACTIONS,
  GRC_PERMISSIONS,
  LEGAL_CASE_STAGE_FLOW,
  LEGAL_CASE_STAGE_MAP,
  PERMISSION_LABELS,
  PERSONAS,
  PERSONA_MAP,
  TABS
} from './constants'
import { daysUntil } from './format'

export { GRC_PERMISSIONS }

/**
 * 权限集合：
 * - has(permission)：精确命中，或命中域通配 grc:legal:* / grc:audit:* / grc:* / *
 * - 具备写权限时同时视为具备同域读权限（后端仍会二次校验）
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
    for (let index = parts.length - 1; index > 0; index -= 1) {
      if (wildcards.has(`${parts.slice(0, index).join(':')}:`)) {
        return true
      }
    }
    if (wildcards.has('')) {
      return true
    }
    if (String(permission).endsWith(':read')) {
      return granted(permission.replace(/:read$/, ':write'))
    }
    return false
  }

  return {
    values: [...set],
    has: granted,
    any: () => values.some(item => String(item).startsWith('grc:') || item === '*')
  }
}

/**
 * denied：无合同、法务或审计任一读取权限，整个微应用拒绝访问
 * full：合同全生命周期 + 法务 + 审计读写全覆盖（合同管理员）
 * legal / audit：仅法务或仅审计角色
 * owner / archive / readonly：按合同权限点组合派生
 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  const contractRead = can.has(GRC_PERMISSIONS.READ)
  const legalRead = can.has(GRC_PERMISSIONS.LEGAL_READ)
  const auditRead = can.has(GRC_PERMISSIONS.AUDIT_READ)
  if (!contractRead && !legalRead && !auditRead) {
    return 'denied'
  }
  if (
    contractRead &&
    can.has(GRC_PERMISSIONS.CONTRACT_WRITE) &&
    can.has(GRC_PERMISSIONS.CONTRACT_APPROVE) &&
    can.has(GRC_PERMISSIONS.CONTRACT_SIGN) &&
    can.has(GRC_PERMISSIONS.CONTRACT_ARCHIVE) &&
    legalRead &&
    auditRead
  ) {
    return 'full'
  }
  if (!contractRead && legalRead && !auditRead) {
    return 'legal'
  }
  if (!contractRead && auditRead && !legalRead) {
    return 'audit'
  }
  if (can.has(GRC_PERMISSIONS.CONTRACT_APPROVE) || can.has(GRC_PERMISSIONS.CONTRACT_SIGN)) {
    return 'legal'
  }
  if (can.has(GRC_PERMISSIONS.CONTRACT_ARCHIVE)) {
    return 'archive'
  }
  if (can.has(GRC_PERMISSIONS.CONTRACT_WRITE)) {
    return 'owner'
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
  if (mode === 'owner') {
    return PERSONAS[1]
  }
  if (mode === 'legal') {
    return PERSONAS[2]
  }
  if (mode === 'audit') {
    return PERSONAS[3]
  }
  return PERSONAS[4]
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
  DRAFT: '草稿',
  PENDING_APPROVAL: '待审批',
  APPROVED: '待签署',
  ACTIVE: '执行中',
  RENEWED: '已续签',
  EXPIRED: '已到期',
  TERMINATED: '已终止',
  ARCHIVED: '已归档',
  REJECTED: '已驳回'
}

/** 合同在 30 天内到期（仍处于执行中） */
export function isExpiring(contract, windowDays = 30) {
  if (!contract || contract.status !== 'ACTIVE') {
    return false
  }
  const days = daysUntil(contract.expireDate)
  return days !== null && days >= 0 && days <= windowDays
}

export function isEditable(contract) {
  return Boolean(contract) && ['DRAFT', 'REJECTED'].includes(contract.status)
}

/**
 * 单个合同的业务动作可用性。
 * 返回 { submit: {visible, allowed, reason}, ... }；无权限时 visible=false。
 */
export function contractActionState(contract, { can } = {}) {
  const status = contract?.status || 'DRAFT'
  const has = permission => (can ? can(permission) : false)
  const permissionOf = action => CONTRACT_ACTIONS.find(item => item.key === action)?.permission
  const label = STATUS_TEXT[status] || status

  const missing = action => `缺少权限 ${permissionOf(action)}`
  const blocked = reason => denied(reason)

  const result = {}
  CONTRACT_ACTIONS.forEach(action => {
    if (!has(action.permission)) {
      result[action.key] = { visible: false, allowed: false, reason: missing(action.key) }
      return
    }
    if (status === 'ARCHIVED') {
      result[action.key] = blocked('合同已归档，不可再办理业务')
      return
    }
    switch (action.key) {
      case 'submit':
        result[action.key] = ['DRAFT', 'REJECTED'].includes(status)
          ? ALLOWED
          : blocked(`仅草稿或已驳回合同可提交审批，当前为${label}`)
        break
      case 'approve':
        result[action.key] =
          status === 'PENDING_APPROVAL' ? ALLOWED : blocked(`仅待审批合同可审批，当前为${label}`)
        break
      case 'sign':
        result[action.key] =
          status === 'APPROVED' ? ALLOWED : blocked(`仅待签署合同可签署，当前为${label}`)
        break
      case 'change':
        result[action.key] =
          status === 'ACTIVE' ? ALLOWED : blocked(`仅执行中的合同可变更，当前为${label}`)
        break
      case 'renew':
        result[action.key] = ['ACTIVE', 'EXPIRED'].includes(status)
          ? ALLOWED
          : blocked(`仅执行中或已到期合同可续签，当前为${label}`)
        break
      case 'terminate':
        result[action.key] = ['ACTIVE', 'APPROVED'].includes(status)
          ? ALLOWED
          : blocked(`仅执行中或待签署合同可终止，当前为${label}`)
        break
      case 'archive':
        result[action.key] = ['ACTIVE', 'RENEWED', 'EXPIRED', 'TERMINATED'].includes(status)
          ? ALLOWED
          : blocked(`仅执行中、已续签、已到期或已终止合同可归档，当前为${label}`)
        break
      default:
        result[action.key] = ALLOWED
    }
  })
  return result
}

/** 起草/编辑：需合同写权限，且合同处于草稿或已驳回（新建时传 null） */
export function editState(contract, { can } = {}) {
  if (!(can ? can(GRC_PERMISSIONS.CONTRACT_WRITE) : false)) {
    return { visible: false, allowed: false, reason: '缺少权限 grc:contract:write' }
  }
  if (contract && !isEditable(contract)) {
    return denied(`仅草稿或已驳回合同可编辑，当前为${STATUS_TEXT[contract.status] || contract.status}`)
  }
  return ALLOWED
}

/* ---------- 法务与诉讼、内控与审计动作 ---------- */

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

/** 案件下一阶段：结案后不可推进 */
export function legalCaseNextStage(stage) {
  const index = LEGAL_CASE_STAGE_FLOW.indexOf(stage)
  if (index < 0 || index >= LEGAL_CASE_STAGE_FLOW.length - 1) {
    return ''
  }
  return LEGAL_CASE_STAGE_FLOW[index + 1]
}

export function legalCaseActionState(row, { permissionSet, can } = {}) {
  const has = hasOf(permissionSet, can)
  const stage = row?.stage || 'INTAKE'
  const next = legalCaseNextStage(stage)
  // 后端契约：推进阶段走 /cases/{id}/stages 需 grc:legal:write；结案走 /cases/{id}/close 需 grc:legal:close
  const closing = next === 'CLOSED'
  return {
    advance: actionState({
      can: has,
      permission: closing ? GRC_PERMISSIONS.LEGAL_CLOSE : GRC_PERMISSIONS.LEGAL_WRITE,
      allowed: Boolean(next),
      missingReason: closing
        ? '缺少案件结案权限 grc:legal:close'
        : '缺少法务事项办理权限 grc:legal:write',
      denyReason: '案件已结案，不可继续推进阶段'
    }),
    nextStage: next,
    nextStageLabel: next ? LEGAL_CASE_STAGE_MAP[next]?.label || next : ''
  }
}

/** 法务新增类动作（咨询工单、风险登记、费用登记） */
export function legalCreateState({ permissionSet, can, label = '法务事项' } = {}) {
  const has = hasOf(permissionSet, can)
  return actionState({
    can: has,
    permission: GRC_PERMISSIONS.LEGAL_WRITE,
    missingReason: `缺少法务事项办理权限 grc:legal:write，无法新增${label}`
  })
}

// 后端契约计划状态为 DRAFT/APPROVED/IN_PROGRESS/COMPLETED（无 REVIEW）
const AUDIT_PLAN_FLOW = ['DRAFT', 'APPROVED', 'IN_PROGRESS', 'COMPLETED']

export function auditPlanNextStatus(status) {
  // 前端历史状态 REVIEW 在后端契约中不存在，按 IN_PROGRESS 处理以保留推进能力
  const index = AUDIT_PLAN_FLOW.indexOf(status === 'REVIEW' ? 'IN_PROGRESS' : status)
  if (index < 0 || index >= AUDIT_PLAN_FLOW.length - 1) {
    return ''
  }
  return AUDIT_PLAN_FLOW[index + 1]
}

export function auditPlanActionState(plan, { permissionSet, can } = {}) {
  const has = hasOf(permissionSet, can)
  const status = plan?.status || 'DRAFT'
  const next = auditPlanNextStatus(status)
  return {
    advance: actionState({
      can: has,
      // 后端契约：计划批准与项目启动/结项需 grc:audit:execute
      permission: GRC_PERMISSIONS.AUDIT_EXECUTE,
      allowed: Boolean(next),
      missingReason: '缺少内控审计执行权限 grc:audit:execute',
      denyReason: '审计项目已关闭，不可继续推进'
    }),
    nextStatus: next,
    nextStatusLabel: next ? AUDIT_PLAN_STATUS_MAP[next]?.label || next : ''
  }
}

export function auditIssueActionState(issue, { permissionSet, can } = {}) {
  const has = hasOf(permissionSet, can)
  const status = issue?.status || 'OPEN'
  return {
    rectify: actionState({
      can: has,
      // 后端契约：整改登记为 write，提交与验证需 grc:audit:execute（此处一次动作完成登记+提交）
      permission: GRC_PERMISSIONS.AUDIT_EXECUTE,
      allowed: !['CLOSED'].includes(status),
      missingReason: '缺少内控审计执行权限 grc:audit:execute',
      denyReason: '问题已关闭，无需继续整改'
    })
  }
}

export function whistleActionState(row, { permissionSet, can } = {}) {
  const has = hasOf(permissionSet, can)
  const status = row?.status || 'RECEIVED'
  return {
    advance: actionState({
      can: has,
      // 后端契约：调查发起与结案需 grc:audit:execute
      permission: GRC_PERMISSIONS.AUDIT_EXECUTE,
      allowed: !['CLOSED', 'DISMISSED'].includes(status),
      missingReason: '缺少内控审计执行权限 grc:audit:execute',
      denyReason: '举报调查已结案'
    })
  }
}

export function auditWriteState({ permissionSet, can, label = '审计事项' } = {}) {
  const has = hasOf(permissionSet, can)
  return actionState({
    can: has,
    permission: GRC_PERMISSIONS.AUDIT_WRITE,
    missingReason: `缺少内控审计办理权限 grc:audit:write，无法办理${label}`
  })
}

/** 权限说明条：列出当前角色缺失的权限，解释入口为何隐藏/禁用 */
export function missingPermissionNotes(permissionSet, permissions = []) {
  const has = hasOf(permissionSet)
  return permissions
    .filter(item => !has(item))
    .map(item => ({ permission: item, label: PERMISSION_LABELS[item] || item }))
}
