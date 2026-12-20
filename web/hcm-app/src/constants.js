// 组织人事应用常量：状态、用工类型、标签与视图配置
// 与 ecosystem/contracts/openapi/hcm.yaml（后端维护）保持语义一致

export const EMPLOYEE_STATUSES = [
  { value: 'ACTIVE', label: '在职', tone: 'ok' },
  { value: 'PROBATION', label: '试用期', tone: 'warn' },
  { value: 'PENDING_ONBOARD', label: '待入职', tone: 'info' },
  { value: 'OFFBOARDED', label: '已离职', tone: 'gray' }
]

export const EMPLOYEE_STATUS_META = EMPLOYEE_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const CONTRACT_TYPES = ['固定期限', '无固定期限', '实习协议', '劳务派遣']
export const EMPLOYMENT_TYPES = ['全职', '实习', '外包', '劳务']
export const GENDERS = ['男', '女']
export const REGULARIZE_RESULTS = ['通过', '延长试用']
export const OFFBOARD_TYPES = ['主动离职', '协商解除', '辞退', '退休']

export const TABS = [
  { key: 'org', label: '组织架构' },
  { key: 'roster', label: '员工花名册' },
  { key: 'recruit', label: '招聘与人才', permission: 'hcm:recruit:read' },
  { key: 'performance', label: '绩效与目标', permission: 'hcm:perf:read' },
  { key: 'training', label: '培训与学习', permission: 'hcm:training:read' },
  { key: 'attendance', label: '考勤与排班' },
  { key: 'directory', label: '通讯录' }
]

export const SELF_TABS = [
  { key: 'me', label: '我的信息' },
  { key: 'performance', label: '绩效与目标', permission: 'hcm:perf:read' },
  { key: 'training', label: '培训与学习', permission: 'hcm:training:read' },
  { key: 'attendance', label: '考勤与排班' },
  { key: 'org', label: '组织架构' },
  { key: 'directory', label: '通讯录' }
]

export const TAB_PERMISSION_LABELS = {
  'hcm:recruit:read': '查看招聘与人才',
  'hcm:perf:read': '查看绩效与目标',
  'hcm:training:read': '查看培训与学习'
}

export const MOVEMENT_LABELS = {
  ONBOARD: '入职',
  REGULARIZE: '转正',
  TRANSFER: '调岗',
  OFFBOARD: '离职'
}

export const FORM_MODES = {
  onboard: { title: '员工入职办理', submitText: '提交入职', successTitle: '入职办理已提交' },
  regularize: { title: '员工转正', submitText: '提交转正', successTitle: '转正已生效' },
  transfer: { title: '员工调岗', submitText: '提交调岗', successTitle: '调岗已生效' },
  offboard: { title: '员工离职', submitText: '提交离职', successTitle: '离职已办理' }
}

export const PERSONAS = [
  {
    key: 'hr',
    label: 'HR 管理员',
    roles: ['HR_ADMIN'],
    permissions: [
      'hcm:read',
      'hcm:employee:write',
      'hcm:org:write',
      'hcm:employee:offboard',
      'hcm:recruit:read',
      'hcm:recruit:write',
      'hcm:recruit:approve',
      'hcm:perf:read',
      'hcm:perf:write',
      'hcm:perf:close',
      'hcm:training:read',
      'hcm:training:write',
      'hcm:training:approve',
      'hcm:training:manage',
      'att:read',
      'att:clock',
      'att:schedule:write',
      'att:leave:approve',
      'att:summary:close'
    ],
    scopeDepartmentId: ''
  },
  {
    key: 'manager',
    label: '部门经理',
    roles: ['DEPT_MANAGER'],
    permissions: [
      'hcm:read',
      'hcm:employee:write',
      'hcm:perf:read',
      'hcm:perf:write',
      'hcm:training:read',
      'hcm:training:approve',
      'att:read',
      'att:clock',
      'att:leave:approve'
    ],
    scopeDepartmentId: 'd_rd_platform'
  },
  {
    key: 'self',
    label: '员工自助',
    roles: ['EMPLOYEE'],
    permissions: [
      'hcm:read',
      'hcm:perf:read',
      'hcm:perf:write',
      'hcm:training:read',
      'att:read',
      'att:clock'
    ],
    scopeDepartmentId: 'd_rd_platform'
  }
]

export function employeeStatusMeta(status) {
  return EMPLOYEE_STATUS_META[status] || { label: status || '未知', tone: 'gray' }
}

export function pageSizeText(total, page, size) {
  if (!total) {
    return '共 0 条'
  }
  return `共 ${total} 条 · 第 ${page} 页`
}
