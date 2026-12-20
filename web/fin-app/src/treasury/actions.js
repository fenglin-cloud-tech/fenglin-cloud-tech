// 资金与银企操作可用性：缺少权限点时入口隐藏；状态不满足时禁用并说明原因
import { TREASURY_PERMISSIONS } from './constants'

function allow(reason = '') {
  return { visible: true, allowed: true, reason }
}

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

export function treasuryPlanActionState(plan, { can } = {}) {
  const canWrite = can ? can(TREASURY_PERMISSIONS.WRITE) : false
  if (!canWrite) {
    return { submit: hidden('缺少编制权限 fin:treasury:write') }
  }
  if (plan?.status === 'APPROVED') {
    return { submit: deny('资金计划已批准，不可重复提交') }
  }
  if (plan?.status === 'SUBMITTED') {
    return { submit: deny('资金计划已提交，等待审批') }
  }
  if (plan?.difference && Math.abs(plan.difference) > Math.abs(plan.plannedOutflow || 0) * 0.2) {
    return { submit: deny('计划与实际偏差超过 20%，请先说明差异再提交') }
  }
  return { submit: allow('提交后进入资金审批流') }
}

export function treasuryInstructionActionState(instruction, { can } = {}) {
  const canWrite = can ? can(TREASURY_PERMISSIONS.WRITE) : false
  const canExecute = can ? can(TREASURY_PERMISSIONS.EXECUTE) : false
  const status = instruction?.status || 'DRAFT'
  const submit = !canWrite
    ? hidden('缺少指令维护权限 fin:treasury:write')
    : status === 'DRAFT'
      ? allow()
      : deny('仅草稿指令可提交')
  const execute = !canExecute
    ? hidden('缺少执行权限 fin:treasury:execute')
    : status === 'EXECUTED'
      ? deny('该指令已执行')
      : status === 'FAILED'
        ? deny('执行失败，请修改后重新提交')
        : status === 'DRAFT'
          ? deny('草稿指令需先提交，方可执行')
          : allow('执行后经银企直连发送银行')
  return { submit, execute }
}

export function treasuryBillActionState(bill, { can } = {}) {
  const canWrite = can ? can(TREASURY_PERMISSIONS.WRITE) : false
  if (!canWrite) {
    return { endorse: hidden('缺少票据维护权限 fin:treasury:write') }
  }
  if (bill?.status === 'ENDORSED') {
    return { endorse: deny('该票据已背书') }
  }
  if (bill?.status === 'DISCOUNTED') {
    return { endorse: deny('已贴现票据不可背书') }
  }
  if (bill?.status === 'MATURED') {
    return { endorse: deny('已到期票据不可背书') }
  }
  return { endorse: allow('背书后票据权利转移，需登记被背书人') }
}
