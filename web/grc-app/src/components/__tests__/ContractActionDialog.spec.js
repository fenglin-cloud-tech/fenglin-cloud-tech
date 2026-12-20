import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import ContractActionDialog from '../ContractActionDialog.vue'

const contract = {
  id: 'ctr_006',
  contractNo: 'CR-2026-018',
  name: '区域医疗信息化平台建设合同',
  status: 'PENDING_APPROVAL',
  owner: '陈涛',
  counterpartyName: '星海医疗科技股份有限公司',
  amount: 5200000,
  expireDate: '2027-12-31'
}

describe('合同业务动作弹窗', () => {
  it('审批必须填写意见，驳回时提交 REJECT 决策', async () => {
    const submitHandler = vi.fn().mockResolvedValue({ ...contract, status: 'REJECTED' })
    render(ContractActionDialog, {
      props: { action: 'approve', contract, submitHandler }
    })

    expect(screen.getByRole('heading', { name: '合同审批' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '确认审批' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('请填写审批意见')

    await fireEvent.click(screen.getByRole('button', { name: /驳回修订/ }))
    await fireEvent.update(screen.getByPlaceholderText('请说明需修订的条款与风险点'), '违约责任条款需补充上限')
    await fireEvent.click(screen.getByRole('button', { name: '确认审批' }))

    await waitFor(() => expect(submitHandler).toHaveBeenCalledTimes(1))
    expect(submitHandler).toHaveBeenCalledWith(
      'approve',
      expect.objectContaining({ decision: 'REJECT', comment: '违约责任条款需补充上限' })
    )
  })

  it('续签校验到期日必须晚于当前到期日', async () => {
    const submitHandler = vi.fn()
    render(ContractActionDialog, {
      props: {
        action: 'renew',
        contract: { ...contract, status: 'ACTIVE' },
        submitHandler
      }
    })

    const dateInput = screen.getByLabelText(/续签后到期日/)
    await fireEvent.update(dateInput, '2027-01-01')
    await fireEvent.click(screen.getByRole('button', { name: '确认续签' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('续签到期日期必须晚于当前到期日期')
    expect(submitHandler).not.toHaveBeenCalled()
  })
})
