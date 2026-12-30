import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import ReportsView from '../ReportsView.vue'

const periods = [
  { id: '2026-11', name: '2026年11月', status: 'CLOSED' },
  { id: '2026-12', name: '2026年12月', status: 'OPEN' }
]

const accounts = [
  { id: 'acc_100201', code: '100201', name: '基本存款账户' },
  { id: 'acc_6602', code: '6602', name: '管理费用' }
]

const balanceSheet = {
  period: '2026-12',
  assets: [
    { kind: 'heading', name: '流动资产：' },
    { name: '货币资金', closing: 2791310, opening: 2713000 },
    { kind: 'total', name: '资产总计', closing: 8810310, opening: 8667000 }
  ],
  liabilities: [
    { kind: 'heading', name: '流动负债：' },
    { name: '应付账款', closing: 562640, opening: 620000 },
    { kind: 'total', name: '负债合计', closing: 1596200, opening: 1368000 }
  ],
  equity: [
    { kind: 'heading', name: '所有者权益：' },
    { name: '实收资本', closing: 5000000, opening: 5000000 },
    { name: '本期损益（未结转）', closing: -84890, opening: 0 },
    { kind: 'total', name: '所有者权益合计', closing: 7214110, opening: 7299000 }
  ],
  totals: {
    assets: { closing: 8810310, opening: 8667000 },
    liabilities: { closing: 1596200, opening: 1368000 },
    equity: { closing: 7214110, opening: 7299000 },
    liabilitiesAndEquity: { closing: 8810310, opening: 8667000 }
  },
  balanced: true
}

const profitLoss = {
  period: '2026-12',
  rows: [
    { kind: 'total', name: '一、营业收入', current: 300000, year: 4860000 },
    { name: '减：营业成本', current: 168000, year: 3012000, indent: 1 },
    { kind: 'total', name: '四、净利润', current: -84890, year: 372000 }
  ],
  totals: { current: -84890, year: 372000 }
}

const ledger = {
  period: '2026-12',
  balanced: true,
  rows: [
    {
      accountCode: '1001',
      accountName: '库存现金',
      direction: 'DEBIT',
      openingDebit: 128000,
      openingCredit: 0,
      periodDebit: 46000,
      periodCredit: 32000,
      closingDebit: 142000,
      closingCredit: 0
    }
  ],
  totals: {
    openingDebit: 128000,
    openingCredit: 0,
    periodDebit: 46000,
    periodCredit: 32000,
    closingDebit: 142000,
    closingCredit: 0
  }
}

function fetchers() {
  return {
    balanceSheet: vi.fn().mockResolvedValue(balanceSheet),
    profitLoss: vi.fn().mockResolvedValue(profitLoss),
    cashFlow: vi.fn().mockResolvedValue({ rows: [], totals: { netIncrease: 0, closing: 0 }, balanced: true }),
    ledger: vi.fn().mockResolvedValue(ledger),
    journal: vi.fn().mockResolvedValue({
      period: '2026-12',
      account: { code: '100201', name: '基本存款账户', direction: 'DEBIT' },
      opening: 1860000,
      rows: [
        { date: '2026-12-10', voucherNo: '记-2026-12-0006', summary: '收到项目进度款', debit: 212000, credit: 0, balance: 2072000 }
      ],
      totals: { debit: 212000, credit: 0, balance: 2072000 }
    })
  }
}

describe('财务报表视图', () => {
  it('默认渲染资产负债表并展示合计与平衡标记', async () => {
    const api = fetchers()
    render(ReportsView, {
      props: { periods, accounts, defaultPeriod: '2026-12', fetchers: api, canRead: true }
    })

    expect(await screen.findByText('货币资金')).toBeInTheDocument()
    expect(screen.getAllByText('资产总计').length).toBeGreaterThan(0)
    expect(screen.getByText('本期损益（未结转）')).toBeInTheDocument()
    expect(screen.getAllByText('8,810,310.00').length).toBeGreaterThan(0)
    expect(screen.getByText('报表平衡')).toBeInTheDocument()
    expect(api.balanceSheet).toHaveBeenCalledWith('2026-12')
  })

  it('切换利润表与科目余额表触发对应接口', async () => {
    const api = fetchers()
    render(ReportsView, {
      props: { periods, accounts, defaultPeriod: '2026-12', fetchers: api, canRead: true }
    })
    await screen.findByText('货币资金')

    await fireEvent.click(screen.getByRole('button', { name: '利润表' }))
    expect(await screen.findByText('四、净利润')).toBeInTheDocument()
    expect(api.profitLoss).toHaveBeenCalledWith('2026-12')

    await fireEvent.click(screen.getByRole('button', { name: '科目余额表' }))
    expect(await screen.findByText('库存现金')).toBeInTheDocument()
    expect(screen.getByText('借贷平衡')).toBeInTheDocument()
    expect(screen.getByText('合计')).toBeInTheDocument()
    expect(api.ledger).toHaveBeenCalledWith({ period: '2026-12' })
  })

  it('明细账按科目取数并展示期初与合计', async () => {
    const api = fetchers()
    render(ReportsView, {
      props: { periods, accounts, defaultPeriod: '2026-12', fetchers: api, canRead: true }
    })
    await screen.findByText('货币资金')

    await fireEvent.click(screen.getByRole('button', { name: '明细账' }))
    expect(await screen.findByText('记-2026-12-0006')).toBeInTheDocument()
    expect(screen.getByText('期初余额')).toBeInTheDocument()
    expect(api.journal).toHaveBeenCalledWith({ period: '2026-12', accountId: 'acc_100201' })
  })

  it('无 fin:report:read 权限时展示权限提示', () => {
    render(ReportsView, {
      props: { periods, accounts, defaultPeriod: '2026-12', fetchers: fetchers(), canRead: false }
    })
    expect(screen.getByText('无报表查看权限')).toBeInTheDocument()
  })

  it('导出 CSV 触发浏览器下载', async () => {
    const api = fetchers()
    const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
    render(ReportsView, {
      props: { periods, accounts, defaultPeriod: '2026-12', fetchers: api, canRead: true }
    })
    await screen.findByText('货币资金')

    await fireEvent.click(screen.getByRole('button', { name: '导出 CSV' }))
    await waitFor(() => expect(clickSpy).toHaveBeenCalled())
    clickSpy.mockRestore()
  })
})
