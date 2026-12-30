import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import OfferApprovals from '../OfferApprovals.vue'

function offer(overrides = {}) {
  return {
    id: 'off_1',
    candidateId: 'cand_1',
    candidateName: '许文',
    requisitionTitle: '高级前端工程师',
    departmentName: '平台研发部',
    level: 'P6',
    salary: '36K · 14 薪',
    bonus: '3 个月',
    expectedOnboardDate: '2027-01-05',
    status: 'PENDING_APPROVAL',
    createdBy: '徐婷',
    createdAt: '2026-12-17 17:30',
    approver: '',
    approvedAt: '',
    comment: '',
    trail: [{ action: '提交审批', operator: '徐婷', at: '2026-12-17 17:30', comment: '综合面通过' }],
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    offers: vi.fn().mockResolvedValue({
      items: [offer()],
      summary: { pending: 1, approved: 0, rejected: 0 }
    }),
    approveOffer: vi.fn().mockResolvedValue({}),
    rejectOffer: vi.fn().mockResolvedValue({}),
    acceptOffer: vi.fn().mockResolvedValue({}),
    ...overrides
  }
}

describe('Offer 审批', () => {
  it('审批通过时提交审批意见', async () => {
    const client = buildClient()
    render(OfferApprovals, { props: { client, canApprove: true, canWrite: true } })

    expect(await screen.findByText('许文 · 高级前端工程师')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '审批通过' }))
    await fireEvent.update(screen.getByLabelText(/审批意见/), '同意按 P6 录用')
    await fireEvent.click(screen.getByRole('button', { name: '确认通过' }))

    await waitFor(() =>
      expect(client.approveOffer).toHaveBeenCalledWith('off_1', { comment: '同意按 P6 录用' }))
  })

  it('驳回时必须填写原因', async () => {
    const client = buildClient()
    render(OfferApprovals, { props: { client, canApprove: true, canWrite: true } })

    await screen.findByText('许文 · 高级前端工程师')
    await fireEvent.click(screen.getByRole('button', { name: '驳回' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认驳回' }))

    expect(await screen.findByText('驳回 Offer 时请填写原因')).toBeInTheDocument()
    expect(client.rejectOffer).not.toHaveBeenCalled()
  })

  it('缺少 hcm:recruit:approve 时审批按钮禁用并提示原因', async () => {
    const client = buildClient()
    render(OfferApprovals, { props: { client, canApprove: false, canWrite: false } })

    expect(await screen.findByText('许文 · 高级前端工程师')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '审批通过' })).toBeDisabled()
    expect(screen.getByText(/hcm:recruit:approve/)).toBeInTheDocument()
  })
})
