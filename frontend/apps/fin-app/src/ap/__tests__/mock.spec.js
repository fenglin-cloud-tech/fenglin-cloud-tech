import { beforeEach, describe, expect, it } from 'vitest'
import { createApMockTransport } from '../mock'

let transport

beforeEach(() => {
  transport = createApMockTransport(undefined, { delay: 0 })
})

describe('应付与结算 mock 接口', () => {
  it('看板汇总应付、逾期、预付款与到期付款', async () => {
    const data = await transport.handle('/api/fin/ap/dashboard')
    expect(data.kpis.totalPayable).toBeGreaterThan(0)
    expect(data.kpis.overdue).toBeGreaterThan(0)
    expect(data.kpis.prepaymentBalance).toBe(290000)
    expect(data.aging.length).toBe(5)
    expect(data.upcomingPayments.length).toBeGreaterThan(0)
  })

  it('草稿采购发票登记入账后进入应付账龄', async () => {
    const detail = await transport.handle('/api/fin/ap/invoices/api_2012')
    expect(detail.invoice.status).toBe('DRAFT')

    const registered = await transport.handle('/api/fin/ap/invoices/api_2012/register', { method: 'POST' })
    expect(registered.invoice.status).toBe('REGISTERED')

    const aging = await transport.handle('/api/fin/ap/aging')
    expect(aging.invoices.some(item => item.id === 'api_2012')).toBe(true)
  })

  it('付款单登记并核销后发票未付金额更新', async () => {
    const payment = await transport.handle('/api/fin/ap/payments', {
      method: 'POST',
      actor: '林清',
      body: {
        supplierId: 'sup_2001',
        date: '2026-12-18',
        amount: 100000,
        method: 'BANK',
        allocations: [{ invoiceId: 'api_2002', amount: 100000 }]
      }
    })
    expect(payment.status).toBe('ALLOCATED')

    const detail = await transport.handle('/api/fin/ap/invoices/api_2002')
    expect(detail.invoice.paidAmount).toBe(400000)
    expect(detail.invoice.outstanding).toBe(278000)
    expect(detail.invoice.status).toBe('PARTIAL')
  })

  it('预付款可核销至采购发票并更新双方余额', async () => {
    const result = await transport.handle('/api/fin/ap/prepayments/pre_1001/apply', {
      method: 'POST',
      body: { allocations: [{ invoiceId: 'api_2001', amount: 100000 }] }
    })
    expect(result.appliedAmount).toBe(100000)
    expect(result.remaining).toBe(100000)
    expect(result.status).toBe('PARTIAL')

    const invoice = await transport.handle('/api/fin/ap/invoices/api_2001')
    expect(invoice.invoice.paidAmount).toBe(100000)
    expect(invoice.invoice.status).toBe('PARTIAL')
  })

  it('冻结供应商不可登记付款与预付款', async () => {
    await expect(transport.handle('/api/fin/ap/payments', {
      method: 'POST',
      body: { supplierId: 'sup_2006', amount: 100000 }
    })).rejects.toThrow('已冻结')

    await expect(transport.handle('/api/fin/ap/prepayments', {
      method: 'POST',
      body: { supplierId: 'sup_2006', amount: 100000 }
    })).rejects.toThrow('已冻结')
  })

  it('付款核销金额超过发票未付金额时拒绝', async () => {
    await expect(transport.handle('/api/fin/ap/payments', {
      method: 'POST',
      body: {
        supplierId: 'sup_2004',
        amount: 90000,
        allocations: [{ invoiceId: 'api_2007', amount: 90000 }]
      }
    })).rejects.toThrow('可核销金额不足')
  })
})
