import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen, waitFor } from '@testing-library/vue'
import AttendanceHome from '../AttendanceHome.vue'

function buildToday(overrides = {}) {
  return {
    date: '2026-12-17',
    weekday: '周四',
    employee: { id: 'emp_1001', name: '张三', employeeNo: 'FL2021001', departmentName: '平台研发部', positionName: '高级前端工程师' },
    shift: {
      id: 'sh_std',
      name: '标准班（09:00-18:00）',
      startTime: '09:00',
      endTime: '18:00',
      breakMinutes: 60,
      locations: ['上海总部 · 丰麟大厦']
    },
    clock: { inAt: '', outAt: '', inLocation: '', outLocation: '' },
    location: {
      required: true,
      radius: 300,
      address: '上海市浦东新区世纪大道 100 号 丰麟大厦',
      options: ['上海总部 · 丰麟大厦', '远程办公（需备注）']
    },
    status: 'NOT_CLOCKED',
    statusLabel: '未打卡',
    summary: { workMinutes: 0, lateMinutes: 0, earlyMinutes: 0, missingCount: 0, overtimeMinutes: 0 },
    week: [
      { date: '2026-12-14', label: '一', status: 'NORMAL', statusLabel: '正常', clockIn: '08:52' },
      { date: '2026-12-15', label: '二', status: 'LATE', statusLabel: '迟到', clockIn: '09:26' },
      { date: '2026-12-16', label: '三', status: 'MISSING', statusLabel: '缺卡', clockIn: '08:54' },
      { date: '2026-12-17', label: '四', status: 'NOT_CLOCKED', statusLabel: '未打卡', clockIn: '' }
    ],
    notice: '请在 09:00 前完成上班打卡，支持定位与手工地点',
    ...overrides
  }
}

function buildClient(overrides = {}) {
  return {
    attendanceToday: vi.fn().mockResolvedValue(buildToday()),
    clockAttendance: vi.fn().mockResolvedValue({ message: '上班打卡成功 08:56' }),
    ...overrides
  }
}

function stubGeolocation(impl) {
  Object.defineProperty(window.navigator, 'geolocation', {
    configurable: true,
    value: { getCurrentPosition: impl }
  })
}

describe('考勤首页', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('展示今日班次与状态，定位成功后以 GPS 打卡', async () => {
    stubGeolocation(success =>
      success({ coords: { latitude: 31.2304, longitude: 121.4737, accuracy: 35 } })
    )
    const client = buildClient()
    render(AttendanceHome, { props: { client, canClock: true } })

    expect(await screen.findByText('标准班（09:00-18:00）')).toBeInTheDocument()
    expect(screen.getAllByText('未打卡').length).toBeGreaterThan(0)
    expect(await screen.findByText(/定位成功，精度约 35 米/)).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '上班打卡' }))

    await waitFor(() => expect(client.clockAttendance).toHaveBeenCalledTimes(1))
    expect(client.clockAttendance.mock.calls[0][0]).toMatchObject({
      type: 'IN',
      location: { source: 'GPS', latitude: 31.2304, longitude: 121.4737 }
    })
    expect(await screen.findByText(/上班打卡成功 08:56/)).toBeInTheDocument()
  })

  it('定位失败时退化为手工选择地点，并以 MANUAL 来源提交', async () => {
    stubGeolocation((success, failure) => failure({ code: 1 }))
    const client = buildClient()
    render(AttendanceHome, { props: { client, canClock: true } })

    expect(await screen.findByText(/定位权限被拒绝/)).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('手工选择打卡地点'), '远程办公（需备注）')
    await fireEvent.update(screen.getByLabelText('打卡备注'), '家中网络故障，远程处理线上问题')

    await fireEvent.click(screen.getByRole('button', { name: '上班打卡' }))

    await waitFor(() => expect(client.clockAttendance).toHaveBeenCalledTimes(1))
    expect(client.clockAttendance.mock.calls[0][0]).toMatchObject({
      type: 'IN',
      location: { source: 'MANUAL', address: '远程办公（需备注）' },
      remark: '家中网络故障，远程处理线上问题'
    })
  })

  it('缺少 att:clock 权限时禁用打卡按钮并提示', async () => {
    stubGeolocation(success => success({ coords: { latitude: 31.2, longitude: 121.5, accuracy: 20 } }))
    const client = buildClient()
    render(AttendanceHome, { props: { client, canClock: false } })

    expect(await screen.findByText('标准班（09:00-18:00）')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '上班打卡' })).toBeDisabled()
    expect(screen.getByText(/缺少/)).toBeInTheDocument()
    expect(client.clockAttendance).not.toHaveBeenCalled()
  })

  it('打卡接口失败时展示错误信息', async () => {
    stubGeolocation(success => success({ coords: { latitude: 31.2, longitude: 121.5, accuracy: 20 } }))
    const client = buildClient({
      clockAttendance: vi.fn().mockRejectedValue(new Error('定位超出考勤范围 300 米'))
    })
    render(AttendanceHome, { props: { client, canClock: true } })

    await screen.findByText('标准班（09:00-18:00）')
    await fireEvent.click(screen.getByRole('button', { name: '上班打卡' }))

    expect(await screen.findByText('定位超出考勤范围 300 米')).toBeInTheDocument()
  })
})
