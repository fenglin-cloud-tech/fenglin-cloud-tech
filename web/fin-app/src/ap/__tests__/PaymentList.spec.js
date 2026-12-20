import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/vue'
import PaymentList from '../PaymentList.vue'

const items = [
  {
    id: 'pay_1',
    no: 'PAY-2026-0005',
    supplierId: 'sup_2001',
    supplierName: '宝钢联合金属材料有限公司',
    date: '2026-12-17',
    amount: 400000,
    method: 'BANK',
    memo: '钢板采购预付款',
    allocatedAmount: 0,
    remaining: 400000,
    status: 'DRAFT',
    allocations: []
  },
  {
    id: 'pay_2',
    no: 'PAY-2026-0001',
    supplierId: 'sup_2001',
    supplierName: '宝钢联合金属材料有限公司',
    date: '2026-12-06',
    amount: 300000,
    method: 'BANK',
    memo: '钢板部分货款',
    allocatedAmount: 300000,
    remaining: 0,
    status: 'ALLOCATED',
    allocations: []
  }
]

function buildClient(listItems = items) {
  return {
    apPayments: vi.fn().mockResolvedValue({
      items: listItems,
      total: listItems.length,
      page: 1,
      size: 10,
      summary: { count: listItems.length, amount: 700000, unallocated: 400000 }
    }),
    apSuppliers: vi.fn().mockResolvedValue({ items: [] }),
    createApPayment: vi.fn(),
    apInvoices: vi.fn().mockResolvedValue({ items: [] })
  }
}

describe('付款单列表', () => {
  it('渲染付款单、核销状态与汇总', async () => {
    render(PaymentList, { props: { client: buildClient(), canPayment: true } })

    expect(await screen.findByText('PAY-2026-0005')).toBeInTheDocument()
    expect(screen.getAllByText('宝钢联合金属材料有限公司').length).toBe(2)
    expect(screen.getAllByText('待核销').length).toBeGreaterThan(0)
    expect(screen.getAllByText('已核销').length).toBeGreaterThan(0)
    expect(screen.getAllByText(/待核销/).length).toBeGreaterThan(0)
  })

  it('无付款权限时隐藏核销并禁用登记', async () => {
    render(PaymentList, { props: { client: buildClient(), canPayment: false } })
    await screen.findByText('PAY-2026-0005')

    expect(screen.queryByRole('button', { name: '核销' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: '登记付款单' })).toBeDisabled()
    expect(screen.getByText('fin:ap:payment')).toBeInTheDocument()
  })

  it('已核销付款单的核销按钮禁用并说明原因', async () => {
    render(PaymentList, { props: { client: buildClient(), canPayment: true } })
    await screen.findByText('PAY-2026-0005')

    const buttons = screen.getAllByRole('button', { name: '核销' })
    expect(buttons[0]).toBeEnabled()
    expect(buttons[1]).toBeDisabled()
    expect(buttons[1]).toHaveAttribute('title', expect.stringContaining('全部核销'))
  })

  it('空列表展示空态', async () => {
    render(PaymentList, { props: { client: buildClient([]), canPayment: true } })
    expect(await screen.findByText('暂无付款单')).toBeInTheDocument()
  })
})
