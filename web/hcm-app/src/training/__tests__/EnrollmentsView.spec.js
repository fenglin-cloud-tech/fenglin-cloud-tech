import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import EnrollmentsView from '../EnrollmentsView.vue'

function enrollment(overrides = {}) {
  return {
    id: 'enr_7003',
    employeeId: 'emp_1004',
    employeeName: '刘洋',
    departmentName: '质量保障部',
    courseId: 'crs_9001',
    courseTitle: '云原生安全开发规范',
    sessionId: 'ses_8001',
    sessionName: '12-10 安全开发规范第 4 期',
    type: 'ASSIGNED',
    status: 'PENDING',
    appliedAt: '2026-12-16 16:40',
    approverName: '',
    approvedAt: '',
    comment: '',
    creditHours: 8,
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    trainingEnrollments: vi.fn().mockResolvedValue({
      items: [enrollment()],
      summary: { total: 1, pending: 1, approved: 0, completed: 0, rejected: 0 }
    }),
    trainingCourses: vi.fn().mockResolvedValue({ items: [] }),
    trainingSessions: vi.fn().mockResolvedValue({ items: [] }),
    approveTrainingEnrollment: vi.fn().mockResolvedValue(enrollment({ status: 'APPROVED' })),
    rejectTrainingEnrollment: vi.fn().mockResolvedValue(enrollment({ status: 'REJECTED' })),
    createTrainingEnrollment: vi.fn().mockResolvedValue(enrollment()),
    ...overrides
  }
}

describe('报名与审批', () => {
  it('无 hcm:training:publish 时审批按钮禁用但可提交本人报名', async () => {
    render(EnrollmentsView, {
      props: { client: buildClient(), canApprove: false }
    })

    expect(await screen.findByText('刘洋')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '审批' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '报名课程' })).not.toBeDisabled()
    expect(screen.getByText(/hcm:training:publish/)).toBeInTheDocument()
  })

  it('有审批权限时通过与驳回回写接口', async () => {
    const client = buildClient()
    render(EnrollmentsView, {
      props: { client, canApprove: true }
    })

    expect(await screen.findByText('刘洋')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '审批' }))
    expect(screen.getByRole('dialog', { name: '报名审批' })).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('审批意见'), '材料齐全，同意参训。')
    await fireEvent.click(screen.getByRole('button', { name: '审批通过' }))

    await waitFor(() => expect(client.approveTrainingEnrollment).toHaveBeenCalledTimes(1))
    expect(client.approveTrainingEnrollment.mock.calls[0][0]).toBe('enr_7003')
    expect(client.approveTrainingEnrollment.mock.calls[0][1]).toMatchObject({
      comment: '材料齐全，同意参训。'
    })
  })
})
