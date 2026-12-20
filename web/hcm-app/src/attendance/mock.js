// 考勤与排班演示数据与本地传输层：与 /api/hcm/attendance/** 的请求/响应结构同形
// 仅 mock 模式使用；真实模式一律走网关，不在此文件做字段兜底

import { ATTENDANCE_STATUS_MAP, LEAVE_TYPE_MAP, OVERTIME_TYPE_MAP } from './constants'
import { dateKey, monthKey, pad2, weekdayLabel } from './utils'

const PREFIX = '/api/hcm/attendance'

const EMPLOYEES = [
  { id: 'emp_1001', name: '张三', employeeNo: 'FL2021001', departmentId: 'd_rd_platform', departmentName: '平台研发部', positionName: '高级前端工程师' },
  { id: 'emp_1002', name: '王敏', employeeNo: 'FL2021002', departmentId: 'd_rd_platform', departmentName: '平台研发部', positionName: '平台研发部负责人' },
  { id: 'emp_1015', name: '陈晨', employeeNo: 'FL2024015', departmentId: 'd_rd_platform', departmentName: '平台研发部', positionName: '前端工程师' },
  { id: 'emp_1016', name: '林悦', employeeNo: 'FL2026016', departmentId: 'd_rd_platform', departmentName: '平台研发部', positionName: '后端工程师' },
  { id: 'emp_1025', name: '邓超', employeeNo: 'FL2026025', departmentId: 'd_rd_platform', departmentName: '平台研发部', positionName: '测试开发工程师' },
  { id: 'emp_1005', name: '赵敏', employeeNo: 'FL2022005', departmentId: 'd_rd_product', departmentName: '产品设计部', positionName: '产品设计部负责人' },
  { id: 'emp_1017', name: '黄磊', employeeNo: 'FL2024017', departmentId: 'd_rd_product', departmentName: '产品设计部', positionName: '交互设计师' },
  { id: 'emp_1004', name: '刘洋', employeeNo: 'FL2026014', departmentId: 'd_rd_qa', departmentName: '质量保障部', positionName: '测试工程师' },
  { id: 'emp_1006', name: '周琳', employeeNo: 'FL2020006', departmentId: 'd_hr', departmentName: '人力资源部', positionName: '人力资源部负责人' },
  { id: 'emp_1018', name: '徐婷', employeeNo: 'FL2024018', departmentId: 'd_hr', departmentName: '人力资源部', positionName: '招聘专员' },
  { id: 'emp_1019', name: '朱峰', employeeNo: 'FL2023019', departmentId: 'd_fin', departmentName: '财务部', positionName: '会计' },
  { id: 'emp_1020', name: '高翔', employeeNo: 'FL2024020', departmentId: 'd_ga', departmentName: '综合管理部', positionName: 'IT 运维' },
  { id: 'emp_1021', name: '罗静', employeeNo: 'FL2025021', departmentId: 'd_sales_ka', departmentName: '客户成功部', positionName: '客户成功专员' },
  { id: 'emp_1024', name: '唐磊', employeeNo: 'FL2022024', departmentId: 'd_mfg_prod', departmentName: '生产部', positionName: '生产班组长' }
]

const CURRENT_EMPLOYEE = EMPLOYEES[0]
const TEAM_IDS = ['emp_1001', 'emp_1002', 'emp_1015', 'emp_1016', 'emp_1025']

const LOCATIONS = [
  '上海总部 · 丰麟大厦',
  '上海张江研发中心',
  '杭州分公司 · 钱江新城',
  '苏州工厂 · 一号车间',
  '远程办公（需备注）'
]

const SHIFT_SEED = [
  {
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
  },
  {
    id: 'sh_flex',
    code: 'FLEX',
    name: '弹性班（09:30-18:30）',
    startTime: '09:30',
    endTime: '18:30',
    breakMinutes: 60,
    workHours: 8,
    flexible: true,
    locations: ['上海总部 · 丰麟大厦', '上海张江研发中心'],
    departmentName: '产品设计部',
    headcount: 3
  },
  {
    id: 'sh_early',
    code: 'EARLY',
    name: '早班（08:00-17:00）',
    startTime: '08:00',
    endTime: '17:00',
    breakMinutes: 60,
    workHours: 8,
    flexible: false,
    locations: ['杭州分公司 · 钱江新城'],
    departmentName: '客户成功部',
    headcount: 4
  },
  {
    id: 'sh_mfg',
    code: 'MFG',
    name: '制造早班（07:30-16:30）',
    startTime: '07:30',
    endTime: '16:30',
    breakMinutes: 45,
    workHours: 8,
    flexible: false,
    locations: ['苏州工厂 · 一号车间'],
    departmentName: '生产部',
    headcount: 6
  }
]

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function addDays(date, amount) {
  const next = new Date(date.getTime())
  next.setDate(next.getDate() + amount)
  return next
}

function minutesOf(time) {
  const [hour, minute] = String(time || '00:00').split(':').map(Number)
  return hour * 60 + minute
}

function timeText(minutes) {
  const value = ((Math.round(minutes) % 1440) + 1440) % 1440
  return `${pad2(Math.floor(value / 60))}:${pad2(value % 60)}`
}

function statusLabel(status) {
  return ATTENDANCE_STATUS_MAP[status]?.label || status
}

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
}

function daysInMonth(month) {
  const [year, value] = month.split('-').map(Number)
  return new Date(year, value, 0).getDate()
}

// 演示环境在非工作时段打卡时给出合理的工作时间，避免演示数据出现凌晨打卡
function demoClockMinute(now, kind) {
  const real = now.getHours() * 60 + now.getMinutes()
  if (real >= 7 * 60 + 30 && real <= 19 * 60) {
    return real
  }
  return kind === 'OUT' ? 18 * 60 + 6 : 8 * 60 + 56
}

export function createAttendanceMockTransport(options = {}) {
  const now = options.now instanceof Date ? options.now : new Date()
  const latency = options.delay ?? 90
  const today = dateKey(now)
  const currentMonth = monthKey(now)

  const state = {
    today,
    clock: {
      inAt: '',
      outAt: '',
      inLocation: '',
      outLocation: '',
      source: '',
      lateMinutes: 0,
      earlyMinutes: 0,
      workMinutes: 0
    },
    shifts: clone(SHIFT_SEED),
    leaves: [],
    overtimes: [],
    exceptions: [],
    schedules: [],
    closedMonths: {}
  }

  const teamEmployees = EMPLOYEES.filter(item => TEAM_IDS.includes(item.id))
  const shiftById = id => state.shifts.find(item => item.id === id)

  function currentShift() {
    return state.shifts[0]
  }

  function employeeById(id) {
    return EMPLOYEES.find(item => item.id === id)
  }

  function buildSeedRequests() {
    const at = offset => addDays(now, offset)

    state.leaves = [
      {
        id: 'lv_2026_001',
        type: 'ANNUAL',
        typeLabel: LEAVE_TYPE_MAP.ANNUAL,
        startDate: dateKey(at(-3)),
        endDate: dateKey(at(-3)),
        days: 1,
        hours: 8,
        reason: '家中有事，申请年假一天',
        status: 'PENDING',
        applicant: '林悦',
        employeeId: 'emp_1016',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-1))} 20:16`,
        approver: '',
        comment: '',
        handover: '邓超'
      },
      {
        id: 'lv_2026_002',
        type: 'ANNUAL',
        typeLabel: LEAVE_TYPE_MAP.ANNUAL,
        startDate: dateKey(at(3)),
        endDate: dateKey(at(4)),
        days: 2,
        hours: 16,
        reason: '陪同家人体检，提前安排休假',
        status: 'PENDING',
        applicant: '陈晨',
        employeeId: 'emp_1015',
        departmentName: '平台研发部',
        submittedAt: `${today} 09:24`,
        approver: '',
        comment: '',
        handover: '张三'
      },
      {
        id: 'lv_2026_003',
        type: 'SICK',
        typeLabel: LEAVE_TYPE_MAP.SICK,
        startDate: dateKey(at(-9)),
        endDate: dateKey(at(-9)),
        days: 1,
        hours: 8,
        reason: '感冒发热，医院就诊并休息',
        status: 'APPROVED',
        applicant: '陈晨',
        employeeId: 'emp_1015',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-10))} 08:10`,
        approver: '王敏',
        comment: '已确认就诊记录，注意休息',
        handover: '林悦'
      },
      {
        id: 'lv_2026_006',
        type: 'ANNUAL',
        typeLabel: LEAVE_TYPE_MAP.ANNUAL,
        startDate: dateKey(at(-20)),
        endDate: dateKey(at(-19)),
        days: 2,
        hours: 16,
        reason: '年度年假，回老家探亲',
        status: 'APPROVED',
        applicant: '张三',
        employeeId: 'emp_1001',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-24))} 10:20`,
        approver: '王敏',
        comment: '已确认排班交接',
        handover: '陈晨'
      },
      {
        id: 'lv_2026_007',
        type: 'SICK',
        typeLabel: LEAVE_TYPE_MAP.SICK,
        startDate: dateKey(at(-27)),
        endDate: dateKey(at(-27)),
        days: 1,
        hours: 8,
        reason: '肠胃不适，医院就诊',
        status: 'REJECTED',
        applicant: '张三',
        employeeId: 'emp_1001',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-28))} 08:05`,
        approver: '王敏',
        comment: '缺少就诊证明，请补充后重新提交',
        handover: '林悦'
      },
      {
        id: 'lv_2026_004',
        type: 'COMP',
        typeLabel: LEAVE_TYPE_MAP.COMP,
        startDate: dateKey(at(-2)),
        endDate: dateKey(at(-2)),
        days: 0.5,
        hours: 4,
        reason: '上周六版本上线加班，申请半天调休',
        status: 'APPROVED',
        applicant: '张三',
        employeeId: 'emp_1001',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-3))} 18:42`,
        approver: '王敏',
        comment: '已核对加班记录',
        handover: '陈晨'
      },
      {
        id: 'lv_2026_005',
        type: 'PERSONAL',
        typeLabel: LEAVE_TYPE_MAP.PERSONAL,
        startDate: dateKey(at(-13)),
        endDate: dateKey(at(-13)),
        days: 1,
        hours: 8,
        reason: '办理个人证件',
        status: 'REJECTED',
        applicant: '邓超',
        employeeId: 'emp_1025',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-14))} 19:02`,
        approver: '王敏',
        comment: '当日为版本封版日，请调整时间后重新提交',
        handover: '林悦'
      }
    ]

    state.overtimes = [
      {
        id: 'ot_2026_001',
        date: dateKey(at(-1)),
        startTime: '19:00',
        endTime: '21:30',
        hours: 2.5,
        type: 'WORKDAY',
        typeLabel: OVERTIME_TYPE_MAP.WORKDAY,
        compensation: 'COMP_TIME',
        compensationLabel: '调休',
        reason: '生产环境版本上线值守',
        status: 'PENDING',
        applicant: '邓超',
        employeeId: 'emp_1025',
        departmentName: '平台研发部',
        submittedAt: `${today} 09:36`
      },
      {
        id: 'ot_2026_002',
        date: dateKey(at(-8)),
        startTime: '10:00',
        endTime: '16:00',
        hours: 6,
        type: 'WEEKEND',
        typeLabel: OVERTIME_TYPE_MAP.WEEKEND,
        compensation: 'PAY',
        compensationLabel: '加班费',
        reason: '客户演示环境联调',
        status: 'APPROVED',
        applicant: '张三',
        employeeId: 'emp_1001',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-9))} 17:22`
      },
      {
        id: 'ot_2026_003',
        date: dateKey(at(-15)),
        startTime: '18:30',
        endTime: '21:00',
        hours: 2.5,
        type: 'WORKDAY',
        typeLabel: OVERTIME_TYPE_MAP.WORKDAY,
        compensation: 'COMP_TIME',
        compensationLabel: '调休',
        reason: '月度报表数据校准',
        status: 'APPROVED',
        applicant: '王敏',
        employeeId: 'emp_1002',
        departmentName: '平台研发部',
        submittedAt: `${dateKey(at(-16))} 09:12`
      }
    ]

    state.exceptions = [
      {
        id: 'ex_2026_001',
        date: dateKey(at(-1)),
        type: 'MISSING_OUT',
        typeLabel: '下班缺卡',
        detail: '当日 18:32 未记录下班打卡，系统按缺卡处理',
        shiftName: SHIFT_SEED[0].name,
        status: 'OPEN',
        applicant: '张三',
        employeeId: 'emp_1001',
        appeal: null,
        resolution: null
      },
      {
        id: 'ex_2026_002',
        date: dateKey(at(-6)),
        type: 'LOCATION',
        typeLabel: '定位异常',
        detail: '打卡地点与排班地点偏差 1.8 公里',
        shiftName: SHIFT_SEED[0].name,
        status: 'APPEALING',
        applicant: '张三',
        employeeId: 'emp_1001',
        appeal: {
          reason: '当日在客户现场开会，已提前报备外勤',
          submittedAt: `${dateKey(at(-5))} 09:12`
        },
        resolution: null
      },
      {
        id: 'ex_2026_003',
        date: dateKey(at(-4)),
        type: 'LATE',
        typeLabel: '迟到 26 分钟',
        detail: '09:26 完成上班打卡，晚于班次开始时间',
        shiftName: SHIFT_SEED[0].name,
        status: 'RESOLVED',
        applicant: '陈晨',
        employeeId: 'emp_1015',
        appeal: {
          reason: '地铁 2 号线故障，已在群里同步',
          submittedAt: `${dateKey(at(-4))} 10:05`
        },
        resolution: {
          result: '改判正常',
          remark: '交通故障属实，按不可抗力处理',
          resolvedBy: '王敏',
          resolvedAt: `${dateKey(at(-3))} 14:20`
        }
      },
      {
        id: 'ex_2026_004',
        date: dateKey(at(-10)),
        type: 'EARLY',
        typeLabel: '早退 32 分钟',
        detail: '17:28 完成下班打卡，早于班次结束时间',
        shiftName: SHIFT_SEED[0].name,
        status: 'OPEN',
        applicant: '邓超',
        employeeId: 'emp_1025',
        appeal: null,
        resolution: null
      }
    ]

    state.schedules = []
    for (let index = 0; index < 7; index += 1) {
      const date = addDays(now, index)
      if (date.getDay() === 0 || date.getDay() === 6) {
        continue
      }
      teamEmployees.forEach((employee, memberIndex) => {
        const shift = state.shifts[(memberIndex + index) % 2 === 0 ? 0 : 1]
        state.schedules.push({
          id: `sc_${dateKey(date)}_${employee.id}`,
          date: dateKey(date),
          employeeId: employee.id,
          employeeName: employee.name,
          departmentName: employee.departmentName,
          shiftId: shift.id,
          shiftName: shift.name,
          status: index === 0 ? 'CONFIRMED' : 'PLANNED',
          remark: ''
        })
      })
    }
  }

  buildSeedRequests()

  const MARKS = {
    1: { status: 'MISSING' },
    2: { status: 'LATE', lateMinutes: 26 },
    3: { status: 'LEAVE', leaveType: 'ANNUAL' },
    5: { status: 'EARLY', earlyMinutes: 32 },
    7: { status: 'OVERTIME', overtimeMinutes: 90 },
    9: { status: 'LATE', lateMinutes: 9 },
    12: { status: 'NORMAL' }
  }

  function todayStatus() {
    if (!state.clock.inAt) {
      return 'NOT_CLOCKED'
    }
    if (!state.clock.outAt) {
      return 'WORKING'
    }
    if (state.clock.lateMinutes > 0) {
      return 'LATE'
    }
    if (state.clock.earlyMinutes > 0) {
      return 'EARLY'
    }
    return 'NORMAL'
  }

  function todayMetrics() {
    const shift = currentShift()
    const inAt = state.clock.inAt
    const outAt = state.clock.outAt
    let workMinutes = 0
    if (inAt && outAt) {
      workMinutes = Math.max(0, minutesOf(outAt) - minutesOf(inAt) - shift.breakMinutes)
    }
    return {
      workMinutes,
      lateMinutes: state.clock.lateMinutes,
      earlyMinutes: state.clock.earlyMinutes,
      missingCount: 0,
      overtimeMinutes: Math.max(0, workMinutes - shift.workHours * 60)
    }
  }

  function buildDay(date, month) {
    const dow = date.getDay()
    const key = dateKey(date)
    const isWeekend = dow === 0 || dow === 6
    const isToday = key === today
    const future = key > today
    const pastMonth = month < currentMonth

    if (pastMonth) {
      if (isWeekend) {
        return { date: key, day: date.getDate(), weekday: weekdayLabel(key), isToday, isWeekend, status: 'REST', statusLabel: statusLabel('REST'), clockIn: '', clockOut: '', lateMinutes: 0, earlyMinutes: 0, overtimeHours: 0, workHours: 0, leaveType: '', missingOut: false }
      }
      return {
        date: key,
        day: date.getDate(),
        weekday: weekdayLabel(key),
        isToday,
        isWeekend,
        status: 'NORMAL',
        statusLabel: statusLabel('NORMAL'),
        clockIn: '08:52',
        clockOut: '18:05',
        lateMinutes: 0,
        earlyMinutes: 0,
        overtimeHours: 0,
        workHours: 8,
        leaveType: '',
        missingOut: false
      }
    }

    if (isToday) {
      const status = todayStatus()
      const metrics = todayMetrics()
      return {
        date: key,
        day: date.getDate(),
        weekday: weekdayLabel(key),
        isToday,
        isWeekend,
        status,
        statusLabel: statusLabel(status),
        clockIn: state.clock.inAt,
        clockOut: state.clock.outAt,
        lateMinutes: state.clock.lateMinutes,
        earlyMinutes: state.clock.earlyMinutes,
        overtimeHours: Math.round((metrics.overtimeMinutes / 60) * 10) / 10,
        workHours: Math.round((metrics.workMinutes / 60) * 10) / 10,
        leaveType: '',
        missingOut: Boolean(state.clock.inAt && !state.clock.outAt)
      }
    }

    if (future) {
      const status = isWeekend ? 'REST' : 'PLANNED'
      return { date: key, day: date.getDate(), weekday: weekdayLabel(key), isToday, isWeekend, status, statusLabel: statusLabel(status), clockIn: '', clockOut: '', lateMinutes: 0, earlyMinutes: 0, overtimeHours: 0, workHours: 0, leaveType: '', missingOut: false }
    }

    if (isWeekend) {
      return { date: key, day: date.getDate(), weekday: weekdayLabel(key), isToday, isWeekend, status: 'REST', statusLabel: statusLabel('REST'), clockIn: '', clockOut: '', lateMinutes: 0, earlyMinutes: 0, overtimeHours: 0, workHours: 0, leaveType: '', missingOut: false }
    }

    const offset = Math.round((new Date(`${today}T00:00:00`) - new Date(`${key}T00:00:00`)) / 86400000)
    const mark = MARKS[offset] || { status: 'NORMAL' }
    const base = {
      date: key,
      day: date.getDate(),
      weekday: weekdayLabel(key),
      isToday,
      isWeekend,
      status: mark.status,
      statusLabel: statusLabel(mark.status),
      clockIn: '',
      clockOut: '',
      lateMinutes: mark.lateMinutes || 0,
      earlyMinutes: mark.earlyMinutes || 0,
      overtimeHours: mark.overtimeMinutes ? Math.round((mark.overtimeMinutes / 60) * 10) / 10 : 0,
      workHours: 8,
      leaveType: mark.leaveType || '',
      missingOut: false
    }

    if (mark.status === 'LEAVE') {
      return { ...base, workHours: 0, clockIn: '', clockOut: '' }
    }
    if (mark.status === 'MISSING') {
      return { ...base, clockIn: '08:54', clockOut: '', workHours: 0, missingOut: true }
    }
    if (mark.status === 'LATE') {
      return { ...base, clockIn: timeText(9 * 60 + mark.lateMinutes), clockOut: '18:12' }
    }
    if (mark.status === 'EARLY') {
      return { ...base, clockIn: '08:50', clockOut: timeText(18 * 60 - mark.earlyMinutes) }
    }
    if (mark.status === 'OVERTIME') {
      return { ...base, clockIn: '08:49', clockOut: '20:30', workHours: 9.5 }
    }
    return { ...base, clockIn: '08:52', clockOut: '18:05' }
  }

  function buildDays(month) {
    const days = []
    const total = daysInMonth(month)
    for (let day = 1; day <= total; day += 1) {
      const date = new Date(`${month}-${pad2(day)}T00:00:00`)
      days.push(buildDay(date, month))
    }
    return days
  }

  function summarize(days) {
    const workdays = days.filter(item => !item.isWeekend && item.status !== 'PLANNED' && item.status !== 'REST')
    const present = workdays.filter(item => ['NORMAL', 'LATE', 'EARLY', 'OVERTIME', 'WORKING'].includes(item.status))
    const lateCount = workdays.filter(item => item.lateMinutes > 0).length
    const earlyCount = workdays.filter(item => item.earlyMinutes > 0).length
    const missingCount = workdays.filter(item => item.status === 'MISSING' || item.missingOut).length
    const leaveDays = workdays.filter(item => item.status === 'LEAVE').length
    const overtimeHours = Math.round(workdays.reduce((sum, item) => sum + (item.overtimeHours || 0), 0) * 10) / 10
    const totalWorkHours = Math.round(workdays.reduce((sum, item) => sum + (item.workHours || 0), 0) * 10) / 10
    const attendanceRate = workdays.length ? Math.round((present.length / workdays.length) * 1000) / 10 : 0
    return {
      workDays: workdays.length,
      presentDays: present.length,
      lateCount,
      earlyCount,
      missingCount,
      leaveDays,
      overtimeHours,
      totalWorkHours,
      attendanceRate
    }
  }

  function recordFromDay(day) {
    return {
      id: `rec_${day.date}`,
      date: day.date,
      weekday: day.weekday,
      shiftId: currentShift().id,
      shiftName: currentShift().name,
      clockIn: day.clockIn,
      clockOut: day.clockOut,
      status: day.status,
      statusLabel: day.statusLabel,
      workHours: day.workHours,
      lateMinutes: day.lateMinutes,
      earlyMinutes: day.earlyMinutes,
      overtimeHours: day.overtimeHours,
      leaveType: day.leaveType ? LEAVE_TYPE_MAP[day.leaveType] : '',
      location: day.clockIn ? LOCATIONS[0] : ''
    }
  }

  function recordsOf(month) {
    return buildDays(month)
      .filter(day => !day.isWeekend && day.status !== 'PLANNED' && day.status !== 'REST')
      .map(recordFromDay)
      .sort((a, b) => (a.date < b.date ? 1 : -1))
  }

  function todayPayload() {
    const shift = currentShift()
    const days = buildDays(currentMonth)
    const todayIndex = days.findIndex(item => item.date === today)
    const weekStart = todayIndex - ((new Date(`${today}T00:00:00`).getDay() + 6) % 7)
    const week = days
      .slice(Math.max(0, weekStart), Math.max(0, weekStart) + 7)
      .map(item => ({
        date: item.date,
        label: WEEKDAY_LABELS_SHORT(item.date),
        weekday: item.weekday,
        status: item.status,
        statusLabel: item.statusLabel,
        clockIn: item.clockIn
      }))
    return {
      date: today,
      weekday: weekdayLabel(today),
      employee: {
        ...CURRENT_EMPLOYEE,
        avatarText: CURRENT_EMPLOYEE.name.slice(-1)
      },
      shift: clone(shift),
      clock: { ...state.clock },
      location: {
        required: true,
        radius: 300,
        address: '上海市浦东新区世纪大道 100 号 丰麟大厦',
        options: LOCATIONS
      },
      status: todayStatus(),
      statusLabel: statusLabel(todayStatus()),
      summary: todayMetrics(),
      week,
      notice: state.clock.outAt
        ? '今日考勤已完成，如需修正请联系直属经理提交异常申诉'
        : state.clock.inAt
          ? '已完成上班打卡，下班请记得打卡'
          : '请在 09:00 前完成上班打卡，支持定位与手工地点'
    }
  }

  function teamMemberStatus(employee) {
    if (employee.id === CURRENT_EMPLOYEE.id) {
      return todayStatus()
    }
    return {
      emp_1002: 'WORKING',
      emp_1015: 'LATE',
      emp_1016: 'LEAVE',
      emp_1025: 'NOT_CLOCKED'
    }[employee.id] || 'NORMAL'
  }

  function teamPayload() {
    const members = teamEmployees.map(employee => {
      const status = teamMemberStatus(employee)
      const isCurrent = employee.id === CURRENT_EMPLOYEE.id
      return {
        employeeId: employee.id,
        name: employee.name,
        employeeNo: employee.employeeNo,
        positionName: employee.positionName,
        shiftName: currentShift().name,
        clockIn: isCurrent
          ? state.clock.inAt
          : status === 'NOT_CLOCKED' || status === 'LEAVE'
            ? ''
            : status === 'LATE'
              ? '09:12'
              : '08:48',
        clockOut: isCurrent ? state.clock.outAt : '',
        status,
        statusLabel: statusLabel(status),
        lateMinutes: status === 'LATE' ? 12 : 0
      }
    })
    const onDuty = members.filter(item => ['WORKING', 'NORMAL', 'LATE', 'OVERTIME'].includes(item.status)).length
    return {
      date: today,
      month: currentMonth,
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      today: {
        total: members.length,
        onDuty,
        late: members.filter(item => item.status === 'LATE').length,
        leave: members.filter(item => item.status === 'LEAVE').length,
        missing: members.filter(item => item.status === 'MISSING').length,
        notClocked: members.filter(item => item.status === 'NOT_CLOCKED').length
      },
      month: {
        attendanceRate: 97.2,
        avgWorkHours: 8.1,
        overtimeHours: 12.5,
        lateCount: 2,
        leaveDays: 3
      },
      members,
      pendingLeaves: clone(state.leaves.filter(item => item.status === 'PENDING')),
      pendingOvertimes: clone(state.overtimes.filter(item => item.status === 'PENDING'))
    }
  }

  function summaryPayload(month) {
    const monthDays = buildDays(month)
    const metrics = summarize(monthDays)
    const closed = state.closedMonths[month] || null
    const byDepartment = [
      { departmentId: 'd_rd_platform', departmentName: '平台研发部', employeeCount: 5, attendanceRate: 97.6, lateCount: 2, earlyCount: 1, missingCount: 1, leaveDays: 2, overtimeHours: 9.5 },
      { departmentId: 'd_rd_product', departmentName: '产品设计部', employeeCount: 3, attendanceRate: 99.1, lateCount: 0, earlyCount: 0, missingCount: 0, leaveDays: 1, overtimeHours: 4 },
      { departmentId: 'd_rd_qa', departmentName: '质量保障部', employeeCount: 2, attendanceRate: 98.4, lateCount: 1, earlyCount: 0, missingCount: 0, leaveDays: 0, overtimeHours: 6 },
      { departmentId: 'd_hr', departmentName: '人力资源部', employeeCount: 3, attendanceRate: 100, lateCount: 0, earlyCount: 0, missingCount: 0, leaveDays: 0, overtimeHours: 0 },
      { departmentId: 'd_fin', departmentName: '财务部', employeeCount: 3, attendanceRate: 98.2, lateCount: 0, earlyCount: 1, missingCount: 0, leaveDays: 1, overtimeHours: 12 },
      { departmentId: 'd_ga', departmentName: '综合管理部', employeeCount: 3, attendanceRate: 96.8, lateCount: 1, earlyCount: 0, missingCount: 1, leaveDays: 0, overtimeHours: 3 },
      { departmentId: 'd_sales_ka', departmentName: '客户成功部', employeeCount: 4, attendanceRate: 95.4, lateCount: 2, earlyCount: 1, missingCount: 1, leaveDays: 3, overtimeHours: 8 },
      { departmentId: 'd_mfg_prod', departmentName: '生产部', employeeCount: 6, attendanceRate: 93.7, lateCount: 3, earlyCount: 2, missingCount: 2, leaveDays: 2, overtimeHours: 21.5 }
    ]
    const employeeCount = byDepartment.reduce((sum, item) => sum + item.employeeCount, 0)
    return {
      month,
      status: closed ? 'CLOSED' : 'OPEN',
      statusLabel: closed ? '已月结' : '待月结',
      employeeCount,
      workDays: metrics.workDays,
      attendanceRate: metrics.attendanceRate,
      totalWorkHours: metrics.totalWorkHours,
      lateCount: metrics.lateCount,
      earlyCount: metrics.earlyCount,
      missingCount: metrics.missingCount,
      leaveDays: metrics.leaveDays,
      overtimeHours: metrics.overtimeHours,
      byDepartment,
      closedAt: closed?.closedAt || '',
      closedBy: closed?.closedBy || ''
    }
  }

  function shiftPayload(shift) {
    return {
      ...shift,
      headcount: shift.headcount || 0
    }
  }

  async function handle(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    if (!pathname.startsWith(PREFIX)) {
      throw fail(404, 'FL100404', `考勤 mock 未实现该接口：${verb} ${pathname}`)
    }

    if (latency) {
      await delay(latency)
    }

    if (pathname === `${PREFIX}/meta` && verb === 'GET') {
      return {
        today,
        month: currentMonth,
        currentEmployee: { ...CURRENT_EMPLOYEE, avatarText: CURRENT_EMPLOYEE.name.slice(-1) },
        locations: LOCATIONS,
        shifts: state.shifts.map(shiftPayload),
        leaveTypes: Object.entries(LEAVE_TYPE_MAP).map(([value, label]) => ({ value, label })),
        overtimeTypes: Object.entries(OVERTIME_TYPE_MAP).map(([value, label]) => ({ value, label })),
        compensationTypes: [
          { value: 'COMP_TIME', label: '调休' },
          { value: 'PAY', label: '加班费' }
        ],
        employees: EMPLOYEES.map(item => ({ ...item })),
        teamEmployees: teamEmployees.map(item => ({ ...item }))
      }
    }

    if (pathname === `${PREFIX}/today` && verb === 'GET') {
      return todayPayload()
    }

    if (pathname === `${PREFIX}/clock` && verb === 'POST') {
      const type = String(payload.type || '').toUpperCase()
      if (!['IN', 'OUT'].includes(type)) {
        throw fail(400, 'FL100400', '打卡类型必须为 IN 或 OUT')
      }
      const location = payload.location || {}
      if (!location.address && location.source !== 'GPS') {
        throw fail(400, 'FL100400', '定位失败时请选择打卡地点')
      }
      if (location.source === 'GPS' && (typeof location.latitude !== 'number' || typeof location.longitude !== 'number')) {
        throw fail(400, 'FL100400', '定位数据不完整，请重新定位或手工选择地点')
      }
      const shift = currentShift()
      const minute = demoClockMinute(now, type)
      const time = timeText(minute)

      if (type === 'IN') {
        if (state.clock.inAt) {
          throw fail(409, 'FL100409', `今日已完成上班打卡（${state.clock.inAt}）`)
        }
        state.clock.inAt = time
        state.clock.inLocation = location.address || ''
        state.clock.source = location.source || ''
        state.clock.lateMinutes = Math.max(0, minute - (minutesOf(shift.startTime) + 5))
        return {
          message: `上班打卡成功 ${time}`,
          clock: { ...state.clock },
          status: todayStatus(),
          statusLabel: statusLabel(todayStatus())
        }
      }

      if (!state.clock.inAt) {
        throw fail(409, 'FL100409', '尚未上班打卡，无法下班打卡')
      }
      if (state.clock.outAt) {
        throw fail(409, 'FL100409', `今日已完成下班打卡（${state.clock.outAt}）`)
      }
      state.clock.outAt = time
      state.clock.outLocation = location.address || ''
      state.clock.earlyMinutes = Math.max(0, minutesOf(shift.endTime) - minute)
      const metrics = todayMetrics()
      return {
        message: `下班打卡成功 ${time}`,
        clock: { ...state.clock },
        status: todayStatus(),
        statusLabel: statusLabel(todayStatus()),
        summary: metrics
      }
    }

    if (pathname === `${PREFIX}/records` && verb === 'GET') {
      const month = query.month || currentMonth
      const items = recordsOf(month)
      const page = Math.max(1, Number(query.page) || 1)
      const size = Math.max(1, Number(query.size) || 20)
      const start = (page - 1) * size
      return {
        month,
        items: clone(items.slice(start, start + size)),
        total: items.length,
        page,
        size,
        summary: summarize(buildDays(month))
      }
    }

    if (pathname === `${PREFIX}/calendar` && verb === 'GET') {
      const month = query.month || currentMonth
      const days = buildDays(month)
      return {
        month,
        days: clone(days),
        summary: summarize(days)
      }
    }

    if (pathname === `${PREFIX}/shifts` && verb === 'GET') {
      return { items: clone(state.shifts.map(shiftPayload)), total: state.shifts.length }
    }

    if (pathname === `${PREFIX}/shifts` && verb === 'POST') {
      if (!(payload.name || '').trim()) {
        throw fail(400, 'FL100400', '请输入班次名称')
      }
      if (!payload.startTime || !payload.endTime) {
        throw fail(400, 'FL100400', '请填写班次起止时间')
      }
      if (minutesOf(payload.endTime) <= minutesOf(payload.startTime)) {
        throw fail(400, 'FL100400', '下班时间必须晚于上班时间')
      }
      if (state.shifts.some(item => item.name === payload.name.trim())) {
        throw fail(409, 'FL100409', '班次名称已存在')
      }
      const shift = {
        id: nextId('sh'),
        code: payload.code || `S${state.shifts.length + 1}`,
        name: payload.name.trim(),
        startTime: payload.startTime,
        endTime: payload.endTime,
        breakMinutes: Number(payload.breakMinutes) || 60,
        workHours: Number(payload.workHours) || 8,
        flexible: Boolean(payload.flexible),
        locations: payload.locations?.length ? payload.locations : [LOCATIONS[0]],
        departmentName: payload.departmentName || '',
        headcount: Number(payload.headcount) || 0
      }
      state.shifts.push(shift)
      return clone(shiftPayload(shift))
    }

    const shiftMatch = pathname.match(new RegExp(`^${PREFIX}/shifts/([^/]+)$`))
    if (shiftMatch && verb === 'PUT') {
      const shift = shiftById(shiftMatch[1])
      if (!shift) {
        throw fail(404, 'FL100404', '班次不存在')
      }
      ;['name', 'startTime', 'endTime', 'code', 'departmentName'].forEach(key => {
        if (payload[key] !== undefined) {
          shift[key] = payload[key]
        }
      })
      ;['breakMinutes', 'workHours', 'headcount'].forEach(key => {
        if (payload[key] !== undefined) {
          shift[key] = Number(payload[key]) || 0
        }
      })
      if (payload.flexible !== undefined) {
        shift.flexible = Boolean(payload.flexible)
      }
      if (payload.locations !== undefined) {
        shift.locations = payload.locations
      }
      return clone(shiftPayload(shift))
    }

    if (pathname === `${PREFIX}/schedules` && verb === 'GET') {
      const month = query.month || currentMonth
      const items = state.schedules.filter(item => item.date.startsWith(month))
      return { month, items: clone(items), total: items.length }
    }

    if (pathname === `${PREFIX}/schedules` && verb === 'POST') {
      const employee = employeeById(payload.employeeId)
      const shift = shiftById(payload.shiftId)
      if (!payload.date) {
        throw fail(400, 'FL100400', '请选择排班日期')
      }
      if (!employee) {
        throw fail(400, 'FL100400', '请选择排班员工')
      }
      if (!shift) {
        throw fail(400, 'FL100400', '请选择班次')
      }
      if (state.schedules.some(item => item.date === payload.date && item.employeeId === employee.id)) {
        throw fail(409, 'FL100409', '该员工当日已有排班')
      }
      const schedule = {
        id: nextId('sc'),
        date: payload.date,
        employeeId: employee.id,
        employeeName: employee.name,
        departmentName: employee.departmentName,
        shiftId: shift.id,
        shiftName: shift.name,
        status: 'PLANNED',
        remark: payload.remark || ''
      }
      state.schedules.push(schedule)
      state.schedules.sort((a, b) => (a.date > b.date ? 1 : -1))
      return clone(schedule)
    }

    if (pathname === `${PREFIX}/leaves` && verb === 'GET') {
      let items = [...state.leaves]
      if (query.mine === '1') {
        items = items.filter(item => item.employeeId === CURRENT_EMPLOYEE.id)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      items.sort((a, b) => (a.submittedAt < b.submittedAt ? 1 : -1))
      const page = Math.max(1, Number(query.page) || 1)
      const size = Math.max(1, Number(query.size) || 20)
      const start = (page - 1) * size
      return {
        items: clone(items.slice(start, start + size)),
        total: items.length,
        page,
        size,
        summary: {
          pending: items.filter(item => item.status === 'PENDING').length,
          approved: items.filter(item => item.status === 'APPROVED').length,
          rejected: items.filter(item => item.status === 'REJECTED').length
        }
      }
    }

    if (pathname === `${PREFIX}/leaves` && verb === 'POST') {
      if (!payload.type || !LEAVE_TYPE_MAP[payload.type]) {
        throw fail(400, 'FL100400', '请选择假期类型')
      }
      if (!payload.startDate) {
        throw fail(400, 'FL100400', '请选择开始日期')
      }
      const endDate = payload.endDate || payload.startDate
      if (endDate < payload.startDate) {
        throw fail(400, 'FL100400', '结束日期不能早于开始日期')
      }
      if (!(payload.reason || '').trim()) {
        throw fail(400, 'FL100400', '请填写申请事由')
      }
      const leave = {
        id: nextId('lv'),
        type: payload.type,
        typeLabel: LEAVE_TYPE_MAP[payload.type],
        startDate: payload.startDate,
        endDate,
        days: Number(payload.days) || 1,
        hours: Number(payload.hours) || 8,
        reason: payload.reason.trim(),
        status: 'PENDING',
        applicant: CURRENT_EMPLOYEE.name,
        employeeId: CURRENT_EMPLOYEE.id,
        departmentName: CURRENT_EMPLOYEE.departmentName,
        submittedAt: `${dateKey(now)} ${timeText(now.getHours() * 60 + now.getMinutes())}`,
        approver: '',
        comment: '',
        handover: payload.handover || ''
      }
      state.leaves.unshift(leave)
      return clone(leave)
    }

    const leaveActionMatch = pathname.match(new RegExp(`^${PREFIX}/leaves/([^/]+)/(approve|reject)$`))
    if (leaveActionMatch && verb === 'POST') {
      const leave = state.leaves.find(item => item.id === leaveActionMatch[1])
      if (!leave) {
        throw fail(404, 'FL100404', '请假单不存在')
      }
      if (leave.status !== 'PENDING') {
        throw fail(409, 'FL100409', '该申请已处理，请刷新后重试')
      }
      const approved = leaveActionMatch[2] === 'approve'
      if (!approved && !(payload.comment || payload.reason || '').trim()) {
        throw fail(400, 'FL100400', '驳回时请填写原因')
      }
      leave.status = approved ? 'APPROVED' : 'REJECTED'
      leave.approver = payload.approver || '王敏'
      leave.comment = (payload.comment || payload.reason || '').trim()
      return clone(leave)
    }

    if (pathname === `${PREFIX}/overtimes` && verb === 'GET') {
      let items = [...state.overtimes]
      if (query.mine === '1') {
        items = items.filter(item => item.employeeId === CURRENT_EMPLOYEE.id)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.submittedAt < b.submittedAt ? 1 : -1))
      const page = Math.max(1, Number(query.page) || 1)
      const size = Math.max(1, Number(query.size) || 20)
      const start = (page - 1) * size
      return {
        items: clone(items.slice(start, start + size)),
        total: items.length,
        page,
        size,
        summary: {
          pending: items.filter(item => item.status === 'PENDING').length,
          approvedHours: items
            .filter(item => item.status === 'APPROVED')
            .reduce((sum, item) => sum + item.hours, 0)
        }
      }
    }

    if (pathname === `${PREFIX}/overtimes` && verb === 'POST') {
      if (!payload.date) {
        throw fail(400, 'FL100400', '请选择加班日期')
      }
      if (!payload.startTime || !payload.endTime) {
        throw fail(400, 'FL100400', '请填写加班起止时间')
      }
      if (minutesOf(payload.endTime) <= minutesOf(payload.startTime)) {
        throw fail(400, 'FL100400', '结束时间必须晚于开始时间')
      }
      if (!(payload.reason || '').trim()) {
        throw fail(400, 'FL100400', '请填写加班事由')
      }
      const hours = Math.round(((minutesOf(payload.endTime) - minutesOf(payload.startTime)) / 60) * 10) / 10
      const overtime = {
        id: nextId('ot'),
        date: payload.date,
        startTime: payload.startTime,
        endTime: payload.endTime,
        hours,
        type: payload.type || 'WORKDAY',
        typeLabel: OVERTIME_TYPE_MAP[payload.type || 'WORKDAY'],
        compensation: payload.compensation || 'COMP_TIME',
        compensationLabel: payload.compensation === 'PAY' ? '加班费' : '调休',
        reason: payload.reason.trim(),
        status: 'PENDING',
        applicant: CURRENT_EMPLOYEE.name,
        employeeId: CURRENT_EMPLOYEE.id,
        departmentName: CURRENT_EMPLOYEE.departmentName,
        submittedAt: `${dateKey(now)} ${timeText(now.getHours() * 60 + now.getMinutes())}`
      }
      state.overtimes.unshift(overtime)
      return clone(overtime)
    }

    const overtimeActionMatch = pathname.match(new RegExp(`^${PREFIX}/overtimes/([^/]+)/(approve|reject)$`))
    if (overtimeActionMatch && verb === 'POST') {
      const overtime = state.overtimes.find(item => item.id === overtimeActionMatch[1])
      if (!overtime) {
        throw fail(404, 'FL100404', '加班单不存在')
      }
      if (overtime.status !== 'PENDING') {
        throw fail(409, 'FL100409', '该申请已处理，请刷新后重试')
      }
      const approved = overtimeActionMatch[2] === 'approve'
      if (!approved && !(payload.comment || payload.reason || '').trim()) {
        throw fail(400, 'FL100400', '驳回时请填写原因')
      }
      overtime.status = approved ? 'APPROVED' : 'REJECTED'
      overtime.approver = payload.approver || '王敏'
      overtime.comment = (payload.comment || payload.reason || '').trim()
      return clone(overtime)
    }

    if (pathname === `${PREFIX}/exceptions` && verb === 'GET') {
      let items = [...state.exceptions]
      if (query.mine === '1') {
        items = items.filter(item => item.employeeId === CURRENT_EMPLOYEE.id)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.date < b.date ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          open: items.filter(item => item.status === 'OPEN').length,
          appealing: items.filter(item => item.status === 'APPEALING').length,
          resolved: items.filter(item => item.status === 'RESOLVED').length
        }
      }
    }

    const exceptionMatch = pathname.match(new RegExp(`^${PREFIX}/exceptions/([^/]+)/(appeal|resolve)$`))
    if (exceptionMatch && verb === 'POST') {
      const exception = state.exceptions.find(item => item.id === exceptionMatch[1])
      if (!exception) {
        throw fail(404, 'FL100404', '异常记录不存在')
      }
      if (exceptionMatch[2] === 'appeal') {
        if (exception.status !== 'OPEN') {
          throw fail(409, 'FL100409', '当前状态不可提交申诉')
        }
        if (!(payload.reason || '').trim()) {
          throw fail(400, 'FL100400', '请填写申诉理由')
        }
        exception.status = 'APPEALING'
        exception.appeal = {
          reason: payload.reason.trim(),
          submittedAt: `${dateKey(now)} ${timeText(now.getHours() * 60 + now.getMinutes())}`
        }
        return clone(exception)
      }
      if (exception.status === 'RESOLVED') {
        throw fail(409, 'FL100409', '该异常已处理完成')
      }
      if (!(payload.remark || '').trim()) {
        throw fail(400, 'FL100400', '请填写处理说明')
      }
      exception.status = 'RESOLVED'
      exception.resolution = {
        result: payload.result || '维持原判',
        remark: payload.remark.trim(),
        resolvedBy: payload.resolvedBy || '周琳',
        resolvedAt: `${dateKey(now)} ${timeText(now.getHours() * 60 + now.getMinutes())}`
      }
      return clone(exception)
    }

    if (pathname === `${PREFIX}/summary` && verb === 'GET') {
      const month = query.month || currentMonth
      return summaryPayload(month)
    }

    const closeMatch = pathname.match(new RegExp(`^${PREFIX}/summary/(\\d{4}-\\d{2})/close$`))
    if (closeMatch && verb === 'POST') {
      const month = closeMatch[1]
      if (state.closedMonths[month]) {
        throw fail(409, 'FL100409', '该月已完成月结')
      }
      if (month > currentMonth) {
        throw fail(400, 'FL100400', '不能对未来月份执行月结')
      }
      state.closedMonths[month] = {
        closedAt: `${dateKey(now)} ${timeText(now.getHours() * 60 + now.getMinutes())}`,
        closedBy: payload.operator || '周琳（HR）'
      }
      return summaryPayload(month)
    }

    if (pathname === `${PREFIX}/team` && verb === 'GET') {
      return teamPayload()
    }

    throw fail(404, 'FL100404', `考勤 mock 未实现该接口：${verb} ${pathname}`)
  }

  return {
    handle,
    handles: path => String(path).startsWith(PREFIX),
    state
  }
}

function WEEKDAY_LABELS_SHORT(dateStr) {
  const index = (new Date(`${dateStr}T00:00:00`).getDay() + 6) % 7
  return ['一', '二', '三', '四', '五', '六', '日'][index]
}

export const attendanceMockTransport = createAttendanceMockTransport()
