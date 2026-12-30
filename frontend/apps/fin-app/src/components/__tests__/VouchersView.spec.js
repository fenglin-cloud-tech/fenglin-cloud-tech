import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import VouchersView from '../VouchersView.vue'

const periods = [
  { id: '2026-11', name: '2026年11月', status: 'CLOSED' },
  { id: '2026-12', name: '2026年12月', status: 'OPEN' }
]

const items = [
  {
    id: 'vch_1',
    no: '记-2026-12-0001',
    date: '2026-12-02',
    summary: '计提2026年11月职工薪酬',
    status: 'POSTED',
    createdBy: '林清',
    debitTotal: 279000,
    creditTotal: 279000,
    lines: [{}, {}, {}]
  },
  {
    id: 'vch_2',
    no: '记-2026-12-0002',
    date: '2026-12-05',
    summary: '支付供应商货款',
    status: 'SUBMITTED',
    createdBy: '朱峰',
    debitTotal: 156800,
    creditTotal: 156800,
    lines: [{}, {}]
  }
]

const filters = { period: '2026-12', status: 'ALL', keyword: '' }

describe('凭证列表视图', () => {
  it('渲染凭证号、摘要、状态、制单人与分页信息', () => {
    render(VouchersView, { props: { items, total: 12, page: 1, size: 10, filters, periods } })

    expect(screen.getByText('记-2026-12-0001')).toBeInTheDocument()
    expect(screen.getByText('计提2026年11月职工薪酬')).toBeInTheDocument()
    expect(screen.getAllByText('已记账').length).toBeGreaterThan(0)
    expect(screen.getAllByText('待审核').length).toBeGreaterThan(0)
    expect(screen.getByText('第 1-10 条 / 共 12 条')).toBeInTheDocument()
  })

  it('筛选条件回传父组件并支持重置', async () => {
    const onSearch = vi.fn()
    const onReset = vi.fn()
    render(VouchersView, {
      props: { items, total: 2, page: 1, size: 10, filters, periods, onSearch, onReset }
    })

    await fireEvent.update(screen.getByLabelText('按期间筛选'), '2026-11')
    await fireEvent.update(screen.getByLabelText('按状态筛选'), 'SUBMITTED')
    await fireEvent.update(screen.getByLabelText('搜索凭证'), ' 货款 ')
    await fireEvent.click(screen.getByRole('button', { name: '查询' }))
    expect(onSearch).toHaveBeenCalledWith({ period: '2026-11', status: 'SUBMITTED', keyword: '货款' })

    await fireEvent.click(screen.getByRole('button', { name: '重置' }))
    expect(onReset).toHaveBeenCalledTimes(1)
  })

  it('翻页与查看凭证触发事件，无写权限时隐藏新增入口', async () => {
    const onPageChange = vi.fn()
    const onView = vi.fn()
    render(VouchersView, {
      props: {
        items,
        total: 12,
        page: 1,
        size: 10,
        filters,
        periods,
        canWrite: false,
        onPageChange,
        onView
      }
    })

    await fireEvent.click(screen.getByRole('button', { name: '下一页' }))
    expect(onPageChange).toHaveBeenCalledWith(2)
    await fireEvent.click(screen.getAllByRole('button', { name: '查看' })[0])
    expect(onView).toHaveBeenCalledWith('vch_1')
    expect(screen.queryByRole('button', { name: '新增凭证' })).not.toBeInTheDocument()
  })

  it('空列表展示空态与清空筛选', async () => {
    const onReset = vi.fn()
    render(VouchersView, { props: { items: [], total: 0, page: 1, size: 10, filters, periods, onReset } })

    expect(screen.getByText('没有符合条件的凭证')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '清空筛选' }))
    expect(onReset).toHaveBeenCalledTimes(1)
  })
})
