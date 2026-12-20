// 税务与发票操作可用性：缺少权限点时入口隐藏；状态不满足时禁用并说明原因
import { TAX_PERMISSIONS } from './constants'

function allow(reason = '') {
  return { visible: true, allowed: true, reason }
}

function deny(reason) {
  return { visible: true, allowed: false, reason }
}

function hidden(reason) {
  return { visible: false, allowed: false, reason }
}

export function taxRateActionState(rate, { can } = {}) {
  const canWrite = can ? can(TAX_PERMISSIONS.WRITE) : false
  if (!canWrite) {
    return { edit: hidden('缺少维护权限 fin:tax:write') }
  }
  if (rate?.system) {
    return { edit: deny('系统预置税码不可修改，如有调整请新增税码') }
  }
  return { edit: allow() }
}

export function taxInvoiceActionState(invoice, { can } = {}) {
  const canFile = can ? can(TAX_PERMISSIONS.FILE) : false
  const status = invoice?.status || 'PENDING'
  if (!canFile) {
    return {
      verify: hidden('缺少查验权限 fin:tax:file'),
      register: hidden('缺少查验权限 fin:tax:file')
    }
  }
  const verify = status === 'VOID'
    ? deny('发票已作废，不能查验')
    : status === 'PENDING'
      ? allow()
      : status === 'ABNORMAL'
        ? deny('查验未通过的发票需作废后重新登记')
        : deny('该发票已完成查验，无需重复查验')
  // 真实接口在登记发票（POST /tax/invoices）时即写入 REGISTERED，没有独立入账动作
  const register = invoice?.canRegister === false
    ? hidden('真实接口在登记发票时已完成入账')
    : status === 'VOID'
      ? deny('发票已作废，不能入账')
      : status === 'VERIFIED'
        ? allow()
        : status === 'REGISTERED'
          ? deny('该发票已登记入账')
          : status === 'ABNORMAL'
            ? deny('异常发票不可登记入账')
            : deny('请先完成发票查验')
  return { verify, register }
}

export function taxPaymentActionState(payment, { can } = {}) {
  const canWrite = can ? can(TAX_PERMISSIONS.WRITE) : false
  if (!canWrite) {
    return { pay: hidden('缺少缴纳权限 fin:tax:write') }
  }
  if (payment?.status === 'PAID') {
    return { pay: deny('该笔税款已缴纳') }
  }
  return { pay: allow('逾期缴纳可能产生滞纳金') }
}
