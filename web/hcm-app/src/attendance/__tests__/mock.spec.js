import { describe, expect, it } from 'vitest'
import { createAttendanceMockTransport } from '../mock'
import { monthKey } from '../utils'

function createTransport() {
  return createAttendanceMockTransport({ now: new Date('2026-12-17T09:03:00'), delay: 0 })
}

describe('考勤 mock 传输层', () => {
  it('返回今日考勤、月历与记录，并标记迟到与缺卡', async () => {
    const transport = createTransport()
    const today = await transport.handle('/api/hcm/attendance/today')
    expect(today.status).toBe('NOT_CLOCKED')
    expect(today.shift.name).toContain('标准班')
    expect(today.week).toHaveLength(7)

    const calendar = await transport.handle('/api/hcm/attendance/calendar?month=2026-12')
    const late = calendar.days.find(item => item.date === '2026-12-15')
    const missing = calendar.days.find(item => item.date === '2026-12-16')
    expect(late.status).toBe('LATE')
    expect(late.lateMinutes).toBe(26)
    expect(missing.status).toBe('MISSING')
    expect(missing.missingOut).toBe(true)

    const records = await transport.handle('/api/hcm/attendance/records?month=2026-12&page=1&size=31')
    expect(records.items.length).toBeGreaterThan(5)
    expect(records.items[0].date).toBe('2026-12-17')
  })

  it('打卡要求定位或手工地点，重复打卡返回 409', async () => {
    const transport = createTransport()
    await expect(
      transport.handle('/api/hcm/attendance/clock', { method: 'POST', body: { type: 'IN', location: {} } })
    ).rejects.toMatchObject({ status: 400 })

    const result = await transport.handle('/api/hcm/attendance/clock', {
      method: 'POST',
      body: { type: 'IN', location: { source: 'MANUAL', address: '上海总部 · 丰麟大厦' } }
    })
    expect(result.status).toBe('WORKING')
    expect(result.clock.inAt).toBe('09:03')

    await expect(
      transport.handle('/api/hcm/attendance/clock', {
        method: 'POST',
        body: { type: 'IN', location: { source: 'MANUAL', address: '上海总部 · 丰麟大厦' } }
      })
    ).rejects.toMatchObject({ status: 409 })
  })

  it('请假申请创建、审批与驳回校验', async () => {
    const transport = createTransport()
    const leave = await transport.handle('/api/hcm/attendance/leaves', {
      method: 'POST',
      body: { type: 'ANNUAL', startDate: '2026-12-21', endDate: '2026-12-21', days: 1, reason: '家中有事' }
    })
    expect(leave.status).toBe('PENDING')
    expect(leave.applicant).toBe('张三')

    const approved = await transport.handle(`/api/hcm/attendance/leaves/${leave.id}/approve`, {
      method: 'POST',
      body: { comment: '同意' }
    })
    expect(approved.status).toBe('APPROVED')

    await expect(
      transport.handle(`/api/hcm/attendance/leaves/${leave.id}/approve`, { method: 'POST', body: {} })
    ).rejects.toMatchObject({ status: 409 })

    await expect(
      transport.handle('/api/hcm/attendance/leaves/lv_2026_002/reject', { method: 'POST', body: {} })
    ).rejects.toMatchObject({ status: 400 })
  })

  it('异常申诉与 HR 处理形成闭环', async () => {
    const transport = createTransport()
    const appealed = await transport.handle('/api/hcm/attendance/exceptions/ex_2026_001/appeal', {
      method: 'POST',
      body: { reason: '当日在外勤现场，已提前报备' }
    })
    expect(appealed.status).toBe('APPEALING')

    const resolved = await transport.handle('/api/hcm/attendance/exceptions/ex_2026_001/resolve', {
      method: 'POST',
      body: { result: '改判正常', remark: '外勤记录核实无误' }
    })
    expect(resolved.status).toBe('RESOLVED')
    expect(resolved.resolution.result).toBe('改判正常')
  })

  it('班次与排班支持新增、更新与重复校验', async () => {
    const transport = createTransport()
    const shift = await transport.handle('/api/hcm/attendance/shifts', {
      method: 'POST',
      body: { name: '中班（14:00-22:00）', startTime: '14:00', endTime: '22:00' }
    })
    expect(shift.id).toBeTruthy()

    await expect(
      transport.handle('/api/hcm/attendance/shifts', {
        method: 'POST',
        body: { name: '夜班2', startTime: '18:00', endTime: '09:00' }
      })
    ).rejects.toMatchObject({ status: 400 })

    const shiftList = await transport.handle('/api/hcm/attendance/shifts')
    const target = shiftList.items[0]
    const updated = await transport.handle(`/api/hcm/attendance/shifts/${target.id}`, {
      method: 'PUT',
      body: { name: '标准班（09:00-18:30）', endTime: '18:30' }
    })
    expect(updated.name).toBe('标准班（09:00-18:30）')

    const schedule = await transport.handle('/api/hcm/attendance/schedules', {
      method: 'POST',
      body: { date: '2026-12-27', employeeId: 'emp_1001', shiftId: 'sh_std', remark: '项目冲刺' }
    })
    expect(schedule.employeeName).toBe('张三')

    await expect(
      transport.handle('/api/hcm/attendance/schedules', {
        method: 'POST',
        body: { date: '2026-12-27', employeeId: 'emp_1001', shiftId: 'sh_std' }
      })
    ).rejects.toMatchObject({ status: 409 })
  })

  it('月度汇总月结后锁定，重复月结返回 409', async () => {
    const transport = createTransport()
    const summary = await transport.handle(`/api/hcm/attendance/summary?month=${monthKey()}`)
    expect(summary.status).toBe('OPEN')
    expect(summary.byDepartment.length).toBeGreaterThan(0)

    const closed = await transport.handle(`/api/hcm/attendance/summary/${monthKey()}/close`, {
      method: 'POST',
      body: { operator: '周琳（HR）' }
    })
    expect(closed.status).toBe('CLOSED')
    expect(closed.closedBy).toBe('周琳（HR）')

    await expect(
      transport.handle(`/api/hcm/attendance/summary/${monthKey()}/close`, { method: 'POST', body: {} })
    ).rejects.toMatchObject({ status: 409 })
    await expect(
      transport.handle('/api/hcm/attendance/summary/2030-01/close', { method: 'POST', body: {} })
    ).rejects.toMatchObject({ status: 400 })
  })

  it('团队视图返回成员状态与待审批申请', async () => {
    const transport = createTransport()
    const team = await transport.handle('/api/hcm/attendance/team')
    expect(team.departmentName).toBe('平台研发部')
    expect(team.members.length).toBe(5)
    expect(team.pendingLeaves.length).toBeGreaterThan(0)
    expect(team.pendingOvertimes.length).toBeGreaterThan(0)
  })
})
