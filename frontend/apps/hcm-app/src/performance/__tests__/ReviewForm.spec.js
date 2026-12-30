import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import ReviewForm from '../ReviewForm.vue'

function review(overrides = {}) {
  return {
    id: 'rev_1',
    cycleId: 'cyc_1',
    employeeId: 'emp_1001',
    employeeName: '张三',
    departmentName: '平台研发部',
    positionName: '高级前端工程师',
    type: 'SELF',
    typeLabel: '自评',
    reviewerId: 'emp_1001',
    reviewerName: '张三',
    status: 'PENDING',
    dueDate: '2026-12-10',
    scores: { performance: 0, capability: 0, values: 0 },
    overall: '',
    highlights: '',
    improvements: '',
    comment: '',
    submittedAt: '',
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    perfReviews: vi.fn().mockResolvedValue({
      items: [review()],
      summary: { total: 1, submitted: 0, pending: 1, self: 1, manager: 0, peer: 0 }
    }),
    submitReview: vi.fn().mockResolvedValue({}),
    saveReviewDraft: vi.fn().mockResolvedValue({}),
    ...overrides
  }
}

const cycles = [{ id: 'cyc_1', name: '2026 下半年绩效周期', status: 'CALIBRATION' }]

describe('绩效评价表单', () => {
  it('填写自评并提交', async () => {
    const client = buildClient()
    render(ReviewForm, {
      props: { client, cycleId: 'cyc_1', cycles, scope: 'PERSONAL', canWrite: true }
    })

    await fireEvent.click(await screen.findByRole('button', { name: /张三 · 自评/ }))
    await fireEvent.update(screen.getByLabelText('业绩达成（1-5）'), '4.5')
    await fireEvent.update(screen.getByLabelText('专业能力（1-5）'), '4.4')
    await fireEvent.update(screen.getByLabelText('价值观（1-5）'), '4.6')
    await fireEvent.update(screen.getByLabelText('评价等级'), 'A')
    await fireEvent.update(screen.getByLabelText('主要业绩与亮点 *'), '完成工作台 P0 收口与人力微应用扩展。')
    await fireEvent.click(screen.getByRole('button', { name: '提交评价' }))

    await waitFor(() => expect(client.submitReview).toHaveBeenCalledTimes(1))
    expect(client.submitReview.mock.calls[0][0]).toBe('rev_1')
    expect(client.submitReview.mock.calls[0][1]).toMatchObject({
      scores: { performance: 4.5, capability: 4.4, values: 4.6 },
      overall: 'A'
    })
  })

  it('缺少评价等级或亮点时阻止提交', async () => {
    const client = buildClient()
    render(ReviewForm, {
      props: { client, cycleId: 'cyc_1', cycles, scope: 'PERSONAL', canWrite: true }
    })

    await fireEvent.click(await screen.findByRole('button', { name: /张三 · 自评/ }))
    await fireEvent.update(screen.getByLabelText('业绩达成（1-5）'), '4')
    await fireEvent.update(screen.getByLabelText('专业能力（1-5）'), '4')
    await fireEvent.update(screen.getByLabelText('价值观（1-5）'), '4')
    await fireEvent.click(screen.getByRole('button', { name: '提交评价' }))

    expect(await screen.findByText('请选择评价等级')).toBeInTheDocument()
    expect(client.submitReview).not.toHaveBeenCalled()
  })

  it('缺少 hcm:perf:write 时只读提示', async () => {
    const client = buildClient()
    render(ReviewForm, {
      props: { client, cycleId: 'cyc_1', cycles, scope: 'PERSONAL', canWrite: false }
    })

    await fireEvent.click(await screen.findByRole('button', { name: /张三 · 自评/ }))
    expect(screen.getAllByText(/hcm:perf:write/).length).toBeGreaterThan(0)
    expect(screen.queryByRole('button', { name: '提交评价' })).not.toBeInTheDocument()
  })
})
