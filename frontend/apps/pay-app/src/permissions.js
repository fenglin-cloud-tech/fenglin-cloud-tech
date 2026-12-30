import { PAY_PERMISSIONS, PERSONA_MAP, PERSONAS, TABS } from './constants'

export function createPermissionSet(permissions = []) {
  return new Set((Array.isArray(permissions) ? permissions : []).filter(Boolean))
}

// 员工自助：只有工资条权限、没有薪酬主数据读权限时，进入「我的工资条」单页模式
export function resolveViewMode(permissions = []) {
  const set = createPermissionSet(permissions)
  if (set.has(PAY_PERMISSIONS.READ)) {
    return 'full'
  }
  if (set.has(PAY_PERMISSIONS.PAYSLIP_READ)) {
    return 'self'
  }
  return 'denied'
}

export function isEmployeeSelfService(permissions = []) {
  return resolveViewMode(permissions) === 'self'
}

export function canAccessTab(permissions = [], tabKey) {
  const set = createPermissionSet(permissions)
  const tab = TABS.find(item => item.key === tabKey)
  if (!tab) {
    return false
  }
  if (resolveViewMode(permissions) === 'self') {
    return tabKey === 'payslips'
  }
  return set.has(tab.permission)
}

export function findPersona(key) {
  return PERSONA_MAP[key] || PERSONA_MAP.admin
}

export function personaByPermissions(permissions = []) {
  const set = createPermissionSet(permissions)
  let best = PERSONA_MAP.employee
  let bestScore = -1
  PERSONAS.forEach(persona => {
    const matched = persona.permissions.filter(item => set.has(item)).length
    const score = matched * 10 - persona.permissions.length
    if (matched > 0 && score > bestScore) {
      best = persona
      bestScore = score
    }
  })
  return best
}

export function can(permissions = [], permission) {
  return createPermissionSet(permissions).has(permission)
}

