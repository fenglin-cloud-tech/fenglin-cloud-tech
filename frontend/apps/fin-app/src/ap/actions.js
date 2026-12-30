// 应付操作可用性：缺少权限点时入口隐藏；状态不满足时禁用并说明原因
import { AP_PERMISSIONS } from './constants'

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function allow() {
  return { visible: true, allowed: true, reason: '' }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

export function apInvoiceActionState(invoice, { can } = {}) {
  const status = invoice?.status || 'DRAFT'
  const outstanding = Number(invoice?.outstanding) || 0
  const canRegister = can ? can(AP_PERMISSIONS.REGISTER) : false
  const canPayment = can ? can(AP_PERMISSIONS.PAYMENT) : false

  const register = !canRegister
    ? hidden('缺少发票登记权限 fin:ap:register')
    : status !== 'DRAFT'
      ? deny('仅草稿状态的采购发票可登记入账')
      : allow()

  const payment = !canPayment
    ? hidden('缺少付款权限 fin:ap:payment')
    : ['DRAFT', 'VOID'].includes(status)
      ? deny('草稿或已作废发票不可登记付款')
      : outstanding <= 0
        ? deny('该发票已付清，无需登记付款')
        : invoice?.supplierStatus === 'FROZEN'
          ? deny('供应商已冻结，需解除冻结后再付款')
          : allow()

  return { register, payment }
}

export function apPaymentActionState(payment, { can } = {}) {
  const remaining = Number(payment?.remaining) || 0
  const canPayment = can ? can(AP_PERMISSIONS.PAYMENT) : false
  if (!canPayment) {
    return { writeOff: hidden('缺少付款权限 fin:ap:payment') }
  }
  if (payment?.status === 'ALLOCATED' || remaining <= 0) {
    return { writeOff: deny('该付款单已全部核销') }
  }
  return { writeOff: allow() }
}

export function apPrepaymentActionState(prepayment, { can } = {}) {
  const remaining = Number(prepayment?.remaining) || 0
  const canPayment = can ? can(AP_PERMISSIONS.PAYMENT) : false
  if (!canPayment) {
    return { apply: hidden('缺少付款权限 fin:ap:payment') }
  }
  if (prepayment?.status === 'APPLIED' || remaining <= 0) {
    return { apply: deny('该预付款已全部核销') }
  }
  return { apply: allow() }
}
