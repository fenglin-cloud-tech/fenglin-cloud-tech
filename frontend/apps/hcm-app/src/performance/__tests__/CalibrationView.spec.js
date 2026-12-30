import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import CalibrationView from '../CalibrationView.vue'

function row(overrides = {}) {
  return {
    id: 'res_1',
    cycleId: 'cyc_1',
    employeeId: 'emp_1001',
    employeeName: '张三',
    departmentId: 'd_rd_platform',
    departmentName: '平台研发部',
    positionName: '高级前端工程师',
    selfScore: 4.5,
    managerScore: 4.3,
    peerScore: 4.2,
    finalScore: 4.35,
    grade: 'A',
    calibratedGrade: '',
    status: 'PENDING',
    remark: '',
    updatedAt: '2026-12-17 10:20',
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    perfCalibration: vi.fn().mockResolvedValue({
      items: [row()],
      distribution: [
        { grade: 'S', label: 'S · 卓越', count: 0, ratio: 0 },
        { grade: 'A', label: 'A · 优秀', count: 1, ratio: 100 }
      ],
      summary: { total: 1, pending: 1, calibrated: 0, published: 0 }
    }),
    calibrateEmployee: vi.fn().mockResolvedValue({}),
    closePerfCycle: vi.fn().mockResolvedValue({}),
    ...overrides
  }
}

const cycles = [{ id: 'cyc_1', name: '2026 下半年绩效周期', status: 'CALIBRATION' }]

describe('校准与结果', () => {
  it('保存校准等级与说明', async () => {
    const client = buildClient()
    render(CalibrationView, {
      props: {
        client,
        cycleId: 'cyc_1',
        cycles,
        scope: 'TEAM',
        canWrite: true,
        canClose: true
      }
    })

    expect(await screen.findByText('张三')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '校准' }))
    await fireEvent.update(screen.getByLabelText('校准等级'), 'S')
    await fireEvent.update(screen.getByLabelText('校准说明 *'), '关键项目贡献突出，校准为 S')
    await fireEvent.click(screen.getByRole('button', { name: '保存校准' }))

    await waitFor(() => expect(client.calibrateEmployee).toHaveBeenCalledWith('emp_1001', {
      grade: 'S',
      remark: '关键项目贡献突出，校准为 S'
    }))
  })

  it('缺少 hcm:perf:close 时不能发布结果', async () => {
    const client = buildClient()
    render(CalibrationView, {
      props: {
        client,
        cycleId: 'cyc_1',
        cycles,
        scope: 'TEAM',
        canWrite: true,
        canClose: false
      }
    })

    await screen.findByText('张三')
    expect(screen.getByRole('button', { name: '发布结果并关闭周期' })).toBeDisabled()
    expect(screen.getByText(/hcm:perf:close/)).toBeInTheDocument()
  })
})
