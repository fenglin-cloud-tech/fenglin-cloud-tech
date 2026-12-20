<script setup>
import { onMounted, reactive, ref } from 'vue'
import { api } from '../api'
import { session } from '../store'
import { refreshSummary } from '../workbench-store'
import AppShell from '../components/AppShell.vue'
import StatusState from '../components/StatusState.vue'
import TodoRow from '../components/TodoRow.vue'
import TodoDrawer from '../components/TodoDrawer.vue'
import { TODO_PRIORITIES, TODO_STATUSES, TODO_TYPES } from '../constants'

const filters = reactive({ type: 'ALL', status: 'ALL', priority: 'ALL', keyword: '' })
const keywordInput = ref('')

const items = ref([])
const counts = ref({ total: 0, pending: 0, unread: 0, approved: 0, rejected: 0 })
const stats = ref(null)
const loading = ref(true)
const error = ref('')

const selected = ref(null)
const drawerOpen = ref(false)
const busy = ref(false)
const actionError = ref('')
const notice = ref('')
let noticeTimer = null

function showNotice(text) {
  notice.value = text
  clearTimeout(noticeTimer)
  noticeTimer = setTimeout(() => {
    notice.value = ''
  }, 3600)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [data, statsData] = await Promise.all([
      api.todos(session.token, filters),
      api.todoStats(session.token).catch(() => null)
    ])
    items.value = data.items || []
    counts.value = data.counts || counts.value
    stats.value = statsData
  } catch (e) {
    error.value = e.message || '待办加载失败'
  } finally {
    loading.value = false
  }
}

async function markVisibleRead() {
  const unreadIds = items.value.filter(todo => todo.unread).map(todo => todo.id)
  if (!unreadIds.length) {
    return
  }
  try {
    await api.markTodosRead(session.token, unreadIds)
    unreadIds.forEach(id => {
      const target = items.value.find(todo => todo.id === id)
      if (target) {
        target.unread = false
      }
    })
    showNotice(`已将 ${unreadIds.length} 条待办标记为已读`)
    await load()
    refreshSummary({ silent: true }).catch(() => {})
  } catch (e) {
    error.value = e.message || '批量已读失败'
  }
}

function applyKeyword() {
  filters.keyword = keywordInput.value.trim()
  load()
}

function resetFilters() {
  filters.type = 'ALL'
  filters.status = 'ALL'
  filters.priority = 'ALL'
  filters.keyword = ''
  keywordInput.value = ''
  load()
}

async function openTodo(todo) {
  selected.value = todo
  drawerOpen.value = true
  actionError.value = ''
  if (todo.unread) {
    try {
      await api.readTodo(session.token, todo.id)
      const target = items.value.find(item => item.id === todo.id)
      if (target) {
        target.unread = false
      }
      counts.value = { ...counts.value, unread: Math.max(0, (counts.value.unread || 1) - 1) }
      refreshSummary({ silent: true }).catch(() => {})
    } catch {
      // 标记已读失败不阻断详情查看
    }
  }
}

function closeDrawer() {
  drawerOpen.value = false
  actionError.value = ''
}

function syncResolved(updated, message) {
  const target = items.value.find(item => item.id === updated.id)
  if (target) {
    Object.assign(target, updated)
  }
  selected.value = updated
  drawerOpen.value = false
  showNotice(message)
  load()
  refreshSummary({ silent: true }).catch(() => {})
}

async function approve(comment) {
  if (!selected.value) return
  busy.value = true
  actionError.value = ''
  try {
    const updated = await api.approveTodo(session.token, selected.value.id, comment)
    syncResolved(updated, `已通过：${updated.title}`)
  } catch (e) {
    actionError.value = e.message || '审批失败，请稍后重试'
  } finally {
    busy.value = false
  }
}

async function reject(reason) {
  if (!selected.value) return
  busy.value = true
  actionError.value = ''
  try {
    const updated = await api.rejectTodo(session.token, selected.value.id, reason)
    syncResolved(updated, `已驳回：${updated.title}`)
  } catch (e) {
    actionError.value = e.message || '驳回失败，请稍后重试'
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <AppShell
    active="todos"
    title="统一待办中心"
    :subtitle="`聚合费用审批与系统待办，共 ${counts.total} 条，待处理 ${counts.pending} 条，未读 ${counts.unread} 条`"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="!items.some(todo => todo.unread)" @click="markVisibleRead">
        标记当前页已读
      </button>
      <button class="btn" type="button" @click="load">刷新</button>
    </template>

    <div v-if="stats" class="todo-stats">
      <div class="todo-stat"><span class="muted">待处理</span><div class="num">{{ stats.pending }}</div></div>
      <div class="todo-stat"><span class="muted">已认领</span><div class="num">{{ stats.claimed }}</div></div>
      <div class="todo-stat"><span class="muted">已逾期</span><div class="num">{{ stats.overdue }}</div></div>
      <div class="todo-stat"><span class="muted">未读</span><div class="num">{{ stats.unread }}</div></div>
      <div class="todo-stat">
        <span class="muted">按来源应用</span>
        <div class="num">{{ (stats.byApp || []).length }}</div>
        <div class="muted">
          {{ (stats.byApp || []).slice(0, 2).map(item => `${item.appName} ${item.count}`).join(' · ') || '—' }}
        </div>
      </div>
    </div>

    <section class="toolbar card">
      <div class="filter-grid">
        <label class="field compact-field">
          <span>类型</span>
          <select v-model="filters.type" @change="load">
            <option v-for="option in TODO_TYPES" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
        </label>
        <label class="field compact-field">
          <span>状态</span>
          <select v-model="filters.status" @change="load">
            <option v-for="option in TODO_STATUSES" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
        </label>
        <label class="field compact-field">
          <span>优先级</span>
          <select v-model="filters.priority" @change="load">
            <option v-for="option in TODO_PRIORITIES" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
        </label>
        <form class="keyword-field" @submit.prevent="applyKeyword">
          <input v-model="keywordInput" type="search" placeholder="搜索标题、申请人或来源应用" aria-label="搜索待办" />
          <button class="btn" type="submit">查询</button>
        </form>
        <button class="btn link-btn" type="button" @click="resetFilters">重置</button>
      </div>
    </section>

    <section class="list-card card">
      <div class="section-head">
        <h2>待办列表</h2>
        <span class="muted">按提交时间倒序 · 点击查看详情并处理</span>
      </div>

      <StatusState v-if="loading" state="loading" title="正在加载待办…" />
      <StatusState
        v-else-if="error"
        state="error"
        title="待办加载失败"
        :description="error"
        @retry="load"
      />
      <StatusState
        v-else-if="!items.length"
        state="empty"
        title="没有符合条件的待办"
        description="试试调整类型、状态或优先级筛选，或清空搜索关键词。"
      >
        <template #action>
          <button class="btn" type="button" @click="resetFilters">清空筛选</button>
        </template>
      </StatusState>

      <div v-else class="todo-list">
        <TodoRow
          v-for="todo in items"
          :key="todo.id"
          :todo="todo"
          :active="selected?.id === todo.id && drawerOpen"
          @open="openTodo"
        />
      </div>
    </section>

    <TodoDrawer
      :todo="selected"
      :open="drawerOpen"
      :busy="busy"
      :error="actionError"
      @close="closeDrawer"
      @approve="approve"
      @reject="reject"
    />

    <div v-if="notice" class="toast" role="status" aria-live="polite">{{ notice }}</div>
  </AppShell>
</template>
