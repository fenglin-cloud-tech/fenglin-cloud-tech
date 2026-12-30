// 权限与控制视图：按 fin:* 权限点控制入口，并在凭证操作上落实三权分离
// 制单（fin:voucher:write）、审核（fin:voucher:review）、记账（fin:voucher:post）不得由同一人串行完成
import { FIN_PERMISSIONS, PERSONAS } from './constants'

export { FIN_PERMISSIONS }

export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions : []
  const set = new Set(values.filter(Boolean))
  return {
    values: [...set],
    has: permission => set.has(permission),
    any: () => [...set].some(item => item.startsWith('fin:'))
  }
}

/** denied：无任何 fin:* 权限；其余按写/审/记权限组合派生标签 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  if (can.has(FIN_PERMISSIONS.VOUCHER_WRITE) && can.has(FIN_PERMISSIONS.VOUCHER_REVIEW) && can.has(FIN_PERMISSIONS.VOUCHER_POST)) {
    return 'full'
  }
  if (can.has(FIN_PERMISSIONS.VOUCHER_WRITE)) {
    return 'maker'
  }
  if (can.has(FIN_PERMISSIONS.VOUCHER_REVIEW)) {
    return 'reviewer'
  }
  if (can.has(FIN_PERMISSIONS.VOUCHER_POST)) {
    return 'poster'
  }
  return 'readonly'
}

export function findPersona(key) {
  return PERSONAS.find(item => item.key === key) || PERSONAS[0]
}

export function personaByPermissions(permissions = []) {
  const mode = resolveViewMode(permissions)
  if (mode === 'full') {
    return findPersona('chief')
  }
  if (mode === 'maker') {
    return findPersona('maker')
  }
  if (mode === 'reviewer') {
    return findPersona('reviewer')
  }
  if (mode === 'readonly') {
    return findPersona('readonly')
  }
  return findPersona('chief')
}

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function allow() {
  return { visible: true, allowed: true, reason: '' }
}

/**
 * 单个凭证的操作可用性。
 * - 缺少对应权限点：visible=false（入口不渲染）
 * - 状态不满足或违反三权分离：visible=true, allowed=false（按钮禁用并给出原因）
 */
export function voucherActionState(voucher, { can, userName = '', periodStatus = 'OPEN' } = {}) {
  const status = voucher?.status || 'DRAFT'
  const periodOpen = periodStatus !== 'CLOSED'
  const hasWrite = can ? can(FIN_PERMISSIONS.VOUCHER_WRITE) : false
  const hasReview = can ? can(FIN_PERMISSIONS.VOUCHER_REVIEW) : false
  const hasPost = can ? can(FIN_PERMISSIONS.VOUCHER_POST) : false
  const isCreator = Boolean(userName) && voucher?.createdBy === userName
  const isReviewer = Boolean(userName) && voucher?.reviewedBy === userName

  const edit = !hasWrite
    ? { visible: false, allowed: false, reason: '缺少制单权限 fin:voucher:write' }
    : !periodOpen
      ? deny('所属期间已关账，不可修改凭证')
      : status === 'DRAFT'
        ? allow()
        : deny('仅草稿状态可修改')

  const submit = !hasWrite
    ? { visible: false, allowed: false, reason: '缺少制单权限 fin:voucher:write' }
    : !periodOpen
      ? deny('所属期间已关账，不可提交')
      : status === 'DRAFT'
        ? allow()
        : deny('仅草稿状态可提交审核')

  const review = !hasReview
    ? { visible: false, allowed: false, reason: '缺少审核权限 fin:voucher:review' }
    : status !== 'SUBMITTED'
      ? deny('仅待审核凭证可审核')
      : isCreator
        ? deny('三权分离：制单人不可审核本人凭证')
        : allow()

  const post = !hasPost
    ? { visible: false, allowed: false, reason: '缺少记账权限 fin:voucher:post' }
    : !periodOpen
      ? deny('所属期间已关账，不可记账')
      : status !== 'REVIEWED'
        ? deny('仅已审核凭证可记账')
        : isCreator
          ? deny('三权分离：制单人不可记账')
          : isReviewer
            ? deny('三权分离：审核人不可记账')
            : allow()

  const reverse = !hasPost
    ? { visible: false, allowed: false, reason: '缺少记账权限 fin:voucher:post' }
    : !periodOpen
      ? deny('所属期间已关账，不可发起红冲')
      : status !== 'POSTED'
        ? deny('仅已记账凭证可红冲')
        : isCreator
          ? deny('三权分离：制单人不可发起红冲')
          : allow()

  return { edit, submit, review, post, reverse }
}

/**
 * 期间关账可用性：需 fin:period:close，且本期试算平衡、无未审核凭证。
 * trial = { debitTotal, creditTotal, balanced, pendingCount }
 */
export function periodCloseState(period, { can, trial } = {}) {
  const permitted = can ? can(FIN_PERMISSIONS.PERIOD_CLOSE) : false
  if (!permitted) {
    return { close: { visible: false, allowed: false, reason: '缺少关账权限 fin:period:close' }, reopen: { visible: false, allowed: false, reason: '缺少关账权限 fin:period:close' } }
  }
  const closed = period?.status === 'CLOSED'
  const pending = trial?.pendingCount || 0
  const balanced = trial ? trial.balanced !== false : true
  return {
    close: closed
      ? deny('本期已关账')
      : !balanced
        ? deny('试算不平衡，无法关账')
        : pending > 0
          ? deny(`存在 ${pending} 张未完成凭证（待审核或草稿），无法关账`)
          : allow(),
    reopen: closed ? allow() : deny('仅已关账期间可反关账')
  }
}
