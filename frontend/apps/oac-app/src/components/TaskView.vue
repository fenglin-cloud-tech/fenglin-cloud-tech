<script setup>
import { computed, reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { TASK_PRIORITIES, TASK_PRIORITY_MAP, TASK_STATUSES, TASK_STATUS_MAP, taskActionsOf } from '../constants'
import { dueLabel, fmtDateTime, initials, isOverdue, relativeTime, todayISO } from '../format'

const props = defineProps({
  scope: { type: String, default: 'mine' },
  view: { type: String, default: 'board' },
  items: { type: Array, default: () => [] },
  filters: { type: Object, default: () => ({ status: 'ALL', keyword: '' }) },
  selected: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  detailLoading: { type: Boolean, default: false },
  detailError: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' }
})

const emit = defineEmits([
  'scope-change', 'view-change', 'select', 'status-change', 'comment', 'create', 'search', 'retry', 'close'
])

const showCreate = ref(false)
const formError = ref('')
const commentDraft = ref('')
const keywordInput = ref(props.filters.keyword || '')

const createForm = reactive({
  title: '',
  priority: 'MEDIUM',
  dueDate: todayISO(),
  collaborators: '',
  tags: '',
  description: ''
})

watch(() => props.selected, () => {
  commentDraft.value = ''
})

const columns = computed(() =>
  TASK_STATUSES.map(status => ({
    ...status,
    items: props.items.filter(task => task.status === status.value)
  })))

const doneCount = computed(() => props.items.filter(task => task.status === 'DONE').length)

function taskActions(task) {
  return taskActionsOf(task.status)
}

function submitStatus(task, action) {
  if (!props.canWrite) {
    return
  }
  emit('status-change', { id: task.id, action: action.value })
}

function submitComment() {
  if (!commentDraft.value.trim() || !props.selected) {
    return
  }
  emit('comment', { id: props.selected.id, content: commentDraft.value.trim() })
  commentDraft.value = ''
}

function openCreate() {
  Object.assign(createForm, {
    title: '',
    priority: 'MEDIUM',
    dueDate: todayISO(),
    collaborators: '',
    tags: '',
    description: ''
  })
  formError.value = ''
  showCreate.value = true
}

function submitCreate() {
  if (!createForm.title.trim()) {
    formError.value = '请填写任务标题'
    return
  }
  formError.value = ''
  emit('create', {
    title: createForm.title.trim(),
    priority: createForm.priority,
    dueDate: createForm.dueDate,
    collaborators: createForm.collaborators.split(/[，,、]/).map(name => name.trim()).filter(Boolean),
    tags: createForm.tags.split(/[，,]/).map(tag => tag.trim()).filter(Boolean),
    description: createForm.description.trim()
  })
  showCreate.value = false
}

function statusMeta(status) {
  return TASK_STATUS_MAP[status] || TASK_STATUS_MAP.TODO
}

function priorityMeta(priority) {
  return TASK_PRIORITY_MAP[priority] || TASK_PRIORITY_MAP.MEDIUM
}

function search() {
  emit('search', { status: props.filters.status, keyword: keywordInput.value.trim() })
}

function setStatusFilter(status) {
  emit('search', { ...props.filters, status })
}
</script>

<template>
  <section class="oac-toolbar oac-card">
    <div class="oac-filters">
      <div class="oac-seg" role="group" aria-label="任务范围">
        <button
          class="oac-seg-btn"
          :class="{ active: scope === 'mine' }"
          type="button"
          @click="emit('scope-change', 'mine')"
        >
          我的任务
        </button>
        <button
          class="oac-seg-btn"
          :class="{ active: scope === 'team' }"
          type="button"
          @click="emit('scope-change', 'team')"
        >
          团队任务
        </button>
      </div>
      <label class="oac-field">
        <span class="oac-field-label">关键词</span>
        <input
          v-model="keywordInput"
          class="oac-input"
          type="search"
          placeholder="搜索任务标题或编号"
          aria-label="搜索任务"
          @keyup.enter="search"
        />
      </label>
    </div>
    <div class="oac-toolbar-right">
      <span class="oac-muted oac-num">共 {{ items.length }} 个 · 已完成 {{ doneCount }}</span>
      <div class="oac-seg" role="group" aria-label="任务视图">
        <button
          class="oac-seg-btn"
          :class="{ active: view === 'board' }"
          type="button"
          @click="emit('view-change', 'board')"
        >
          看板
        </button>
        <button
          class="oac-seg-btn"
          :class="{ active: view === 'list' }"
          type="button"
          @click="emit('view-change', 'list')"
        >
          列表
        </button>
      </div>
      <button v-if="canWrite" class="oac-btn primary" type="button" @click="openCreate">新建任务</button>
      <span v-else class="oac-readonly-chip" title="缺少 oac:task:write 权限">任务只读</span>
    </div>
  </section>

  <div v-if="actionError" class="oac-banner error" role="alert">{{ actionError }}</div>
  <div v-else-if="actionNotice" class="oac-banner info" role="status">{{ actionNotice }}</div>

  <StatusState v-if="loading" state="loading" title="正在加载任务…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="任务加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <StatusState
    v-else-if="!items.length"
    state="empty"
    title="没有匹配的任务"
    description="调整关键词或切换「我的任务 / 团队任务」查看其他任务。"
  >
    <template #action>
      <button v-if="canWrite" class="oac-btn primary" type="button" @click="openCreate">新建任务</button>
    </template>
  </StatusState>

  <div v-else-if="view === 'board'" class="oac-board">
    <section v-for="column in columns" :key="column.value" class="oac-board-col">
      <header class="oac-board-head">
        <span class="oac-board-title">
          <i class="oac-board-dot" :class="column.tone" aria-hidden="true"></i>
          {{ column.label }}
        </span>
        <span class="oac-board-count oac-num">{{ column.items.length }}</span>
      </header>
      <div class="oac-board-cards">
        <article
          v-for="task in column.items"
          :key="task.id"
          class="oac-task-card"
          :class="{ 'is-selected': selected && selected.id === task.id }"
          role="button"
          tabindex="0"
          @click="emit('select', task.id)"
          @keyup.enter="emit('select', task.id)"
        >
          <div class="oac-task-card-top">
            <span class="oac-task-code">{{ task.code }}</span>
            <StatusBadge :label="priorityMeta(task.priority).label" :tone="priorityMeta(task.priority).tone" />
          </div>
          <p class="oac-task-card-title">{{ task.title }}</p>
          <div v-if="task.tags && task.tags.length" class="oac-tag-list">
            <span v-for="tag in task.tags" :key="tag" class="oac-tag">{{ tag }}</span>
          </div>
          <div class="oac-progress">
            <span :style="{ width: `${task.progress}%` }"></span>
          </div>
          <div class="oac-task-card-foot">
            <span class="oac-avatar tiny" aria-hidden="true">{{ initials(task.owner) }}</span>
            <span class="oac-muted oac-num" :class="{ 'oac-danger-text': isOverdue(task.dueAt) && task.status !== 'DONE' }">
              {{ dueLabel(task.dueAt) }}
            </span>
            <span class="oac-muted oac-num">{{ (task.comments || []).length }} 评论</span>
          </div>
        </article>
        <div v-if="!column.items.length" class="oac-board-empty">暂无任务</div>
      </div>
    </section>
  </div>

  <section v-else class="oac-card oac-table-card">
    <div class="oac-table-filter">
      <button
        class="oac-filter-chip"
        :class="{ active: filters.status === 'ALL' }"
        type="button"
        @click="setStatusFilter('ALL')"
      >
        全部
      </button>
      <button
        v-for="status in TASK_STATUSES"
        :key="status.value"
        class="oac-filter-chip"
        :class="{ active: filters.status === status.value }"
        type="button"
        @click="setStatusFilter(status.value)"
      >
        {{ status.label }}
      </button>
    </div>
    <div class="oac-table-wrap">
      <table class="oac-table">
        <thead>
          <tr>
            <th>编号</th>
            <th>任务</th>
            <th>状态</th>
            <th>优先级</th>
            <th>负责人</th>
            <th>截止时间</th>
            <th>进度</th>
            <th>评论</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="task in items"
            :key="task.id"
            class="oac-table-row"
            @click="emit('select', task.id)"
          >
            <td class="oac-num">{{ task.code }}</td>
            <td>
              <div class="oac-table-title">{{ task.title }}</div>
              <div v-if="task.tags && task.tags.length" class="oac-tag-list">
                <span v-for="tag in task.tags" :key="tag" class="oac-tag">{{ tag }}</span>
              </div>
            </td>
            <td><StatusBadge :label="statusMeta(task.status).label" :tone="statusMeta(task.status).tone" /></td>
            <td><StatusBadge :label="priorityMeta(task.priority).label" :tone="priorityMeta(task.priority).tone" /></td>
            <td>{{ task.owner }}</td>
            <td class="oac-num" :class="{ 'oac-danger-text': isOverdue(task.dueAt) && task.status !== 'DONE' }">
              {{ dueLabel(task.dueAt) }}
            </td>
            <td class="oac-num">{{ task.progress }}%</td>
            <td class="oac-num">{{ (task.comments || []).length }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>

  <div
    v-if="selected || detailLoading || detailError"
    class="oac-drawer-backdrop"
    role="presentation"
    @click.self="emit('close')"
  >
    <aside class="oac-drawer" role="dialog" aria-modal="true" aria-label="任务详情">
      <StatusState v-if="detailLoading" state="loading" title="正在加载任务详情…" compact />
      <StatusState
        v-else-if="detailError"
        state="error"
        title="任务详情加载失败"
        :description="detailError"
        compact
        @retry="emit('select', selected && selected.id)"
      />
      <template v-else-if="selected">
        <header class="oac-drawer-head">
          <div>
            <div class="oac-detail-badges">
              <span class="oac-task-code">{{ selected.code }}</span>
              <StatusBadge :label="statusMeta(selected.status).label" :tone="statusMeta(selected.status).tone" />
              <StatusBadge :label="priorityMeta(selected.priority).label" :tone="priorityMeta(selected.priority).tone" />
            </div>
            <h2>{{ selected.title }}</h2>
            <div class="oac-detail-meta">
              <span>{{ selected.department }}</span>
              <span>负责人 {{ selected.owner }}</span>
              <span :class="{ 'oac-danger-text': isOverdue(selected.dueAt) && selected.status !== 'DONE' }">
                截止 {{ dueLabel(selected.dueAt) }}
              </span>
            </div>
          </div>
          <button class="oac-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
        </header>

        <div class="oac-drawer-body">
          <div class="oac-progress large">
            <span :style="{ width: `${selected.progress}%` }"></span>
          </div>
          <div class="oac-progress-label">
            <span class="oac-muted">完成度</span>
            <span class="oac-num">{{ selected.progress }}%</span>
          </div>

          <section class="oac-detail-section">
            <h3>任务描述</h3>
            <p>{{ selected.description || '暂无描述' }}</p>
            <div v-if="selected.collaborators && selected.collaborators.length" class="oac-collaborators">
              <span class="oac-muted">协作人</span>
              <span v-for="name in selected.collaborators" :key="name" class="oac-pick-chip active">
                {{ name }}
              </span>
            </div>
          </section>

          <section class="oac-detail-section">
            <h3>状态流转</h3>
            <div class="oac-status-actions">
              <button
                v-for="action in taskActions(selected)"
                :key="action.value"
                class="oac-btn small"
                :class="{ primary: action.to === 'DONE' }"
                type="button"
                :disabled="!canWrite || actionLoading"
                :title="canWrite ? action.label : '缺少 oac:task:write 权限'"
                @click="submitStatus(selected, action)"
              >
                {{ action.label }}
              </button>
              <span v-if="!canWrite" class="oac-muted">缺少 oac:task:write，状态流转已禁用</span>
            </div>
          </section>

          <section class="oac-detail-section">
            <h3>评论 <span class="oac-muted">({{ (selected.comments || []).length }})</span></h3>
            <ol v-if="selected.comments && selected.comments.length" class="oac-comment-list">
              <li v-for="comment in selected.comments" :key="comment.id" class="oac-comment">
                <span class="oac-avatar tiny" aria-hidden="true">{{ initials(comment.author) }}</span>
                <div class="oac-comment-body">
                  <div class="oac-comment-head">
                    <strong>{{ comment.author }}</strong>
                    <span class="oac-muted">{{ relativeTime(comment.at) }}</span>
                  </div>
                  <p>{{ comment.content }}</p>
                </div>
              </li>
            </ol>
            <p v-else class="oac-inline-empty">暂无评论，补充进展或阻塞信息便于协作。</p>
            <div class="oac-comment-form">
              <textarea
                v-model="commentDraft"
                class="oac-textarea"
                rows="3"
                aria-label="输入评论"
                :disabled="!canWrite"
                placeholder="输入评论，支持同步给协作人。"
              ></textarea>
              <button
                class="oac-btn primary small"
                type="button"
                :disabled="!canWrite || !commentDraft.trim() || actionLoading"
                @click="submitComment"
              >
                发表评论
              </button>
            </div>
          </section>

          <footer class="oac-drawer-foot oac-muted">
            创建于 {{ fmtDateTime(selected.createdAt) }} · 更新 {{ relativeTime(selected.updatedAt) }}
          </footer>
        </div>
      </template>
    </aside>
  </div>

  <div v-if="showCreate" class="oac-modal-backdrop" role="presentation" @click.self="showCreate = false">
    <section class="oac-modal" role="dialog" aria-modal="true" aria-label="新建任务">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">NEW TASK</span>
          <h2>新建任务</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showCreate = false">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">任务标题 *</span>
          <input v-model="createForm.title" class="oac-input" placeholder="如：输出协同办公验收记录" aria-label="任务标题" />
        </label>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">优先级</span>
            <select v-model="createForm.priority" class="oac-select">
              <option v-for="item in TASK_PRIORITIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">截止日期</span>
            <input v-model="createForm.dueDate" class="oac-input" type="date" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">协作人</span>
            <input v-model="createForm.collaborators" class="oac-input" placeholder="逗号分隔姓名" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">标签</span>
            <input v-model="createForm.tags" class="oac-input" placeholder="逗号分隔" />
          </label>
        </div>
        <label class="oac-field full">
          <span class="oac-field-label">任务描述</span>
          <textarea v-model="createForm.description" class="oac-textarea" rows="4" placeholder="补充任务背景、交付标准与依赖。"></textarea>
        </label>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showCreate = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitCreate">
          创建任务
        </button>
      </footer>
    </section>
  </div>
</template>
