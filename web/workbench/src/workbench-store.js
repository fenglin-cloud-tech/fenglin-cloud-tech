import { reactive } from 'vue'
import { api } from './api'
import { session } from './store'

// 工作台级共享状态：头部未读角标、首页统计需要跨路由保持一致
export const workbench = reactive({
  summary: null,
  entitlements: null,
  entitlementsError: '',
  loading: false,
  error: ''
})

let inflight = null
let entitlementsInflight = null

export async function refreshSummary({ silent = false } = {}) {
  if (!session.token) {
    return
  }
  if (inflight) {
    return inflight
  }
  if (!silent) {
    workbench.loading = true
  }
  workbench.error = ''
  inflight = api
    .workbenchSummary(session.token)
    .then(data => {
      workbench.summary = data
      return data
    })
    .catch(error => {
      workbench.error = error.message || '工作台数据加载失败'
      throw error
    })
    .finally(() => {
      workbench.loading = false
      inflight = null
    })
  return inflight
}

// 权益快照可能尚未由后端提供（404）：失败只记录状态，页面回退到原清单，
// 不用 mock 数据冒充真实权益。
export async function refreshEntitlements() {
  if (!session.token) {
    return null
  }
  if (entitlementsInflight) {
    return entitlementsInflight
  }
  workbench.entitlementsError = ''
  entitlementsInflight = api
    .entitlements(session.token)
    .then(data => {
      workbench.entitlements = data
      return data
    })
    .catch(error => {
      workbench.entitlements = null
      workbench.entitlementsError = error.message || '权益快照加载失败'
      return null
    })
    .finally(() => {
      entitlementsInflight = null
    })
  return entitlementsInflight
}

export function patchSummary(patch) {
  if (!workbench.summary) {
    return
  }
  workbench.summary = { ...workbench.summary, ...patch }
}

export function resetWorkbench() {
  workbench.summary = null
  workbench.entitlements = null
  workbench.entitlementsError = ''
  workbench.loading = false
  workbench.error = ''
  inflight = null
  entitlementsInflight = null
}
