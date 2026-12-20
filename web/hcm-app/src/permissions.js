// 权限与控制视图：按 hcm:* 权限点控制按钮，并派生管理员 / 经理 / 员工自助视图
// 考勤与排班复用同一登录态，按 att:* 权限点派生员工 / 经理 / HR 三种考勤视图
import { ATT_PERMISSIONS } from './attendance/constants'
import { PERSONAS } from './constants'

export const HCM_PERMISSIONS = {
  READ: 'hcm:read',
  EMPLOYEE_WRITE: 'hcm:employee:write',
  ORG_WRITE: 'hcm:org:write',
  OFFBOARD: 'hcm:employee:offboard',
  RECRUIT_READ: 'hcm:recruit:read',
  RECRUIT_WRITE: 'hcm:recruit:write',
  RECRUIT_APPROVE: 'hcm:recruit:approve',
  PERF_READ: 'hcm:perf:read',
  PERF_WRITE: 'hcm:perf:write',
  PERF_CLOSE: 'hcm:perf:close',
  TRAINING_READ: 'hcm:training:read',
  TRAINING_WRITE: 'hcm:training:write',
  TRAINING_APPROVE: 'hcm:training:approve',
  TRAINING_MANAGE: 'hcm:training:manage'
}

export function createPermissionSet(permissions = []) {
  const values = Array.isArray(permissions) ? permissions : []
  const set = new Set(values.filter(Boolean))
  return {
    values: [...set],
    has: permission => set.has(permission),
    any: () => [...set].some(item => item.startsWith('hcm:') || item.startsWith('att:'))
  }
}

/**
 * 视图模式：
 * - admin：同时具备员工与组织写权限（HR 管理员）
 * - manager：仅具备员工写权限（部门经理，简化视图）
 * - self：只读（员工自助，仅本人信息 + 通讯录）
 * - denied：无任何 hcm:* / att:* 权限
 */
export function resolveViewMode(permissions = []) {
  const can = createPermissionSet(permissions)
  if (!can.any()) {
    return 'denied'
  }
  if (can.has(HCM_PERMISSIONS.ORG_WRITE) && can.has(HCM_PERMISSIONS.EMPLOYEE_WRITE)) {
    return 'admin'
  }
  if (can.has(HCM_PERMISSIONS.EMPLOYEE_WRITE)) {
    return 'manager'
  }
  return 'self'
}

/**
 * 考勤视图：
 * - hr：具备排班写权限或月结权限
 * - manager：具备请假/加班审批权限
 * - employee：仅本人考勤与申请
 */
export function resolveAttendanceScope(permissions = []) {
  const can = createPermissionSet(permissions)
  if (can.has(ATT_PERMISSIONS.SCHEDULE_WRITE) || can.has(ATT_PERMISSIONS.SUMMARY_CLOSE)) {
    return 'hr'
  }
  if (can.has(ATT_PERMISSIONS.LEAVE_APPROVE)) {
    return 'manager'
  }
  return 'employee'
}

export function findPersona(key) {
  return PERSONAS.find(item => item.key === key) || PERSONAS[0]
}

export function personaByPermissions(permissions = []) {
  const mode = resolveViewMode(permissions)
  if (mode === 'admin') {
    return PERSONAS[0]
  }
  if (mode === 'manager') {
    return PERSONAS[1]
  }
  return PERSONAS[2]
}
