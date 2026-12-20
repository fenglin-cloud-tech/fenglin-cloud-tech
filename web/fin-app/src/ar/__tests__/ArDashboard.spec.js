import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/vue'
import ArDashboard from '../ArDashboard.vue'

const dashboard = {
  asOfDate: '2026-12-18',
  kpis: {
    totalOutstanding: 3541000,
    overdue: 2197000,
    dueIn30: 1344000,
    collectedThisMonth: 1236000,
    invoiceCount: 12,
    overdueCount: 7,
    creditAlerts: 2,
    collectionOpen: 7
  },
  aging: [
    { key: 'CURRENT', label: '未到期', amount: 1344000, count: 4, ratio: 38 },
    { key: 'D1_30', label: '逾期 1-30 天', amount: 717000, count: 3, ratio: 20.2 },
    { key: 'D31_60', label: '逾期 31-60 天', amount: 220000, count: 1, ratio: 6.2 },
    { key: 'D61_90', label: '逾期 61-90 天', amount: 406000, count: 2, ratio: 11.5 },
    { key: 'D90_PLUS', label: '逾期 90 天以上', amount: 854000, count: 2, ratio: 24.1 }
  ],
  topCustomers: [
    {
      customerId: 'cus_1003',
      customerName: '深圳前海数字金融科技有限公司',
      level: 'A',
      outstanding: 1382000,
      overdueAmount: 704000,
      creditLimit: 1200000,
      creditRatio: 115.2,
      creditStatus: 'EXCEEDED'
    }
  ],
  creditAlerts: [
    {
      customerId: 'cus_1003',
      customerName: '深圳前海数字金融科技有限公司',
      creditLimit: 1200000,
      usedCredit: 1382000,
      creditRatio: 115.2,
      creditStatus: 'EXCEEDED',
      overdueAmount: 704000
    }
  ],
  collectionReminders: [
    {
      id: 'col_ari_1005',
      customerName: '深圳前海数字金融科技有限公司',
      invoiceNo: 'SI-2026-0005',
      overdueDays: 109,
      outstanding: 704000,
      level: 'ESCALATED',
      status: 'ESCALATED',
      lastContact: '2026-12-12',
      promiseDate: ''
    }
  ],
  trend: [
    { month: '2026-10', issued: 2860000, collected: 1980000 },
    { month: '2026-11', issued: 3120000, collected: 2450000 },
    { month: '2026-12', issued: 2280000, collected: 1236000 }
  ]
}

describe('应收看板', () => {
  it('渲染关键指标、信用预警与催收提醒', async () => {
    render(ArDashboard, { props: { client: { arDashboard: vi.fn().mockResolvedValue(dashboard) } } })

    expect((await screen.findAllByText('应收余额')).length).toBeGreaterThan(0)
    expect(screen.getByText('3,541,000.00')).toBeInTheDocument()
    expect(screen.getByText('2,197,000.00')).toBeInTheDocument()
    expect(screen.getByText('已超额')).toBeInTheDocument()
    expect(screen.getAllByText(/其中逾期/).length).toBeGreaterThan(0)
    expect(screen.getByText(/逾期 109 天/)).toBeInTheDocument()
    expect(screen.getByText('近三月开票与回款')).toBeInTheDocument()
  })

  it('接口失败时展示错误态与重试', async () => {
    render(ArDashboard, {
      props: { client: { arDashboard: vi.fn().mockRejectedValue(new Error('网关超时')) } }
    })

    expect(await screen.findByText('应收看板加载失败')).toBeInTheDocument()
    expect(screen.getByText('网关超时')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '重新加载' })).toBeInTheDocument()
  })

  it('加载中展示加载态', () => {
    render(ArDashboard, {
      props: { client: { arDashboard: vi.fn().mockReturnValue(new Promise(() => {})) } }
    })
    expect(screen.getByText('正在加载应收看板…')).toBeInTheDocument()
  })
})
