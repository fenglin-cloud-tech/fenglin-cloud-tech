import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import QuoteDetail from './QuoteDetail.vue'

const quote = {
  id: 'quo_1',
  no: 'QUO-2026-0301',
  accountName: '华东智造集团有限公司',
  opportunityName: '智能工厂二期数字化中枢',
  status: 'PENDING_APPROVAL',
  version: 2,
  versionCount: 2,
  owner: '林清',
  validUntil: '2027-01-10',
  taxRate: 0.06,
  discountRate: 0.1,
  gross: 2500,
  net: 2300,
  taxAmount: 138,
  amount: 2438,
  lineCount: 2,
  createdAt: '2026-12-01T10:00:00',
  updatedAt: '2026-12-12T14:00:00',
  lines: [
    { id: 'l1', itemName: '平台订阅', spec: '企业版 / 年', unit: '套', quantity: 2, unitPrice: 1000, discountRate: 0.1 },
    { id: 'l2', itemName: '实施服务', spec: '人天 × 10', unit: '项', quantity: 1, unitPrice: 500, discountRate: 0 }
  ],
  versions: [
    { version: 1, amount: 2650, discountRate: 0.03, status: 'SUPERSEDED', createdAt: '2026-12-01T10:00:00', note: '初版' },
    { version: 2, amount: 2438, discountRate: 0.1, status: 'PENDING_APPROVAL', createdAt: '2026-12-12T14:00:00', note: '调整折扣' }
  ],
  approval: { approver: '', at: '', comment: '', decision: '' },
  remark: ''
}

const fullActions = {
  submit: { visible: true, allowed: true, reason: '' },
  approve: { visible: true, allowed: true, reason: '' },
  newVersion: { visible: true, allowed: false, reason: '待审批或已转合同的报价不可新建版本' },
  convert: { visible: true, allowed: false, reason: '仅已批准的报价可转销售合同' }
}

describe('QuoteDetail 报价详情', () => {
  it('渲染行项目、含税总额与版本历史', () => {
    render(QuoteDetail, {
      props: { quote, loading: false, error: '', actions: fullActions }
    })
    expect(screen.getByText('QUO-2026-0301')).toBeInTheDocument()
    expect(screen.getByText('平台订阅')).toBeInTheDocument()
    expect(screen.getAllByText('¥2,438.00').length).toBeGreaterThan(0)
    expect(screen.getAllByText('V2').length).toBeGreaterThan(0)
    expect(screen.getByText(/调整折扣/)).toBeInTheDocument()
  })

  it('无审批权限时不渲染审批按钮', () => {
    render(QuoteDetail, {
      props: {
        quote,
        loading: false,
        error: '',
        actions: {
          submit: { visible: false, allowed: false, reason: '缺少报价维护权限 crm:quote:write' },
          approve: { visible: false, allowed: false, reason: '缺少报价审批权限 crm:quote:approve' },
          newVersion: { visible: false, allowed: false, reason: '' },
          convert: { visible: false, allowed: false, reason: '' }
        }
      }
    })
    expect(screen.queryByRole('button', { name: '审批通过' })).toBeNull()
    expect(screen.queryByRole('button', { name: '转销售合同' })).toBeNull()
    expect(screen.getByText(/crm:quote:approve/)).toBeInTheDocument()
  })

  it('审批按钮发出通过/驳回事件并携带意见', async () => {
    const { emitted } = render(QuoteDetail, {
      props: { quote, loading: false, error: '', actions: fullActions }
    })
    await fireEvent.update(screen.getByLabelText('审批意见'), '同意折扣')
    await fireEvent.click(screen.getByRole('button', { name: '审批通过' }))
    expect(emitted().approve[0][0]).toEqual({ decision: 'APPROVE', comment: '同意折扣' })
  })

  it('已批准报价可转销售合同', async () => {
    const { emitted } = render(QuoteDetail, {
      props: {
        quote: { ...quote, status: 'APPROVED' },
        loading: false,
        error: '',
        actions: {
          ...fullActions,
          convert: { visible: true, allowed: true, reason: '' }
        }
      }
    })
    await fireEvent.click(screen.getByRole('button', { name: '转销售合同' }))
    expect(emitted().convert).toBeTruthy()
  })
})
