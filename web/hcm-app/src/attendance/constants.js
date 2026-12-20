// 考勤与排班常量：权限点、视图分段、状态与申请类型
// 与后端考勤 API（/api/hcm/attendance/**）保持语义一致

export const ATT_PERMISSIONS = {
  READ: 'att:read',
  CLOCK: 'att:clock',
  SCHEDULE_WRITE: 'att:schedule:write',
  LEAVE_APPROVE: 'att:leave:approve',
  SUMMARY_CLOSE: 'att:summary:close'
}

export const ATT_SECTIONS = [
  { key: 'home', label: '考勤首页' },
  { key: 'mine', label: '我的考勤' },
  { key: 'requests', label: '申请' },
  { key: 'exceptions', label: '异常申诉' },
  { key: 'team', label: '团队考勤', permission: ATT_PERMISSIONS.LEAVE_APPROVE },
  {
    key: 'admin',
    label: '班次与排班',
    permission: [ATT_PERMISSIONS.SCHEDULE_WRITE, ATT_PERMISSIONS.SUMMARY_CLOSE]
  }
]

export const ATTENDANCE_STATUSES = [
  { value: 'NORMAL', label: '正常', tone: 'ok' },
  { value: 'LATE', label: '迟到', tone: 'warn' },
  { value: 'EARLY', label: '早退', tone: 'warn' },
  { value: 'MISSING', label: '缺卡', tone: 'danger' },
  { value: 'WORKING', label: '上班中', tone: 'info' },
  { value: 'NOT_CLOCKED', label: '未打卡', tone: 'gray' },
  { value: 'LEAVE', label: '请假', tone: 'info' },
  { value: 'OVERTIME', label: '加班', tone: 'info' },
  { value: 'REST', label: '休息', tone: 'gray' },
  { value: 'PLANNED', label: '待出勤', tone: 'gray' }
]

export const ATTENDANCE_STATUS_MAP = ATTENDANCE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const REQUEST_STATUSES = [
  { value: 'PENDING', label: '审批中', tone: 'warn' },
  { value: 'APPROVED', label: '已通过', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CANCELED', label: '已撤销', tone: 'gray' }
]

export const REQUEST_STATUS_MAP = REQUEST_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const LEAVE_TYPES = [
  { value: 'ANNUAL', label: '年假' },
  { value: 'SICK', label: '病假' },
  { value: 'PERSONAL', label: '事假' },
  { value: 'MARRIAGE', label: '婚假' },
  { value: 'COMP', label: '调休' }
]

export const LEAVE_TYPE_MAP = LEAVE_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const OVERTIME_TYPES = [
  { value: 'WORKDAY', label: '工作日加班' },
  { value: 'WEEKEND', label: '休息日加班' },
  { value: 'HOLIDAY', label: '法定节假日加班' }
]

export const OVERTIME_TYPE_MAP = OVERTIME_TYPES.reduce((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

export const COMPENSATION_TYPES = [
  { value: 'COMP_TIME', label: '调休' },
  { value: 'PAY', label: '加班费' }
]

export const EXCEPTION_STATUSES = [
  { value: 'OPEN', label: '待处理', tone: 'warn' },
  { value: 'APPEALING', label: '申诉中', tone: 'info' },
  { value: 'RESOLVED', label: '已处理', tone: 'ok' }
]

export const EXCEPTION_STATUS_MAP = EXCEPTION_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const REQUEST_KINDS = [
  { key: 'leave', label: '请假', desc: '年假、病假、事假与婚假' },
  { key: 'overtime', label: '加班', desc: '工作日、休息日与节假日加班' },
  { key: 'comp', label: '调休', desc: '使用加班时长申请调休' }
]

export const SCOPE_LABELS = {
  employee: '员工自助视图',
  manager: '经理视图',
  hr: 'HR 管理视图'
}

export function attendanceStatusMeta(status) {
  return ATTENDANCE_STATUS_MAP[status] || { value: status || 'UNKNOWN', label: status || '未知', tone: 'gray' }
}

export function requestStatusMeta(status) {
  return REQUEST_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function exceptionStatusMeta(status) {
  return EXCEPTION_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}
