// 集团合并操作可用性：缺少权限点时入口隐藏；状态或审批分离不满足时禁用并说明原因
import { CONSOLIDATION_PERMISSIONS } from './constants'

function allow(reason = '') {
  return { visible: true, allowed: true, reason }
}

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

export function intercompanyActionState(transaction, { can } = {}) {
  const canWrite = can ? can(CONSOLIDATION_PERMISSIONS.WRITE) : false
  if (!canWrite) {
    return { match: hidden('缺少对账权限 fin:consolidation:write') }
  }
  if (transaction?.status === 'MATCHED') {
    return { match: deny('该笔内部交易已对平，无需重复对账') }
  }
  return { match: allow('确认后写入内部交易对账结果') }
}

export function eliminationActionState(entry, { can, userName = '' } = {}) {
  const canApprove = can ? can(CONSOLIDATION_PERMISSIONS.APPROVE) : false
  const canWrite = can ? can(CONSOLIDATION_PERMISSIONS.WRITE) : false
  const isCreator = Boolean(userName) && entry?.createdBy === userName
  const create = canWrite
    ? allow()
    : hidden('缺少编制权限 fin:consolidation:write')
  const post = !canApprove
    ? hidden('缺少过账权限 fin:consolidation:run')
    : entry?.status === 'POSTED'
      ? deny('该抵消分录已过账')
      : entry?.status === 'REVERSED'
        ? deny('该抵消分录已冲销')
        : isCreator
          ? deny('审批分离：编制人不可过账本人抵消分录')
          : allow('过账后进入合并工作底稿')
  return { create, post }
}
