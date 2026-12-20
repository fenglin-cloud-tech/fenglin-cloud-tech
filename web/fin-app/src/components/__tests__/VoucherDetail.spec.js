import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import VoucherDetail from '../VoucherDetail.vue'

const voucher = {
  id: 'vch_202612_0002',
  no: '记-2026-12-0002',
  period: '2026-12',
  date: '2026-12-05',
  type: '记',
  status: 'SUBMITTED',
  summary: '支付苏州精密机械供应商货款',
  createdBy: '朱峰',
  createdAt: '2026-12-05T14:20:00+08:00',
  reviewedBy: '',
  postedBy: '',
  debitTotal: 156800,
  creditTotal: 156800,
  balanced: true,
  attachments: [{ name: '付款申请单.pdf', size: 186000 }],
  lines: [
    {
      id: 'l1',
      summary: '支付9月采购货款',
      accountCode: '2202',
      accountName: '应付账款',
      debit: 156800,
      credit: 0,
      auxiliary: { LEGAL_ENTITY: '苏州精密机械有限公司' }
    },
    {
      id: 'l2',
      summary: '基本户转账',
      accountCode: '100201',
      accountName: '基本存款账户',
      debit: 0,
      credit: 156800,
      auxiliary: {}
    }
  ]
}

const actions = {
  edit: { visible: true, allowed: false, reason: '仅草稿状态可修改' },
  submit: { visible: true, allowed: false, reason: '仅草稿状态可提交审核' },
  review: { visible: true, allowed: false, reason: '三权分离：制单人不可审核本人凭证' },
  post: { visible: true, allowed: false, reason: '仅已审核凭证可记账' },
  reverse: { visible: true, allowed: false, reason: '仅已记账凭证可红冲' }
}

describe('凭证详情', () => {
  it('展示分录、借贷合计、附件与制单信息', () => {
    render(VoucherDetail, { props: { voucher, actions, periodName: '2026年12月' } })

    expect(screen.getByText('记-2026-12-0002')).toBeInTheDocument()
    expect(screen.getByText('支付苏州精密机械供应商货款')).toBeInTheDocument()
    expect(screen.getByText('应付账款')).toBeInTheDocument()
    expect(screen.getByText('法人主体：苏州精密机械有限公司')).toBeInTheDocument()
    expect(screen.getAllByText('156,800.00').length).toBeGreaterThanOrEqual(2)
    expect(screen.getByText('付款申请单.pdf')).toBeInTheDocument()
    expect(screen.getByText('朱峰 · 2026-12-05 14:20:00')).toBeInTheDocument()
    expect(screen.getByText('借贷平衡')).toBeInTheDocument()
  })

  it('受三权分离限制的按钮禁用并展示原因', () => {
    render(VoucherDetail, { props: { voucher, actions } })

    const reviewButton = screen.getByRole('button', { name: '审核通过' })
    expect(reviewButton).toBeDisabled()
    expect(reviewButton).toHaveAttribute('title', '三权分离：制单人不可审核本人凭证')
    expect(screen.getByText(/制单人不可审核本人凭证/)).toBeInTheDocument()
    expect(screen.getByText('当前不可执行的操作')).toBeInTheDocument()
  })

  it('可执行时点击按钮抛出 action 事件', async () => {
    const onAction = vi.fn()
    const enabled = {
      ...actions,
      review: { visible: true, allowed: true, reason: '' }
    }
    render(VoucherDetail, { props: { voucher, actions: enabled, onAction } })

    await fireEvent.click(screen.getByRole('button', { name: '审核通过' }))
    expect(onAction).toHaveBeenCalledWith('review')
  })

  it('加载失败展示错误态并支持重试', async () => {
    const onRetry = vi.fn()
    render(VoucherDetail, { props: { voucher: null, error: '网关未就绪', onRetry } })

    expect(screen.getByText('凭证加载失败')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '重新加载' }))
    expect(onRetry).toHaveBeenCalled()
  })
})
