import { reactive } from 'vue'

const KEY = 'fl.admin.session'

function load() {
  try {
    return JSON.parse(sessionStorage.getItem(KEY) || '{}')
  } catch {
    return {}
  }
}

export const session = reactive({ token: '', user: null, ...load() })

export function applyLogin(data) {
  session.token = data.token
  session.user = data.user
  sessionStorage.setItem(KEY, JSON.stringify({ token: data.token, user: data.user }))
}

export function logout() {
  session.token = ''
  session.user = null
  sessionStorage.removeItem(KEY)
}
