import { OAC_PERMISSIONS, PERSONAS, PERSONA_MAP, TABS } from './constants'

export function createPermissionSet(permissions = []) {
  return new Set((Array.isArray(permissions) ? permissions : []).filter(Boolean))
}

// 通配权限：oac:admin:* 授予该命名空间下全部权限点，* 授予全部
export function granted(setOrList, permission) {
  if (!permission) {
    return false
  }
  const set = setOrList instanceof Set ? setOrList : createPermissionSet(setOrList)
  if (set.has(permission) || set.has('*')) {
    return true
  }
  const parts = String(permission).split(':')
  for (let index = parts.length - 1; index > 0; index -= 1) {
    if (set.has(`${parts.slice(0, index).join(':')}:*`)) {
      return true
    }
  }
  return false
}

export function can(permissions = [], permission) {
  return granted(createPermissionSet(permissions), permission)
}

export function hasReadAccess(permissions = []) {
  return can(permissions, OAC_PERMISSIONS.READ)
}

export function canAccessTab(permissions = [], tabKey) {
  const tab = TABS.find(item => item.key === tabKey)
  if (!tab) {
    return false
  }
  return can(permissions, tab.permission)
}

export function adminAbilities(permissions = []) {
  const set = createPermissionSet(permissions)
  return {
    read: granted(set, OAC_PERMISSIONS.ADMIN_READ),
    write: granted(set, OAC_PERMISSIONS.ADMIN_WRITE),
    approve: granted(set, OAC_PERMISSIONS.ADMIN_APPROVE)
  }
}

export function findPersona(key) {
  return PERSONA_MAP[key] || PERSONA_MAP.admin
}

// 真实模式按权限点反推最接近的演示视角，仅用于顶部标识文案
export function personaByPermissions(permissions = []) {
  const set = createPermissionSet(permissions)
  let best = PERSONA_MAP.staff
  let bestScore = -1
  PERSONAS.forEach(persona => {
    const matched = persona.permissions.filter(item => granted(set, item)).length
    const score = matched * 10 - persona.permissions.length
    if (matched > 0 && score > bestScore) {
      best = persona
      bestScore = score
    }
  })
  return best
}

export function permissionSummary(permissions = []) {
  const set = createPermissionSet(permissions)
  return {
    announcement: set.has(OAC_PERMISSIONS.ANNOUNCEMENT_WRITE),
    document: set.has(OAC_PERMISSIONS.DOCUMENT_WRITE),
    meeting: set.has(OAC_PERMISSIONS.MEETING_WRITE),
    task: set.has(OAC_PERMISSIONS.TASK_WRITE),
    archiveWrite: set.has(OAC_PERMISSIONS.ARCHIVE_WRITE),
    archiveApprove: set.has(OAC_PERMISSIONS.ARCHIVE_APPROVE),
    knowledgeWrite: set.has(OAC_PERMISSIONS.KNOWLEDGE_WRITE),
    knowledgeReview: set.has(OAC_PERMISSIONS.KNOWLEDGE_REVIEW)
  }
}
