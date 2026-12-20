import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import InvoiceList from '../InvoiceList.vue'

const items = [
  {
    id: 'ari_1',
    no: 'SI-2026-0001',
    customerId: 'cus_1',
    customerName: '上海云启智能科技有限公司',
    customerCode: 'C-001',
    issueDate: '2026-12-02',
    dueDate: '2027-01-01',
    amount: 452000,
    paidAmount: 0,
    outstanding: 452000,
    status: 'DRAFT',
    overdue: false,
    overdueDays: 0,
    owner: '林清',
    lines: []
  },
  {
    id: 'ari_2',
    no: 'SI-2026-0002',
    customerId: 'cus_2',
    customerName: '苏州恒泰精密制造有限公司',
    customerCode: 'C-002',
    issueDate: '2026-10-20',
    dueDate: '2026-11-19',
    amount: 565000,
    paidAmount: 300000,
    outstanding: 265000,
    status: 'PARTIAL',
    overdue: true,
    overdueDays: 29,
    owner: '朱峰',
    lines: []
  }
]

function buildClient(listItems = items) {
  return {
    arInvoices: vi.fn().mockResolvedValue({
      items: listItems,
      total: listItems.length,
      page: 1,
      size: 10,
      summary: { count: listItems.length, amount: 1017000, outstanding: 717000, overdue: 265000 }
    }),
    arCustomers: vi.fn().mockResolvedValue({ items: [{ id: 'cus_1', name: '云启', creditLimit: 100 }] }),
    createArInvoice: vi.fn(),
    issueArInvoice: vi.fn()
  }
}

describe('销售发票列表', () => {
  it('渲染发票号、客户、逾期提示与汇总', async () => {
    render(InvoiceList, { props: { client: buildClient(), canWrite: true, canIssue: true } })

    expect(await screen.findByText('SI-2026-0001')).toBeInTheDocument()
    expect(screen.getByText('上海云启智能科技有限公司')).toBeInTheDocument()
    expect(screen.getAllByText('草稿').length).toBeGreaterThan(0)
    expect(screen.getAllByText('部分收款').length).toBeGreaterThan(0)
    expect(screen.getByText(/逾期 29 天/)).toBeInTheDocument()
    expect(screen.getAllByText(/共/).length).toBeGreaterThan(0)
  })

  it('无开票权限时隐藏开票入口', async () => {
    render(InvoiceList, { props: { client: buildClient(), canWrite: true, canIssue: false } })
    await screen.findByText('SI-2026-0001')
    expect(screen.queryByRole('button', { name: '开票' })).not.toBeInTheDocument()
  })

  it('有开票权限时非草稿发票禁用开票并给出原因', async () => {
    render(InvoiceList, { props: { client: buildClient(), canWrite: true, canIssue: true } })
    await screen.findByText('SI-2026-0001')

    const buttons = screen.getAllByRole('button', { name: '开票' })
    expect(buttons[0]).toBeEnabled()
    expect(buttons[1]).toBeDisabled()
    expect(buttons[1]).toHaveAttribute('title', expect.stringContaining('仅草稿'))
  })

  it('无写权限时禁用新建并展示原因', async () => {
    render(InvoiceList, { props: { client: buildClient(), canWrite: false, canIssue: true } })
    await screen.findByText('SI-2026-0001')

    expect(screen.getByRole('button', { name: '新建销售发票' })).toBeDisabled()
    expect(screen.getByText('fin:ar:write')).toBeInTheDocument()
  })

  it('空列表展示空态', async () => {
    render(InvoiceList, { props: { client: buildClient([]), canWrite: true, canIssue: true } })
    expect(await screen.findByText('没有符合条件的销售发票')).toBeInTheDocument()
  })

  it('查询时将筛选条件回传给接口', async () => {
    const client = buildClient()
    render(InvoiceList, { props: { client, canWrite: true, canIssue: true } })
    await screen.findByText('SI-2026-0001')

    await fireEvent.update(screen.getByLabelText('按发票状态筛选'), 'OVERDUE')
    await fireEvent.update(screen.getByLabelText('搜索销售发票'), ' 云启 ')
    await fireEvent.click(screen.getByRole('button', { name: '查询' }))

    expect(client.arInvoices).toHaveBeenLastCalledWith(
      expect.objectContaining({ status: 'OVERDUE', keyword: '云启', page: 1 })
    )
  })
})
