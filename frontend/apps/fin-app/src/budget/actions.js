// 全面预算操作可用性：缺少权限点时入口隐藏；状态不满足时禁用并说明原因
import { BUDGET_PERMISSIONS } from './constants'

function allow() {
  return { visible: true, allowed: true, reason: '' }
}

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

/**
 * 预算版本操作可用性。
 * - 编辑/提交依赖 fin:budget:write，审批/驳回/锁定依赖 fin:budget:approve
 * - 审批分离：编制人不可审批本人编制的版本
 * - 存在阻断级预算检查结果时，提交按钮禁用并说明原因
 */
export function budgetVersionActionState(version, { can, userName = '', checks = [], allowReject = true } = {}) {
  const status = version?.status || 'DRAFT'
  const hasWrite = can ? can(BUDGET_PERMISSIONS.WRITE) : false
  const hasApprove = can ? can(BUDGET_PERMISSIONS.APPROVE) : false
  const editable = ['DRAFT', 'REJECTED'].includes(status)
  const isOwner = Boolean(userName)
    && [version?.createdBy, version?.submittedBy].filter(Boolean).includes(userName)
  const blocks = (checks || []).filter(item => item.level === 'BLOCK')
  const blockText = blocks.length
    ? `预算检查存在 ${blocks.length} 项阻断：${blocks.map(item => item.detail || item.title).join('；')}`
    : ''

  const edit = !hasWrite
    ? hidden('缺少编制权限 fin:budget:write')
    : editable
      ? allow()
      : deny(`版本${statusText(status)}，不可修改编制数据`)

  const submit = !hasWrite
    ? hidden('缺少编制权限 fin:budget:write')
    : !editable
      ? deny(`版本${statusText(status)}，不可重复提交`)
      : blocks.length
        ? deny(blockText)
        : allow()

  const approve = !hasApprove
    ? hidden('缺少审批权限 fin:budget:approve')
    : status !== 'SUBMITTED'
      ? deny('仅待审批版本可审批')
      : isOwner
        ? deny('审批分离：编制人不可审批本人编制的预算版本')
        : allow()

  const reject = !allowReject
    ? hidden('契约未提供预算驳回接口（仅 submit/approve/lock）')
    : !hasApprove
      ? hidden('缺少审批权限 fin:budget:approve')
      : status !== 'SUBMITTED'
        ? deny('仅待审批版本可驳回')
        : isOwner
          ? deny('审批分离：编制人不可驳回本人编制的预算版本')
          : allow()

  const lock = !hasApprove
    ? hidden('缺少审批权限 fin:budget:approve')
    : status !== 'APPROVED'
      ? deny('仅已批准版本可锁定')
      : allow()

  return { edit, submit, approve, reject, lock }
}

export function statusText(status) {
  const map = {
    DRAFT: '编制中',
    SUBMITTED: '待审批',
    APPROVED: '已批准',
    LOCKED: '已锁定',
    REJECTED: '已驳回'
  }
  return map[status] || status || '未知'
}
