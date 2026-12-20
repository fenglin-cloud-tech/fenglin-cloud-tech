import { reactive } from 'vue'
import { api } from './api'
import { session } from './store'

// 工作台级共享状态：头部未读角标、首页统计需要跨路由保持一致
export const workbench = reactive({
  summary: null,
  loading: false,
  error: ''
})

let inflight = null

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

export function patchSummary(patch) {
  if (!workbench.summary) {
    return
  }
  workbench.summary = { ...workbench.summary, ...patch }
}

export function resetWorkbench() {
  workbench.summary = null
  workbench.loading = false
  workbench.error = ''
  inflight = null
}
