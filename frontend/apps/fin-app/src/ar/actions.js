// 应收操作可用性：缺少权限点时入口隐藏；状态不满足时禁用并说明原因
import { AR_PERMISSIONS } from './constants'

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function allow() {
  return { visible: true, allowed: true, reason: '' }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

export function arInvoiceActionState(invoice, { can } = {}) {
  const status = invoice?.status || 'DRAFT'
  const outstanding = Number(invoice?.outstanding) || 0
  const canIssue = can ? can(AR_PERMISSIONS.ISSUE) : false
  const canReceipt = can ? can(AR_PERMISSIONS.RECEIPT) : false

  const issue = !canIssue
    ? hidden('缺少开票权限 fin:ar:issue')
    : status !== 'DRAFT'
      ? deny('仅草稿状态的销售发票可确认开票')
      : allow()

  const receipt = !canReceipt
    ? hidden('缺少收款权限 fin:ar:receipt')
    : ['DRAFT', 'VOID'].includes(status)
      ? deny('草稿或已作废发票不可登记收款')
      : outstanding <= 0
        ? deny('该发票已结清，无需登记收款')
        : allow()

  return { issue, receipt }
}

export function arReceiptActionState(receipt, { can } = {}) {
  const status = receipt?.status || 'DRAFT'
  const remaining = Number(receipt?.remaining) || 0
  const canReceipt = can ? can(AR_PERMISSIONS.RECEIPT) : false
  if (!canReceipt) {
    return { writeOff: hidden('缺少收款权限 fin:ar:receipt') }
  }
  if (status === 'ALLOCATED' || remaining <= 0) {
    return { writeOff: deny('该收款单已全部核销') }
  }
  return { writeOff: allow() }
}

export function arCustomerActionState(customer, { can } = {}) {
  const canWrite = can ? can(AR_PERMISSIONS.WRITE) : false
  if (!canWrite) {
    return { edit: hidden('缺少维护权限 fin:ar:write') }
  }
  if (customer?.status === 'FROZEN') {
    return { edit: deny('客户已冻结，请先解除冻结后再编辑') }
  }
  return { edit: allow() }
}
