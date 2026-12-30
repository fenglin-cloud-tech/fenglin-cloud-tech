// 真实接口适配层：把 /api/hcm/attendance/** 的契约响应转换为考勤视图模型。
// 仅真实模式使用；mock 传输层已直接返回视图模型，两者字段保持一致。

import { ATTENDANCE_STATUS_MAP, LEAVE_TYPE_MAP, OVERTIME_TYPE_MAP } from './constants'
import { weekdayLabel } from './utils'

const WEEKDAY_SHORT = ['一', '二', '三', '四', '五', '六', '日']

// 后端未提供打卡地点字典，定位失败时使用内置地点选项，地点文本随打卡记录持久化。
const LOCATION_OPTIONS = [
  '上海总部 · 丰麟大厦',
  '上海张江研发中心',
  '杭州分公司 · 钱江新城',
  '苏州工厂 · 一号车间',
  '远程办公（需备注）'
]

const STATUS_MAP = {
  NORMAL: 'NORMAL',
  COMPLETED: 'NORMAL',
  LATE: 'LATE',
  EARLY_LEAVE: 'EARLY',
  MISSING_CLOCK: 'MISSING',
  ABSENT: 'MISSING',
  NOT_CLOCKED: 'NOT_CLOCKED',
  LEAVE: 'LEAVE',
  REST: 'REST'
}

const EXCEPTION_STATUS_MAP = {
  OPEN: 'OPEN',
  APPEALED: 'APPEALING',
  RESOLVED: 'RESOLVED',
  REJECTED: 'REJECTED'
}

function pad2(value) {
  return String(value).padStart(2, '0')
}

function dateKey(date = new Date()) {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

function num(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function round1(value) {
  return Math.round(num(value) * 10) / 10
}

export function monthBounds(month) {
  if (!month) {
    return {}
  }
  const [year, value] = month.split('-').map(Number)
  const last = new Date(year, value, 0).getDate()
  return { from: `${month}-01`, to: `${month}-${pad2(last)}` }
}

function timeText(value) {
  if (!value) {
    return ''
  }
  const match = String(value).match(/(\d{2}):(\d{2})/)
  return match ? `${match[1]}:${match[2]}` : ''
}

function dateTimeText(value) {
  if (!value) {
    return ''
  }
  const text = String(value)
  const match = text.match(/^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})/)
  if (match) {
    return `${match[1]} ${match[2]}`
  }
  return text
}

function minutesOf(text) {
  if (!text) {
    return 0
  }
  const [hour, minute] = String(text).split(':').map(Number)
  return (hour || 0) * 60 + (minute || 0)
}

function toStatus(raw) {
  const key = String(raw || '').toUpperCase()
  return STATUS_MAP[key] || key || 'REST'
}

function statusLabel(status) {
  return ATTENDANCE_STATUS_MAP[status]?.label || status
}

function workHoursOf(shift) {
  if (!shift || !shift.startTime || !shift.endTime) {
    return 0
  }
  const span = minutesOf(shift.endTime) - minutesOf(shift.startTime)
  return round1(Math.max(0, span - num(shift.breakMinutes)) / 60)
}

export function toShift(raw) {
  if (!raw) {
    return null
  }
  return {
    id: raw.id,
    code: raw.code,
    name: raw.name,
    startTime: timeText(raw.startTime),
    endTime: timeText(raw.endTime),
    breakMinutes: num(raw.breakMinutes),
    flexMinutes: num(raw.flexMinutes),
    lateGraceMinutes: num(raw.lateGraceMinutes),
    earlyGraceMinutes: num(raw.earlyGraceMinutes),
    status: raw.status || 'ACTIVE',
    workHours: num(raw.workHours),
    flexible: num(raw.flexMinutes) > 0,
    locations: [],
    departmentName: '',
    headcount: 0
  }
}

export function toShiftPage(list) {
  return { items: (list || []).map(toShift).filter(Boolean) }
}

export function buildMonthDays(raw, month) {
  const items = raw?.items || []
  const byDate = new Map(items.map(item => [item.date, item]))
  const [year, value] = month.split('-').map(Number)
  const total = new Date(year, value, 0).getDate()
  const today = dateKey()
  const days = []
  for (let day = 1; day <= total; day += 1) {
    const date = `${month}-${pad2(day)}`
    const dateValue = new Date(`${date}T00:00:00`)
    const dow = dateValue.getDay()
    const isWeekend = dow === 0 || dow === 6
    const item = byDate.get(date)
    let status = item ? toStatus(item.status) : 'REST'
    if (item && item.status === 'NOT_CLOCKED' && date > today) {
      status = 'PLANNED'
    }
    const clockIn = item?.inTime || ''
    const clockOut = item?.outTime || ''
    const breakMinutes = item ? num(item.breakMinutes) : 0
    const workHours = clockIn && clockOut && status !== 'LEAVE'
      ? round1(Math.max(0, minutesOf(clockOut) - minutesOf(clockIn) - breakMinutes) / 60)
      : 0
    days.push({
      date,
      day,
      weekday: weekdayLabel(date),
      weekdayShort: WEEKDAY_SHORT[(dow + 6) % 7],
      isToday: date === today,
      isWeekend,
      status,
      statusLabel: statusLabel(status),
      shiftId: item?.shiftId || '',
      shiftName: item?.shiftName || '',
      shiftStart: timeText(item?.shiftStart),
      shiftEnd: timeText(item?.shiftEnd),
      clockIn,
      clockOut,
      workHours,
      lateMinutes: item ? num(item.lateMinutes) : 0,
      earlyMinutes: item ? num(item.earlyMinutes) : 0,
      overtimeHours: item ? num(item.overtimeHours) : 0,
      leaveType: item?.leaveTypeName || '',
      missingOut: Boolean(clockIn && !clockOut)
    })
  }
  return days
}

export function summarizeDays(days) {
  const workdays = (days || []).filter(day =>
    !day.isWeekend && day.status !== 'PLANNED' && day.status !== 'REST'
  )
  const present = workdays.filter(day =>
    ['NORMAL', 'LATE', 'EARLY', 'OVERTIME', 'WORKING'].includes(day.status)
  )
  return {
    workDays: workdays.length,
    presentDays: present.length,
    lateCount: workdays.filter(day => day.lateMinutes > 0).length,
    earlyCount: workdays.filter(day => day.earlyMinutes > 0).length,
    missingCount: workdays.filter(day => day.status === 'MISSING' || day.missingOut).length,
    leaveDays: workdays.filter(day => day.status === 'LEAVE').length,
    overtimeHours: round1(workdays.reduce((sum, day) => sum + num(day.overtimeHours), 0)),
    totalWorkHours: round1(workdays.reduce((sum, day) => sum + num(day.workHours), 0)),
    attendanceRate: workdays.length
      ? round1((present.length / workdays.length) * 100)
      : 0
  }
}

function clocksOf(raw, type) {
  return (raw?.clocks || [])
    .filter(item => item.clockType === type)
    .sort((a, b) => String(a.clockTime).localeCompare(String(b.clockTime)))
}

export function toToday(raw, calendarRaw) {
  const date = raw?.date || dateKey()
  const month = date.slice(0, 7)
  const days = calendarRaw ? buildMonthDays(calendarRaw, month) : []
  const inClock = clocksOf(raw, 'IN')[0] || null
  const outClocks = clocksOf(raw, 'OUT')
  const outClock = outClocks[outClocks.length - 1] || null
  const inAt = timeText(inClock?.clockTime)
  const outAt = timeText(outClock?.clockTime)
  const status = toStatus(raw?.status)
  const shift = raw?.shift
    ? {
        id: raw.shift.id,
        name: raw.shift.name,
        startTime: timeText(raw.shift.startTime),
        endTime: timeText(raw.shift.endTime),
        breakMinutes: num(raw.shift.breakMinutes),
        workHours: workHoursOf({
          startTime: raw.shift.startTime,
          endTime: raw.shift.endTime,
          breakMinutes: raw.shift.breakMinutes
        }),
        locations: []
      }
    : {
        id: '',
        name: status === 'REST' ? '休息日' : '未排班',
        startTime: '--:--',
        endTime: '--:--',
        breakMinutes: 0,
        workHours: 0,
        locations: []
      }
  const workMinutes = inAt && outAt
    ? Math.max(0, minutesOf(outAt) - minutesOf(inAt) - shift.breakMinutes)
    : 0
  const week = days.length
    ? (() => {
        const index = days.findIndex(day => day.date === date)
        const start = Math.max(0, index - ((new Date(`${date}T00:00:00`).getDay() + 6) % 7))
        return days.slice(start, start + 7).map(day => ({
          date: day.date,
          label: day.weekdayShort,
          weekday: day.weekday,
          status: day.status,
          statusLabel: day.statusLabel,
          clockIn: day.clockIn
        }))
      })()
    : []
  const notice = status === 'LEAVE'
    ? '今日为已审批假期，无需打卡'
    : outAt
      ? '今日考勤已完成，如需修正请联系直属经理提交异常申诉'
      : inAt
        ? '已完成上班打卡，下班请记得打卡'
        : `请在 ${shift.startTime} 前完成上班打卡，支持定位与手工地点`
  return {
    date,
    weekday: weekdayLabel(date),
    employee: {
      ...(raw?.employee || {}),
      avatarText: String(raw?.employee?.name || '').slice(-1)
    },
    shift,
    clock: {
      inAt,
      outAt,
      inLocation: inClock?.location || '',
      outLocation: outClock?.location || '',
      source: inClock?.source || '',
      lateMinutes: num(raw?.lateMinutes),
      earlyMinutes: num(raw?.earlyMinutes),
      workMinutes
    },
    location: {
      required: false,
      radius: 0,
      address: inClock?.location || '',
      options: LOCATION_OPTIONS
    },
    status,
    statusLabel: statusLabel(status),
    summary: {
      workMinutes,
      lateMinutes: num(raw?.lateMinutes),
      earlyMinutes: num(raw?.earlyMinutes),
      missingCount: status === 'MISSING' ? 1 : 0,
      overtimeMinutes: Math.max(0, workMinutes - shift.workHours * 60)
    },
    week,
    notice
  }
}

export function toCalendar(raw, params = {}) {
  const month = raw?.month || params.month
  const days = buildMonthDays(raw, month)
  return {
    month,
    employeeId: raw?.employeeId || '',
    days,
    summary: summarizeDays(days)
  }
}

export function toRecords(raw, calendarRaw, month) {
  const days = calendarRaw ? buildMonthDays(calendarRaw, month) : []
  const dayMap = new Map(days.map(day => [day.date, day]))
  const grouped = new Map()
  for (const clock of raw?.items || []) {
    if (!grouped.has(clock.workDate)) {
      grouped.set(clock.workDate, [])
    }
    grouped.get(clock.workDate).push(clock)
  }
  const items = [...grouped.entries()]
    .sort((a, b) => (a[0] < b[0] ? 1 : -1))
    .map(([date, clocks]) => {
      const day = dayMap.get(date) || {}
      const inClocks = clocks
        .filter(item => item.clockType === 'IN')
        .sort((a, b) => String(a.clockTime).localeCompare(String(b.clockTime)))
      const outClocks = clocks
        .filter(item => item.clockType === 'OUT')
        .sort((a, b) => String(a.clockTime).localeCompare(String(b.clockTime)))
      const clockIn = timeText(inClocks[0]?.clockTime)
      const clockOut = timeText(outClocks[outClocks.length - 1]?.clockTime)
      const status = day.status || (clockIn ? 'NORMAL' : 'MISSING')
      return {
        id: `rec_${date}`,
        date,
        weekday: day.weekday || weekdayLabel(date),
        shiftName: day.shiftName || '',
        clockIn,
        clockOut,
        status,
        statusLabel: day.statusLabel || statusLabel(status),
        workHours: day.workHours || 0,
        lateMinutes: day.lateMinutes || 0,
        earlyMinutes: day.earlyMinutes || 0,
        overtimeHours: day.overtimeHours || 0,
        leaveType: day.leaveType || '',
        location: clocks.find(item => item.location)?.location || ''
      }
    })
  return {
    items,
    total: raw?.total ?? items.length,
    summary: summarizeDays(days)
  }
}

export function toLeave(raw) {
  if (!raw) {
    return null
  }
  const code = raw.leaveTypeCode || ''
  return {
    id: raw.id,
    type: code,
    typeLabel: raw.leaveTypeName || LEAVE_TYPE_MAP[code] || '请假',
    leaveTypeId: raw.leaveTypeId,
    startDate: raw.startDate,
    endDate: raw.endDate,
    days: num(raw.days),
    hours: round1(num(raw.days) * 8),
    reason: raw.reason || '',
    status: raw.status,
    applicant: raw.employeeName || '',
    employeeId: raw.employeeId,
    departmentName: '',
    submittedAt: dateTimeText(raw.createdAt),
    approver: raw.approverName || '',
    comment: raw.comment || '',
    handover: ''
  }
}

export function toLeaves(list) {
  return { items: (list || []).map(toLeave).filter(Boolean) }
}

export function toOvertime(raw) {
  if (!raw) {
    return null
  }
  return {
    id: raw.id,
    date: raw.overtimeDate,
    startTime: timeText(raw.startTime),
    endTime: timeText(raw.endTime),
    hours: num(raw.hours),
    type: raw.type,
    typeLabel: OVERTIME_TYPE_MAP[raw.type] || raw.type,
    reason: raw.reason || '',
    status: raw.status,
    compTimeDays: num(raw.compTimeDays),
    compensation: num(raw.compTimeDays) > 0 ? 'COMP_TIME' : 'PAY',
    compensationLabel: num(raw.compTimeDays) > 0 ? '调休' : '加班费',
    applicant: raw.employeeName || '',
    employeeId: raw.employeeId,
    departmentName: '',
    submittedAt: dateTimeText(raw.createdAt),
    approver: raw.approverName || '',
    comment: raw.comment || ''
  }
}

export function toOvertimes(list) {
  return { items: (list || []).map(toOvertime).filter(Boolean) }
}

export function toException(raw) {
  if (!raw) {
    return null
  }
  const status = EXCEPTION_STATUS_MAP[raw.status] || raw.status
  return {
    id: raw.id,
    date: raw.workDate,
    type: raw.type,
    typeLabel: raw.typeLabel || raw.type,
    detail: raw.detail || '',
    status,
    applicant: raw.employeeName || '',
    employeeId: raw.employeeId,
    shiftName: '',
    appeal: raw.appealReason
      ? { reason: raw.appealReason, submittedAt: dateTimeText(raw.appealedAt) }
      : null,
    resolution: raw.resolution || raw.resolvedAt
      ? {
          result: raw.status === 'RESOLVED' ? '改判正常' : '维持原判',
          remark: raw.resolution || '',
          resolvedBy: raw.resolvedBy || '',
          resolvedAt: dateTimeText(raw.resolvedAt)
        }
      : null
  }
}

export function toExceptions(list) {
  const items = (list || []).map(toException).filter(Boolean)
  return {
    items,
    summary: {
      open: items.filter(item => item.status === 'OPEN').length,
      appealing: items.filter(item => item.status === 'APPEALING').length,
      resolved: items.filter(item => item.status === 'RESOLVED').length
    }
  }
}

export function toSchedules(list) {
  return {
    items: (list || []).map(raw => ({
      id: raw.id,
      date: raw.date,
      employeeId: raw.employeeId,
      employeeName: raw.employeeName,
      departmentName: raw.departmentName || '',
      shiftName: raw.shiftName || '',
      shiftStart: timeText(raw.shiftStart),
      shiftEnd: timeText(raw.shiftEnd),
      status: 'CONFIRMED',
      remark: raw.source || ''
    }))
  }
}

export function toSummary(raw) {
  const rows = raw?.employees || []
  const totals = raw?.totals || {}
  const employeeCount = num(totals.employeeCount, rows.length)
  const expectedDays = num(totals.workDays)
  const presentDays = num(totals.presentDays)
  const monthWorkDays = rows.length ? Math.max(...rows.map(row => num(row.workDays))) : expectedDays
  const byDepartment = new Map()
  for (const row of rows) {
    const key = row.departmentName || '未分配部门'
    if (!byDepartment.has(key)) {
      byDepartment.set(key, {
        departmentId: key,
        departmentName: key,
        employeeCount: 0,
        workDays: 0,
        presentDays: 0,
        lateCount: 0,
        earlyCount: 0,
        absentDays: 0,
        leaveDays: 0,
        overtimeHours: 0
      })
    }
    const group = byDepartment.get(key)
    group.employeeCount += 1
    group.workDays += num(row.workDays)
    group.presentDays += num(row.presentDays)
    group.lateCount += num(row.lateCount)
    group.earlyCount += num(row.earlyCount)
    group.absentDays += num(row.absentDays)
    group.leaveDays += num(row.leaveDays)
    group.overtimeHours += num(row.overtimeHours)
  }
  return {
    month: raw?.month,
    status: raw?.status || 'OPEN',
    statusLabel: raw?.status === 'CLOSED' ? '已月结' : '待月结',
    employeeCount,
    workDays: monthWorkDays,
    presentDays,
    attendanceRate: expectedDays ? round1((presentDays / expectedDays) * 100) : 0,
    totalWorkHours: round1(presentDays * 8),
    lateCount: num(totals.lateCount),
    earlyCount: num(totals.earlyCount),
    missingCount: Math.round(num(totals.absentDays)),
    leaveDays: num(totals.leaveDays),
    overtimeHours: num(totals.overtimeHours),
    byDepartment: [...byDepartment.values()].map(group => ({
      departmentId: group.departmentId,
      departmentName: group.departmentName,
      employeeCount: group.employeeCount,
      attendanceRate: group.workDays ? round1((group.presentDays / group.workDays) * 100) : 0,
      lateCount: group.lateCount,
      earlyCount: group.earlyCount,
      missingCount: Math.round(group.absentDays),
      leaveDays: group.leaveDays,
      overtimeHours: round1(group.overtimeHours)
    })),
    closedAt: dateTimeText(raw?.closedAt),
    closedBy: raw?.closedBy || ''
  }
}

export function toClose(raw) {
  const totals = raw?.totals || {}
  const expectedDays = num(totals.workDays)
  const presentDays = num(totals.presentDays)
  return {
    month: raw?.month,
    status: raw?.status || 'CLOSED',
    statusLabel: raw?.status === 'CLOSED' ? '已月结' : '待月结',
    employeeCount: num(raw?.employeeCount),
    workDays: expectedDays,
    presentDays,
    attendanceRate: expectedDays ? round1((presentDays / expectedDays) * 100) : 0,
    lateCount: num(totals.lateCount),
    earlyCount: num(totals.earlyCount),
    missingCount: Math.round(num(totals.absentDays)),
    leaveDays: num(totals.leaveDays),
    overtimeHours: num(totals.overtimeHours),
    byDepartment: [],
    closedAt: dateTimeText(raw?.closedAt),
    closedBy: raw?.closedBy || '',
    comment: raw?.comment || ''
  }
}

export function toTeam(teamRaw, leavesRaw, overtimesRaw, summaryRaw) {
  const rows = teamRaw?.items || []
  const members = rows.map(row => {
    const status = toStatus(row.status)
    return {
      employeeId: row.employeeId,
      name: row.employeeName,
      employeeNo: row.employeeNo,
      positionName: '',
      shiftId: row.shiftId,
      shiftName: row.shiftName || '未排班',
      clockIn: timeText(row.inTime),
      clockOut: timeText(row.outTime),
      status,
      statusLabel: statusLabel(status),
      lateMinutes: num(row.lateMinutes)
    }
  })
  const totals = summaryRaw?.totals || {}
  const employeeCount = num(totals.employeeCount, members.length)
  const expectedDays = num(totals.workDays)
  const presentDays = num(totals.presentDays)
  return {
    date: teamRaw?.date || dateKey(),
    departmentId: '',
    departmentName: rows[0]?.departmentName || '我的团队',
    today: {
      total: members.length,
      onDuty: members.filter(item => ['NORMAL', 'LATE', 'EARLY', 'OVERTIME', 'WORKING'].includes(item.status)).length,
      late: members.filter(item => item.status === 'LATE').length,
      leave: members.filter(item => item.status === 'LEAVE').length,
      missing: members.filter(item => item.status === 'MISSING').length,
      notClocked: members.filter(item => item.status === 'NOT_CLOCKED').length
    },
    month: {
      attendanceRate: expectedDays ? round1((presentDays / expectedDays) * 100) : 0,
      avgWorkHours: employeeCount ? round1((presentDays * 8) / employeeCount) : 0,
      overtimeHours: num(totals.overtimeHours),
      lateCount: num(totals.lateCount),
      leaveDays: num(totals.leaveDays)
    },
    members,
    pendingLeaves: toLeaves(leavesRaw).items.filter(item => item.status === 'PENDING'),
    pendingOvertimes: toOvertimes(overtimesRaw).items.filter(item => item.status === 'PENDING')
  }
}

export function toAttendanceMeta(raw, employees = []) {
  return {
    shifts: (raw?.shifts || []).map(toShift).filter(Boolean),
    templates: raw?.templates || [],
    leaveTypes: (raw?.leaveTypes || []).map(item => ({
      id: item.id,
      value: item.code,
      label: item.name,
      paid: item.paid,
      annualQuota: item.annualQuota,
      requiresBalance: item.requiresBalance
    })),
    leaveBalances: raw?.leaveBalances || [],
    overtimeTypes: (raw?.overtimeTypes || []).map(item => ({ value: item.code, label: item.label })),
    compensationTypes: [
      { value: 'COMP_TIME', label: '调休' },
      { value: 'PAY', label: '加班费' }
    ],
    clockSources: raw?.clockSources || [],
    exceptionTypes: raw?.exceptionTypes || [],
    scheduleSources: raw?.scheduleSources || [],
    locations: LOCATION_OPTIONS,
    employees: employees.map(item => ({
      id: item.id,
      name: item.name,
      employeeNo: item.employeeNo,
      departmentName: item.departmentName || item.department?.name || ''
    })),
    currentEmployee: null
  }
}

export function toClockRequest(body = {}) {
  const location = body.location || {}
  const fallbackKey = `${Date.now()}-${Math.round(Math.random() * 100000)}`
  return {
    clockType: String(body.type || body.clockType || '').toUpperCase(),
    source: location.source === 'GPS' ? 'MOBILE' : 'WEB',
    latitude: location.latitude ?? null,
    longitude: location.longitude ?? null,
    location: location.address || null,
    locationSource: location.source || (location.address ? 'MANUAL' : null),
    remark: body.remark || null,
    idempotencyKey: body.idempotencyKey
      || (typeof crypto !== 'undefined' && crypto.randomUUID ? crypto.randomUUID() : fallbackKey)
  }
}

export function toClockResult(raw) {
  return {
    message: raw?.message || '打卡成功',
    duplicate: Boolean(raw?.duplicate),
    record: raw?.record || null
  }
}

export function toShiftRequest(body = {}, id = '') {
  return {
    id: id || body.id || null,
    code: body.code,
    name: body.name,
    startTime: body.startTime,
    endTime: body.endTime,
    breakMinutes: num(body.breakMinutes, 60),
    flexMinutes: body.flexMinutes ?? (body.flexible ? 30 : 0),
    lateGraceMinutes: num(body.lateGraceMinutes),
    earlyGraceMinutes: num(body.earlyGraceMinutes),
    status: body.status || 'ACTIVE'
  }
}

export function toScheduleRequest(body = {}) {
  const date = body.date
  const dow = new Date(`${date}T00:00:00`).getDay()
  return {
    employeeId: body.employeeId || null,
    departmentId: body.departmentId || null,
    shiftId: body.shiftId || null,
    templateId: body.templateId || null,
    startDate: date,
    endDate: date,
    workdays: [((dow + 6) % 7) + 1],
    source: body.source || 'MANUAL'
  }
}

export function toLeaveRequest(body = {}, leaveTypeId = '') {
  return {
    leaveTypeId: leaveTypeId || body.leaveTypeId || body.type,
    startDate: body.startDate,
    endDate: body.endDate,
    reason: body.reason || null
  }
}

export function toOvertimeRequest(body = {}) {
  return {
    overtimeDate: body.date || body.overtimeDate,
    startTime: body.startTime,
    endTime: body.endTime,
    type: body.type,
    reason: body.reason || null,
    compTime: body.compensation !== 'PAY'
  }
}

export function toResolveRequest(body = {}) {
  return {
    resolution: body.remark || body.resolution || body.result || '已处理',
    accepted: body.result !== '维持原判'
  }
}
