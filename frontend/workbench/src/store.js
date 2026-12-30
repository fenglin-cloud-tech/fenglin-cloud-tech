import { reactive } from 'vue'

const KEY = 'fl.workbench.session'

function load() {
  try {
    return JSON.parse(sessionStorage.getItem(KEY) || '{}')
  } catch {
    return {}
  }
}

export const session = reactive({
  token: '',
  user: null,
  tenants: [],
  tenantId: '',
  tenantName: '',
  roles: [],
  permissions: [],
  ...load()
})

function persist() {
  sessionStorage.setItem(KEY, JSON.stringify({
    token: session.token,
    user: session.user,
    tenants: session.tenants,
    tenantId: session.tenantId,
    tenantName: session.tenantName,
    roles: session.roles,
    permissions: session.permissions
  }))
}

export function applyLogin(data) {
  session.token = data.token
  session.user = data.user
  session.tenants = data.tenants || []
  session.tenantId = ''
  session.tenantName = ''
  session.roles = []
  session.permissions = []
  persist()
}

export function applyTenant(data) {
  session.token = data.token
  session.tenantId = data.tenantId
  session.tenantName = session.tenants.find(t => t.tenantId === data.tenantId)?.tenantName || data.tenantId
  session.roles = data.roles || []
  session.permissions = data.permissions || []
  persist()
}

export function hasPermission(permission) {
  return session.permissions.includes(permission)
}

export function logout() {
  session.token = ''
  session.user = null
  session.tenants = []
  session.tenantId = ''
  session.tenantName = ''
  session.roles = []
  session.permissions = []
  sessionStorage.removeItem(KEY)
}
