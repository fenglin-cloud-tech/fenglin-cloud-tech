import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import AttendanceMine from '../AttendanceMine.vue'

function buildDays() {
  const days = []
  for (let day = 1; day <= 17; day += 1) {
    days.push({
      date: `2026-12-${String(day).padStart(2, '0')}`,
      day,
      weekday: day === 15 ? '周二' : '周三',
      isToday: day === 17,
      isWeekend: false,
      status: 'NORMAL',
      statusLabel: '正常',
      clockIn: '08:52',
      clockOut: '18:05',
      lateMinutes: 0,
      earlyMinutes: 0,
      overtimeHours: 0,
      workHours: 8,
      leaveType: '',
      missingOut: false
    })
  }
  Object.assign(days[14], { status: 'LATE', statusLabel: '迟到', clockIn: '09:26', lateMinutes: 26 })
  Object.assign(days[15], { status: 'MISSING', statusLabel: '缺卡', clockOut: '', workHours: 0, missingOut: true })
  Object.assign(days[16], { status: 'NOT_CLOCKED', statusLabel: '未打卡', clockIn: '', clockOut: '', workHours: 0 })
  return days
}

function buildClient(overrides = {}) {
  return {
    attendanceCalendar: vi.fn().mockResolvedValue({
      month: '2026-12',
      days: buildDays(),
      summary: { workDays: 12, attendanceRate: 96.4, lateCount: 1, earlyCount: 0, missingCount: 1, leaveDays: 0, overtimeHours: 1.5, totalWorkHours: 88 }
    }),
    attendanceRecords: vi.fn().mockResolvedValue({
      month: '2026-12',
      items: [
        { id: 'rec_15', date: '2026-12-15', weekday: '周二', shiftName: '标准班（09:00-18:00）', clockIn: '09:26', clockOut: '18:10', status: 'LATE', statusLabel: '迟到', workHours: 8, lateMinutes: 26, earlyMinutes: 0, leaveType: '' },
        { id: 'rec_16', date: '2026-12-16', weekday: '周三', shiftName: '标准班（09:00-18:00）', clockIn: '08:54', clockOut: '', status: 'MISSING', statusLabel: '缺卡', workHours: 0, lateMinutes: 0, earlyMinutes: 0, leaveType: '' }
      ],
      total: 2,
      summary: { attendanceRate: 96.4, lateCount: 1, earlyCount: 0, missingCount: 1, leaveDays: 0 }
    }),
    ...overrides
  }
}

describe('我的考勤', () => {
  it('渲染月历标记、记录列表，并支持按日查看详情', async () => {
    render(AttendanceMine, { props: { client: buildClient() } })

    expect(await screen.findByText('考勤月历')).toBeInTheDocument()
    expect(screen.getByText('迟到 26 分')).toBeInTheDocument()
    expect(screen.getAllByText('缺卡').length).toBeGreaterThan(0)

    await fireEvent.click(screen.getByLabelText('2026-12-15 周二 迟到'))

    expect(await screen.findByText('26 / 0 分钟')).toBeInTheDocument()
    expect(screen.getByText('2026-12-15 周二')).toBeInTheDocument()
  })

  it('加载失败展示错误态，重试后恢复月历', async () => {
    const client = buildClient()
    client.attendanceCalendar.mockRejectedValueOnce(new Error('考勤服务暂不可用'))

    render(AttendanceMine, { props: { client } })

    expect(await screen.findByText('考勤服务暂不可用')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '重新加载' }))

    await waitFor(() => expect(client.attendanceCalendar).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('考勤月历')).toBeInTheDocument()
  })
})
