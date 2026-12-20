import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import AttendanceTeam from '../AttendanceTeam.vue'

function buildTeam() {
  return {
    date: '2026-12-17',
    month: '2026-12',
    departmentId: 'd_rd_platform',
    departmentName: '平台研发部',
    today: { total: 5, onDuty: 3, late: 1, leave: 1, missing: 0, notClocked: 1 },
    month: { attendanceRate: 97.2, avgWorkHours: 8.1, overtimeHours: 12.5, lateCount: 2, leaveDays: 3 },
    members: [
      { employeeId: 'emp_1002', name: '王敏', employeeNo: 'FL2021002', positionName: '平台研发部负责人', shiftName: '标准班（09:00-18:00）', clockIn: '08:48', clockOut: '', status: 'WORKING', statusLabel: '上班中', lateMinutes: 0 },
      { employeeId: 'emp_1015', name: '陈晨', employeeNo: 'FL2024015', positionName: '前端工程师', shiftName: '标准班（09:00-18:00）', clockIn: '09:12', clockOut: '', status: 'LATE', statusLabel: '迟到', lateMinutes: 12 },
      { employeeId: 'emp_1016', name: '林悦', employeeNo: 'FL2026016', positionName: '后端工程师', shiftName: '标准班（09:00-18:00）', clockIn: '', clockOut: '', status: 'LEAVE', statusLabel: '请假', lateMinutes: 0 }
    ],
    pendingLeaves: [
      {
        id: 'lv_2026_001',
        type: 'ANNUAL',
        typeLabel: '年假',
        startDate: '2026-12-18',
        endDate: '2026-12-18',
        hours: 8,
        reason: '家中有事，申请年假一天',
        status: 'PENDING',
        applicant: '林悦'
      }
    ],
    pendingOvertimes: [
      {
        id: 'ot_2026_001',
        date: '2026-12-16',
        startTime: '19:00',
        endTime: '21:30',
        hours: 2.5,
        compensationLabel: '调休',
        reason: '生产环境版本上线值守',
        status: 'PENDING',
        applicant: '邓超'
      }
    ]
  }
}

function buildClient(overrides = {}) {
  return {
    attendanceTeam: vi.fn().mockResolvedValue(buildTeam()),
    approveAttendanceLeave: vi.fn().mockResolvedValue({ id: 'lv_2026_001', status: 'APPROVED' }),
    rejectAttendanceLeave: vi.fn().mockResolvedValue({ id: 'lv_2026_001', status: 'REJECTED' }),
    approveAttendanceOvertime: vi.fn().mockResolvedValue({ id: 'ot_2026_001', status: 'APPROVED' }),
    rejectAttendanceOvertime: vi.fn().mockResolvedValue({ id: 'ot_2026_001', status: 'REJECTED' }),
    ...overrides
  }
}

describe('团队考勤（经理视图）', () => {
  it('展示团队今日与本月出勤、成员状态与待审批申请', async () => {
    render(AttendanceTeam, { props: { client: buildClient(), canApprove: true } })

    expect(await screen.findByText('平台研发部 · 今日出勤')).toBeInTheDocument()
    expect(screen.getByText('97.2%')).toBeInTheDocument()
    expect(screen.getByText('陈晨')).toBeInTheDocument()
    expect(screen.getByText(/生产环境版本上线值守/)).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: '通过' })).toHaveLength(2)
  })

  it('通过请假申请后调用审批接口并刷新团队数据', async () => {
    const client = buildClient()
    render(AttendanceTeam, { props: { client, canApprove: true } })

    await screen.findByText('平台研发部 · 今日出勤')
    const approveButtons = screen.getAllByRole('button', { name: '通过' })
    await fireEvent.click(approveButtons[0])
    await fireEvent.update(screen.getByLabelText('审批意见'), '已确认排班安排')
    await fireEvent.click(screen.getByRole('button', { name: '确认' }))

    await waitFor(() => expect(client.approveAttendanceLeave).toHaveBeenCalledTimes(1))
    expect(client.approveAttendanceLeave.mock.calls[0]).toEqual(['lv_2026_001', { comment: '已确认排班安排' }])
    await waitFor(() => expect(client.attendanceTeam).toHaveBeenCalledTimes(2))
  })

  it('驳回时必须填写原因，填写后提交驳回接口', async () => {
    const client = buildClient()
    render(AttendanceTeam, { props: { client, canApprove: true } })

    await screen.findByText('平台研发部 · 今日出勤')
    await fireEvent.click(screen.getAllByRole('button', { name: '驳回' })[0])
    await fireEvent.click(screen.getByRole('button', { name: '确认' }))

    expect(screen.getByText('请填写驳回原因')).toBeInTheDocument()
    expect(client.rejectAttendanceLeave).not.toHaveBeenCalled()

    await fireEvent.update(screen.getByLabelText('驳回原因'), '当日为版本封版日，请调整时间')
    await fireEvent.click(screen.getByRole('button', { name: '确认' }))

    await waitFor(() => expect(client.rejectAttendanceLeave).toHaveBeenCalledTimes(1))
    expect(client.rejectAttendanceLeave.mock.calls[0][0]).toBe('lv_2026_001')
  })

  it('无审批权限时仅展示待审批列表', async () => {
    render(AttendanceTeam, { props: { client: buildClient(), canApprove: false } })

    await screen.findByText('平台研发部 · 今日出勤')
    expect(screen.queryByRole('button', { name: '通过' })).not.toBeInTheDocument()
    expect(screen.getByText(/生产环境版本上线值守/)).toBeInTheDocument()
  })
})
