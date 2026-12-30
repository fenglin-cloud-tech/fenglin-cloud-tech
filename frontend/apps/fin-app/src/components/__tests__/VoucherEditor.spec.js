import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import VoucherEditor from '../VoucherEditor.vue'

const accounts = [
  { id: 'acc_6602', code: '6602', name: '管理费用', direction: 'DEBIT', auxiliary: ['DEPARTMENT'] },
  { id: 'acc_100201', code: '100201', name: '基本存款账户', direction: 'DEBIT', auxiliary: [] }
]

const periods = [
  { id: '2026-11', name: '2026年11月', status: 'CLOSED' },
  { id: '2026-12', name: '2026年12月', status: 'OPEN' }
]

async function fillBalancedLines() {
  await fireEvent.update(screen.getByLabelText('分录科目 1'), 'acc_6602')
  await fireEvent.update(screen.getByLabelText('借方金额 1'), '12000')
  await fireEvent.update(screen.getByLabelText('分录科目 2'), 'acc_100201')
  await fireEvent.update(screen.getByLabelText('贷方金额 2'), '12000')
}

describe('手工凭证编辑器', () => {
  it('默认两条分录并实时计算借贷平衡', async () => {
    render(VoucherEditor, { props: { accounts, periods, defaultPeriod: '2026-12' } })

    expect(screen.getByLabelText('凭证期间')).toHaveValue('2026-12')
    expect(screen.getAllByLabelText(/分录科目/)).toHaveLength(2)
    expect(screen.getByText('借贷不平衡')).toBeInTheDocument()

    await fillBalancedLines()
    expect(screen.getByText('借贷平衡')).toBeInTheDocument()
    expect(screen.getAllByText('12,000.00').length).toBeGreaterThanOrEqual(2)
  })

  it('平衡且科目完整时提交制单载荷', async () => {
    const onSave = vi.fn()
    render(VoucherEditor, {
      props: { accounts, periods, defaultPeriod: '2026-12', onSave }
    })

    await fireEvent.update(screen.getByLabelText('凭证摘要'), '支付咨询服务费')
    await fillBalancedLines()
    await fireEvent.click(screen.getByRole('button', { name: '保存草稿' }))

    expect(onSave).toHaveBeenCalledTimes(1)
    const { payload, submit } = onSave.mock.calls[0][0]
    expect(submit).toBe(false)
    expect(payload.summary).toBe('支付咨询服务费')
    expect(payload.lines[0]).toMatchObject({ accountId: 'acc_6602', debit: 12000, credit: 0 })
    expect(payload.lines[1]).toMatchObject({ accountId: 'acc_100201', debit: 0, credit: 12000 })
  })

  it('借贷不平衡时阻止提交并提示差额', async () => {
    const onSave = vi.fn()
    render(VoucherEditor, {
      props: { accounts, periods, defaultPeriod: '2026-12', onSave }
    })

    await fireEvent.update(screen.getByLabelText('分录科目 1'), 'acc_6602')
    await fireEvent.update(screen.getByLabelText('借方金额 1'), '12000')
    await fireEvent.update(screen.getByLabelText('分录科目 2'), 'acc_100201')
    await fireEvent.update(screen.getByLabelText('贷方金额 2'), '10000')
    await fireEvent.click(screen.getByRole('button', { name: '保存并提交审核' }))

    expect(onSave).not.toHaveBeenCalled()
    expect(screen.getByRole('alert')).toHaveTextContent(/借贷不平衡/)
  })

  it('支持增删分录与添加附件占位', async () => {
    render(VoucherEditor, { props: { accounts, periods, defaultPeriod: '2026-12' } })

    await fireEvent.click(screen.getByRole('button', { name: '添加分录' }))
    expect(screen.getAllByLabelText(/分录科目/)).toHaveLength(3)
    await fireEvent.click(screen.getByRole('button', { name: '删除分录 3' }))
    expect(screen.getAllByLabelText(/分录科目/)).toHaveLength(2)

    await fireEvent.click(screen.getByRole('button', { name: '添加附件占位' }))
    expect(screen.getByText('附件占位-1.pdf')).toBeInTheDocument()
  })
})
