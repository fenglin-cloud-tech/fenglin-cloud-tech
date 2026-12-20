import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, within } from '@testing-library/vue'
import AccountsView from '../AccountsView.vue'

const tree = [
  {
    id: 'acc_1002',
    code: '1002',
    name: '银行存款',
    category: 'ASSET',
    direction: 'DEBIT',
    auxiliary: [],
    status: 'ACTIVE',
    opening: 2500000,
    debit: 742310,
    credit: 690000,
    closing: 2552310,
    level: 1,
    isLeaf: false,
    children: [
      {
        id: 'acc_100201',
        code: '100201',
        name: '基本存款账户',
        category: 'ASSET',
        direction: 'DEBIT',
        auxiliary: [],
        status: 'ACTIVE',
        opening: 1860000,
        debit: 742310,
        credit: 690000,
        closing: 1912310,
        level: 2,
        isLeaf: true,
        children: []
      }
    ]
  },
  {
    id: 'acc_1122',
    code: '1122',
    name: '应收账款',
    category: 'ASSET',
    direction: 'DEBIT',
    auxiliary: ['LEGAL_ENTITY'],
    status: 'ACTIVE',
    opening: 1240000,
    debit: 318000,
    credit: 212000,
    closing: 1346000,
    level: 1,
    isLeaf: true,
    children: []
  }
]

const flat = [tree[0], tree[0].children[0], tree[1]]

const filters = { keyword: '', category: 'ALL', direction: 'ALL', auxiliary: 'ALL' }

describe('科目表视图', () => {
  it('树形展示父子科目、辅助核算标记与期末余额', () => {
    render(AccountsView, {
      props: { tree, items: flat, totals: { accountCount: 3, leafCount: 2, debitClosing: 100, creditClosing: 100 }, filters }
    })

    expect(screen.getByText('银行存款')).toBeInTheDocument()
    expect(screen.getByText('基本存款账户')).toBeInTheDocument()
    expect(screen.getByText('辅助 法人主体')).toBeInTheDocument()
    expect(screen.getByText('2,552,310.00')).toBeInTheDocument()
    expect(screen.getByText(/科目 3 个/)).toBeInTheDocument()
  })

  it('查询条件回传给父组件', async () => {
    const onSearch = vi.fn()
    render(AccountsView, { props: { tree, items: flat, filters, onSearch } })

    await fireEvent.update(screen.getByLabelText('搜索科目'), ' 1002 ')
    await fireEvent.update(screen.getByLabelText('科目类型筛选'), 'ASSET')
    await fireEvent.update(screen.getByLabelText('余额方向筛选'), 'DEBIT')
    await fireEvent.update(screen.getByLabelText('辅助核算筛选'), 'LEGAL_ENTITY')
    await fireEvent.click(screen.getByRole('button', { name: '查询' }))

    expect(onSearch).toHaveBeenCalledWith({
      keyword: '1002',
      category: 'ASSET',
      direction: 'DEBIT',
      auxiliary: 'LEGAL_ENTITY'
    })
  })

  it('列表模式展示辅助核算与期末余额，缺少写权限时隐藏维护入口', async () => {
    render(AccountsView, {
      props: { tree, items: flat, filters, canWrite: false }
    })
    await fireEvent.click(screen.getByRole('button', { name: '列表' }))

    const table = within(screen.getByRole('table'))
    expect(table.getByText('法人主体')).toBeInTheDocument()
    expect(table.getByText('1,346,000.00')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '新增科目' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '编辑' })).not.toBeInTheDocument()
  })

  it('新增科目经 saveAccount 提交并在成功后关闭弹窗', async () => {
    const saveAccount = vi.fn().mockResolvedValue({ id: 'acc_660201', code: '660201' })
    const onSaved = vi.fn()
    render(AccountsView, {
      props: { tree, items: flat, filters, canWrite: true, saveAccount, onSaved }
    })

    await fireEvent.click(screen.getByRole('button', { name: '新增科目' }))
    await fireEvent.update(screen.getByLabelText('科目编码'), '660201')
    await fireEvent.update(screen.getByLabelText('科目名称'), '业务招待费')
    await fireEvent.click(screen.getByRole('button', { name: '保存科目' }))

    expect(saveAccount).toHaveBeenCalledWith('', expect.objectContaining({
      code: '660201',
      name: '业务招待费'
    }))
    expect(onSaved).toHaveBeenCalled()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})
