import { describe, expect, it } from 'vitest'
import { apInvoiceActionState, apPaymentActionState, apPrepaymentActionState } from './actions'

function canWith(list) {
  return permission => list.includes(permission)
}

describe('应付权限与操作可用性', () => {
  it('缺少登记权限时登记入口隐藏', () => {
    const state = apInvoiceActionState({ status: 'DRAFT' }, {
      can: canWith(['fin:ap:read', 'fin:ap:write'])
    })
    expect(state.register.visible).toBe(false)
    expect(state.register.reason).toContain('fin:ap:register')
  })

  it('仅草稿发票可登记入账', () => {
    const draft = apInvoiceActionState({ status: 'DRAFT' }, { can: canWith(['fin:ap:register']) })
    expect(draft.register.allowed).toBe(true)

    const registered = apInvoiceActionState({ status: 'REGISTERED' }, { can: canWith(['fin:ap:register']) })
    expect(registered.register.allowed).toBe(false)
    expect(registered.register.reason).toContain('仅草稿')
  })

  it('冻结供应商不可登记付款', () => {
    const state = apInvoiceActionState({
      status: 'REGISTERED',
      outstanding: 1000,
      supplierStatus: 'FROZEN'
    }, { can: canWith(['fin:ap:payment']) })
    expect(state.payment.visible).toBe(true)
    expect(state.payment.allowed).toBe(false)
    expect(state.payment.reason).toContain('冻结')
  })

  it('已付清发票不可再次付款', () => {
    const state = apInvoiceActionState({ status: 'PAID', outstanding: 0 }, {
      can: canWith(['fin:ap:payment'])
    })
    expect(state.payment.allowed).toBe(false)
    expect(state.payment.reason).toContain('已付清')
  })

  it('付款单与预付款核销受剩余金额控制', () => {
    const payment = apPaymentActionState({ status: 'ALLOCATED', remaining: 0 }, {
      can: canWith(['fin:ap:payment'])
    })
    expect(payment.writeOff.allowed).toBe(false)

    const prepayment = apPrepaymentActionState({ status: 'PARTIAL', remaining: 500 }, {
      can: canWith(['fin:ap:payment'])
    })
    expect(prepayment.apply.allowed).toBe(true)

    const applied = apPrepaymentActionState({ status: 'APPLIED', remaining: 0 }, {
      can: canWith(['fin:ap:payment'])
    })
    expect(applied.apply.allowed).toBe(false)
  })
})
