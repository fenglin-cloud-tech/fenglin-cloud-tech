import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import GoalsView from '../GoalsView.vue'

function goal(overrides = {}) {
  return {
    id: 'goal_1',
    cycleId: 'cyc_1',
    ownerId: 'emp_1001',
    ownerName: '张三',
    departmentName: '平台研发部',
    positionName: '高级前端工程师',
    scope: 'INDIVIDUAL',
    type: 'OKR',
    objective: '提升统一工作台首屏性能与稳定性',
    weight: 35,
    progress: 72,
    confidence: 'ON_TRACK',
    status: 'ACTIVE',
    updatedAt: '2026-12-16',
    keyResults: [
      { id: 'kr_1', title: '首屏 LCP 降至 1.8s 以内', target: 1.8, current: 2, unit: 's', weight: 40, progress: 70 }
    ],
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    perfGoals: vi.fn().mockResolvedValue({
      items: [goal()],
      summary: { total: 1, avgProgress: 72, onTrack: 1, atRisk: 0 }
    }),
    updatePerfGoal: vi.fn().mockResolvedValue(goal()),
    createPerfGoal: vi.fn().mockResolvedValue(goal()),
    ...overrides
  }
}

const cycles = [{ id: 'cyc_1', name: '2026 下半年绩效周期', status: 'CALIBRATION' }]

describe('目标与 OKR', () => {
  it('展示目标进度与关键结果，并保存编辑', async () => {
    const client = buildClient()
    render(GoalsView, {
      props: { client, cycleId: 'cyc_1', cycles, scope: 'PERSONAL', canWrite: true }
    })

    expect(await screen.findByText('提升统一工作台首屏性能与稳定性')).toBeInTheDocument()
    expect(screen.getByText('首屏 LCP 降至 1.8s 以内')).toBeInTheDocument()
    expect(screen.getAllByText('72%').length).toBeGreaterThan(0)

    await fireEvent.click(screen.getByRole('button', { name: '编辑目标与进度' }))
    await fireEvent.update(screen.getByLabelText('权重（%）'), '40')
    await fireEvent.click(screen.getByRole('button', { name: '保存目标' }))

    await waitFor(() => expect(client.updatePerfGoal).toHaveBeenCalledTimes(1))
    expect(client.updatePerfGoal.mock.calls[0][0]).toBe('goal_1')
    expect(client.updatePerfGoal.mock.calls[0][1]).toMatchObject({
      objective: '提升统一工作台首屏性能与稳定性',
      weight: 40
    })
  })

  it('缺少 hcm:perf:write 时编辑按钮禁用', async () => {
    const client = buildClient()
    render(GoalsView, {
      props: { client, cycleId: 'cyc_1', cycles, scope: 'PERSONAL', canWrite: false }
    })

    expect(await screen.findByText('提升统一工作台首屏性能与稳定性')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '编辑目标与进度' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '新建目标 / OKR' })).toBeDisabled()
    expect(screen.getByText(/hcm:perf:write/)).toBeInTheDocument()
  })
})
