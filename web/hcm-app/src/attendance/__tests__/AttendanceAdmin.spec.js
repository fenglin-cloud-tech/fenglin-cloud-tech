import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import AttendanceAdmin from '../AttendanceAdmin.vue'
import { monthKey } from '../utils'

const shift = {
  id: 'sh_std',
  code: 'STD',
  name: '标准班（09:00-18:00）',
  startTime: '09:00',
  endTime: '18:00',
  breakMinutes: 60,
  workHours: 8,
  flexible: false,
  locations: ['上海总部 · 丰麟大厦'],
  departmentName: '平台研发部',
  headcount: 5
}

function buildSummary(overrides = {}) {
  return {
    month: monthKey(),
    status: 'OPEN',
    statusLabel: '待月结',
    employeeCount: 29,
    workDays: 22,
    attendanceRate: 97.4,
    totalWorkHours: 4186,
    lateCount: 9,
    earlyCount: 5,
    missingCount: 2,
    leaveDays: 9,
    overtimeHours: 64.5,
    byDepartment: [
      { departmentId: 'd_rd_platform', departmentName: '平台研发部', employeeCount: 5, attendanceRate: 97.6, lateCount: 2, earlyCount: 1, missingCount: 1, leaveDays: 2, overtimeHours: 9.5 }
    ],
    closedAt: '',
    closedBy: '',
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    attendanceShifts: vi.fn().mockResolvedValue({ items: [shift], total: 1 }),
    attendanceSchedules: vi.fn().mockResolvedValue({ items: [], total: 0 }),
    attendanceSummary: vi.fn().mockResolvedValue(buildSummary()),
    closeAttendanceSummary: vi.fn().mockResolvedValue(buildSummary({ status: 'CLOSED', statusLabel: '已月结', closedAt: '2026-12-31 18:20', closedBy: '周琳' })),
    createAttendanceShift: vi.fn().mockResolvedValue({ ...shift, id: 'sh_new', name: '夜班（22:00-06:00）' }),
    updateAttendanceShift: vi.fn().mockResolvedValue(shift),
    createAttendanceSchedule: vi.fn().mockResolvedValue({ id: 'sc_new' }),
    ...overrides
  }
}

describe('班次与排班（HR 视图）', () => {
  it('展示班次列表并支持新建班次', async () => {
    const client = buildClient()
    render(AttendanceAdmin, {
      props: { client, meta: { currentEmployee: { name: '周琳' }, employees: [] }, canSchedule: true, canClose: true }
    })

    expect(await screen.findByText('标准班（09:00-18:00）')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '新建班次' }))
    await fireEvent.update(screen.getByLabelText('班次名称'), '夜班（22:00-06:00）')
    await fireEvent.click(screen.getByRole('button', { name: '保存班次' }))

    await waitFor(() => expect(client.createAttendanceShift).toHaveBeenCalledTimes(1))
    expect(client.createAttendanceShift.mock.calls[0][0]).toMatchObject({ name: '夜班（22:00-06:00）' })
  })

  it('月度汇总展示部门数据，月结需二次确认并调用月结接口', async () => {
    const client = buildClient()
    render(AttendanceAdmin, {
      props: { client, meta: null, canSchedule: false, canClose: true }
    })

    await screen.findByText('标准班（09:00-18:00）')
    await fireEvent.click(screen.getByRole('tab', { name: '月结' }))

    expect(await screen.findByText('考勤月结')).toBeInTheDocument()
    expect(screen.getAllByText('97.4%').length).toBeGreaterThan(0)

    await fireEvent.click(screen.getByRole('button', { name: '执行月结' }))
    expect(screen.getByText('确认执行月结？')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '确认月结' }))

    await waitFor(() => expect(client.closeAttendanceSummary).toHaveBeenCalledTimes(1))
    expect(client.closeAttendanceSummary.mock.calls[0][0]).toBe(monthKey())
    expect(await screen.findByText(/已月结，数据锁定并同步薪酬核算/)).toBeInTheDocument()
  })

  it('已月结月份不再提供月结入口', async () => {
    const client = buildClient({
      attendanceSummary: vi.fn().mockResolvedValue(buildSummary({ status: 'CLOSED', statusLabel: '已月结', closedAt: '2026-12-31 18:20', closedBy: '周琳' }))
    })
    render(AttendanceAdmin, {
      props: { client, meta: null, canSchedule: false, canClose: true }
    })

    await screen.findByText('标准班（09:00-18:00）')
    await fireEvent.click(screen.getByRole('tab', { name: '月结' }))

    expect(await screen.findByText(/本月已完成月结/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '执行月结' })).not.toBeInTheDocument()
  })
})
