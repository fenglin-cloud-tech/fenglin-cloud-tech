import { describe, expect, it } from 'vitest'
import { arCustomerActionState, arInvoiceActionState, arReceiptActionState } from './actions'

function canWith(list) {
  return permission => list.includes(permission)
}

describe('应收权限与操作可用性', () => {
  it('缺少开票权限时入口隐藏', () => {
    const state = arInvoiceActionState({ status: 'DRAFT', outstanding: 1000 }, {
      can: canWith(['fin:ar:read', 'fin:ar:write'])
    })
    expect(state.issue.visible).toBe(false)
    expect(state.issue.reason).toContain('fin:ar:issue')
  })

  it('仅草稿发票可开票，已开票发票禁用并说明原因', () => {
    const draft = arInvoiceActionState({ status: 'DRAFT', outstanding: 1000 }, {
      can: canWith(['fin:ar:issue'])
    })
    expect(draft.issue.allowed).toBe(true)

    const issued = arInvoiceActionState({ status: 'PARTIAL', outstanding: 500 }, {
      can: canWith(['fin:ar:issue'])
    })
    expect(issued.issue.visible).toBe(true)
    expect(issued.issue.allowed).toBe(false)
    expect(issued.issue.reason).toContain('仅草稿')
  })

  it('收款入口按权限与未收金额控制', () => {
    const denied = arInvoiceActionState({ status: 'ISSUED', outstanding: 1000 }, {
      can: canWith(['fin:ar:read'])
    })
    expect(denied.receipt.visible).toBe(false)

    const paid = arInvoiceActionState({ status: 'PAID', outstanding: 0 }, {
      can: canWith(['fin:ar:receipt'])
    })
    expect(paid.receipt.allowed).toBe(false)
    expect(paid.receipt.reason).toContain('已结清')

    const open = arInvoiceActionState({ status: 'ISSUED', outstanding: 1000 }, {
      can: canWith(['fin:ar:receipt'])
    })
    expect(open.receipt.allowed).toBe(true)
  })

  it('已全部核销的收款单不可再次核销', () => {
    const state = arReceiptActionState({ status: 'ALLOCATED', remaining: 0 }, {
      can: canWith(['fin:ar:receipt'])
    })
    expect(state.writeOff.allowed).toBe(false)
    expect(state.writeOff.reason).toContain('全部核销')
  })

  it('冻结客户不可编辑', () => {
    const frozen = arCustomerActionState({ status: 'FROZEN' }, {
      can: canWith(['fin:ar:write'])
    })
    expect(frozen.edit.allowed).toBe(false)
    expect(frozen.edit.reason).toContain('冻结')
  })
})
