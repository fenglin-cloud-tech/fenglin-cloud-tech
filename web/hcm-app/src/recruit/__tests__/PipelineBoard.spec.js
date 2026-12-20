import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import PipelineBoard from '../PipelineBoard.vue'

function candidate(overrides = {}) {
  return {
    id: 'cand_1',
    name: '林嘉',
    requisitionTitle: '高级前端工程师',
    stage: 'NEW',
    status: 'ACTIVE',
    source: '内推',
    years: 6,
    expectedSalary: '35K',
    owner: '徐婷',
    rating: 4.6,
    nextInterviewAt: '',
    offer: null,
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    candidates: vi.fn().mockResolvedValue({
      items: [candidate()],
      stageCounts: { NEW: 1, SCREENING: 0, INTERVIEW: 0, OFFER: 0, ONBOARD: 0, HIRED: 0 },
      summary: { total: 1, interview: 0, offer: 0, onboard: 0 }
    }),
    requisitions: vi.fn().mockResolvedValue({ items: [] }),
    moveCandidateStage: vi.fn().mockResolvedValue({}),
    ...overrides
  }
}

describe('候选人管道看板', () => {
  it('展示阶段列，并可按阶段推进候选人', async () => {
    const client = buildClient()
    render(PipelineBoard, { props: { client, canWrite: true } })

    expect(await screen.findByText('林嘉')).toBeInTheDocument()
    expect(screen.getByText('新简历')).toBeInTheDocument()
    expect(screen.getByText('待入职')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '推进至初筛' }))

    await waitFor(() =>
      expect(client.moveCandidateStage).toHaveBeenCalledWith('cand_1', 'SCREENING'))
    expect(await screen.findByText(/已流转到「初筛」/)).toBeInTheDocument()
  })

  it('缺少 hcm:recruit:write 时隐藏推进按钮并提示原因', async () => {
    const client = buildClient()
    render(PipelineBoard, { props: { client, canWrite: false } })

    expect(await screen.findByText('林嘉')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /推进至/ })).not.toBeInTheDocument()
    expect(screen.getByText(/缺少/)).toBeInTheDocument()
    expect(screen.getByText(/hcm:recruit:write/)).toBeInTheDocument()
  })
})
