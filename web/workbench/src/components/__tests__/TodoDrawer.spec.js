import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import TodoDrawer from '../TodoDrawer.vue'
import { session } from '../../store'

const pendingTodo = {
  id: 'td_001',
  title: '报销单 EXP202612010001 待审批',
  type: 'EXPENSE_APPROVAL',
  status: 'PENDING',
  priority: 'HIGH',
  unread: true,
  sourceApp: { appId: 'fl-exp', name: '丰麟云财务·费用报销' },
  applicant: '李思',
  amount: 4860.5,
  currency: 'CNY',
  submittedAt: '2026-12-17T01:20:00Z',
  summary: '华东区域客户拜访差旅费用',
  detail: {
    fields: [{ label: '报销单号', value: 'EXP202612010001' }],
    timeline: [{ at: '2026-12-17T01:20:00Z', text: '李思 提交报销单' }],
    attachments: [{ name: '高铁行程单.pdf', size: '182 KB' }]
  }
}

describe('TodoDrawer 待办详情抽屉', () => {
  beforeEach(() => {
    // 审批按钮按权限点渲染：默认给审批权限，无权限场景单独断言
    session.permissions = ['workbench:read', 'workbench:todo:approve']
  })

  afterEach(() => {
    session.permissions = []
  })

  it('展示待办关键信息与明细', () => {
    render(TodoDrawer, { props: { todo: pendingTodo, open: true } })

    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(screen.getByText('报销单 EXP202612010001 待审批')).toBeInTheDocument()
    expect(screen.getByText('¥4,860.50')).toBeInTheDocument()
    expect(screen.getByText('高铁行程单.pdf')).toBeInTheDocument()
    expect(screen.getByText('李思 提交报销单')).toBeInTheDocument()
  })

  it('通过操作需要二次确认并回传审批意见', async () => {
    const onApprove = vi.fn()
    render(TodoDrawer, { props: { todo: pendingTodo, open: true, onApprove } })

    await fireEvent.click(screen.getByRole('button', { name: '通过' }))
    await fireEvent.update(screen.getByLabelText('审批意见（选填）'), '费用符合预算')
    await fireEvent.click(screen.getByRole('button', { name: '确认通过' }))

    expect(onApprove).toHaveBeenCalledTimes(1)
    expect(onApprove).toHaveBeenCalledWith('费用符合预算')
  })

  it('驳回未填写原因时给出校验提示且不触发提交', async () => {
    const onReject = vi.fn()
    render(TodoDrawer, { props: { todo: pendingTodo, open: true, onReject } })

    await fireEvent.click(screen.getByRole('button', { name: '驳回' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认驳回' }))

    expect(screen.getByText('请填写驳回原因')).toBeInTheDocument()
    expect(onReject).not.toHaveBeenCalled()

    await fireEvent.update(screen.getByLabelText('驳回原因（必填）'), '缺少发票原件')
    await fireEvent.click(screen.getByRole('button', { name: '确认驳回' }))
    expect(onReject).toHaveBeenCalledWith('缺少发票原件')
  })

  it('已处理待办不再显示审批按钮', () => {
    render(TodoDrawer, {
      props: {
        todo: { ...pendingTodo, status: 'APPROVED', resolution: { operator: '张三', action: 'APPROVED', comment: '', resolvedAt: '2026-12-17T02:00:00Z' } },
        open: true
      }
    })

    expect(screen.getByText('该待办已处理，无需重复操作。')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '通过' })).not.toBeInTheDocument()
  })

  it('无审批权限时不渲染审批按钮并给出说明', () => {
    session.permissions = ['workbench:read']
    render(TodoDrawer, { props: { todo: pendingTodo, open: true } })

    expect(screen.queryByRole('button', { name: '通过' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '驳回' })).not.toBeInTheDocument()
    expect(screen.getByTestId('no-approve-permission')).toBeInTheDocument()
  })
})
