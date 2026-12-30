import { beforeEach, describe, expect, it } from 'vitest'
import { createArMockTransport } from '../mock'

let transport

beforeEach(() => {
  transport = createArMockTransport(undefined, { delay: 0 })
})

describe('应收与收入 mock 接口', () => {
  it('看板汇总应收、逾期与信用预警', async () => {
    const data = await transport.handle('/api/fin/ar/dashboard')
    expect(data.kpis.totalOutstanding).toBeGreaterThan(0)
    expect(data.kpis.overdue).toBeGreaterThan(0)
    expect(data.aging.length).toBe(5)
    expect(data.creditAlerts.length).toBeGreaterThan(0)
    expect(data.creditAlerts[0].creditStatus).toBe('EXCEEDED')
  })

  it('客户信用额度按未结应收实时计算', async () => {
    const page = await transport.handle('/api/fin/ar/customers?keyword=前海')
    const customer = page.items[0]
    expect(customer.usedCredit).toBeGreaterThan(customer.creditLimit)
    expect(customer.creditStatus).toBe('EXCEEDED')
    expect(customer.creditRatio).toBeGreaterThan(100)
  })

  it('草稿发票确认开票后进入应收账龄', async () => {
    const detail = await transport.handle('/api/fin/ar/invoices/ari_1012')
    expect(detail.invoice.status).toBe('DRAFT')

    const issued = await transport.handle('/api/fin/ar/invoices/ari_1012/issue', { method: 'POST' })
    expect(issued.invoice.status).toBe('ISSUED')
    expect(issued.invoice.outstanding).toBe(98500)

    const aging = await transport.handle('/api/fin/ar/aging')
    expect(aging.invoices.some(item => item.id === 'ari_1012')).toBe(true)
  })

  it('收款单登记并核销后发票状态与余额更新', async () => {
    const receipt = await transport.handle('/api/fin/ar/receipts', {
      method: 'POST',
      actor: '林清',
      body: {
        customerId: 'cus_1001',
        date: '2026-12-18',
        amount: 339000,
        method: 'BANK',
        allocations: [{ invoiceId: 'ari_1002', amount: 339000 }]
      }
    })
    expect(receipt.status).toBe('ALLOCATED')
    expect(receipt.remaining).toBe(0)

    const detail = await transport.handle('/api/fin/ar/invoices/ari_1002')
    expect(detail.invoice.status).toBe('PAID')
    expect(detail.invoice.outstanding).toBe(0)
  })

  it('核销金额超过发票未收金额时拒绝', async () => {
    await expect(transport.handle('/api/fin/ar/receipts', {
      method: 'POST',
      body: {
        customerId: 'cus_1001',
        amount: 500000,
        allocations: [{ invoiceId: 'ari_1002', amount: 500000 }]
      }
    })).rejects.toThrow('可核销金额不足')
  })

  it('冻结客户不可开票', async () => {
    const customer = await transport.handle('/api/fin/ar/customers?keyword=锦江')
    expect(customer.items[0].status).toBe('FROZEN')

    const invoice = await transport.handle('/api/fin/ar/invoices', {
      method: 'POST',
      body: { customerId: 'cus_1006', issueDate: '2026-12-18', dueDate: '2027-01-18', amount: 10000 }
    })
    await expect(
      transport.handle(`/api/fin/ar/invoices/${invoice.id}/issue`, { method: 'POST' })
    ).rejects.toThrow('已冻结')
  })

  it('催收登记写入跟进记录', async () => {
    const list = await transport.handle('/api/fin/ar/collections')
    const target = list.items.find(item => item.invoiceId === 'ari_1002')
    const updated = await transport.handle(`/api/fin/ar/collections/${target.id}/remind`, {
      method: 'POST',
      actor: '林清',
      body: { channel: '电话', note: '客户承诺本周付款', status: 'PROMISED', promiseDate: '2026-12-22' }
    })
    expect(updated.status).toBe('PROMISED')
    expect(updated.promiseDate).toBe('2026-12-22')
    expect(updated.history.length).toBe(1)
  })
})
