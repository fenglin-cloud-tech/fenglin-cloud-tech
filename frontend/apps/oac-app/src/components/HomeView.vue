<script setup>
import { computed } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import {
  ANNOUNCEMENT_CATEGORY_LABELS,
  ANNOUNCEMENT_PRIORITY_MAP,
  TASK_PRIORITY_MAP,
  TASK_STATUS_MAP,
  TODO_TYPES
} from '../constants'
import { dateLabelOf, dueLabel, fmtTime, initials, isOverdue, relativeTime, todayISO } from '../format'

const props = defineProps({
  overview: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  userName: { type: String, default: '' },
  canWrite: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['retry', 'navigate', 'open'])

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) {
    return '夜深了'
  }
  if (hour < 12) {
    return '早上好'
  }
  if (hour < 14) {
    return '中午好'
  }
  if (hour < 19) {
    return '下午好'
  }
  return '晚上好'
})

const dateLabel = computed(() => dateLabelOf(todayISO()))
const stats = computed(() => props.overview?.stats || {})
const schedule = computed(() => props.overview?.schedule || [])

const statCards = computed(() => [
  { key: 'announcements', label: '未读公告', value: stats.value.unreadAnnouncements || 0, unit: '条', foot: '公告已读回执可追溯', tone: 'accent' },
  { key: 'todos', label: '待办事项', value: stats.value.pendingTodos || 0, unit: '项', foot: '按截止时间排序', tone: '' },
  { key: 'meetings', label: '今日会议', value: stats.value.todayMeetings || 0, unit: '场', foot: schedule.value.length ? `下一场 ${fmtTime(schedule.value[0].startAt)}` : '今日无日程', tone: '' },
  { key: 'tasks', label: '进行中任务', value: stats.value.activeTasks || 0, unit: '个', foot: '我的任务与协作任务', tone: '' },
  { key: 'documents', label: '文档总量', value: stats.value.documents || 0, unit: '份', foot: '含版本与权限标识', tone: '' }
])

function priorityTone(priority) {
  return ANNOUNCEMENT_PRIORITY_MAP[priority]?.tone || 'gray'
}

function categoryLabel(category) {
  return ANNOUNCEMENT_CATEGORY_LABELS[category] || '公司通知'
}

function taskTone(task) {
  return TASK_STATUS_MAP[task.status]?.tone || 'gray'
}

function taskStatusLabel(task) {
  return TASK_STATUS_MAP[task.status]?.label || '待处理'
}

function priorityLabel(priority) {
  return TASK_PRIORITY_MAP[priority]?.label || '中'
}

function canWriteOf(key) {
  return Boolean(props.canWrite?.[key])
}
</script>

<template>
  <StatusState v-if="loading" state="loading" title="正在汇总协同工作台…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="协同首页加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <StatusState
    v-else-if="!overview"
    state="empty"
    title="暂无协同数据"
    description="当前租户尚未产生公告、会议或任务数据，可先从发布公告或预约会议开始。"
  >
    <template #action>
      <button class="oac-btn primary" type="button" @click="emit('navigate', 'announcements')">
        前往公告中心
      </button>
    </template>
  </StatusState>

  <template v-else>
    <section class="oac-home-hero">
      <div class="oac-home-hero-text">
        <span class="oac-kicker">COLLABORATION DESK</span>
        <h1>{{ greeting }}，{{ userName || '协同成员' }}</h1>
        <p class="oac-muted">
          {{ dateLabel }} · 今日 {{ stats.todayMeetings || 0 }} 场会议 · {{ stats.pendingTodos || 0 }} 项待办 ·
          {{ stats.unreadAnnouncements || 0 }} 条公告待确认
        </p>
      </div>
      <div class="oac-home-actions">
        <button
          v-if="canWriteOf('announcement')"
          class="oac-btn primary"
          type="button"
          @click="emit('navigate', 'announcements')"
        >
          发起公告
        </button>
        <button
          v-if="canWriteOf('meeting')"
          class="oac-btn"
          type="button"
          @click="emit('navigate', 'meetings')"
        >
          预约会议
        </button>
        <button
          v-if="canWriteOf('task')"
          class="oac-btn"
          type="button"
          @click="emit('navigate', 'tasks')"
        >
          新建任务
        </button>
        <span v-if="!canWriteOf('announcement') && !canWriteOf('meeting') && !canWriteOf('task')" class="oac-readonly-chip">
          只读协作视图
        </span>
      </div>
    </section>

    <section class="oac-home-stats" aria-label="协同速览">
      <article
        v-for="card in statCards"
        :key="card.key"
        class="oac-stat"
        :class="{ 'is-accent': card.tone === 'accent' }"
        role="button"
        tabindex="0"
        @click="emit('navigate', card.key)"
        @keyup.enter="emit('navigate', card.key)"
      >
        <span class="oac-stat-label">{{ card.label }}</span>
        <strong class="oac-stat-value">{{ card.value }}<small> {{ card.unit }}</small></strong>
        <footer class="oac-stat-foot">
          <span>{{ card.foot }}</span>
          <span class="oac-stat-arrow" aria-hidden="true">→</span>
        </footer>
      </article>
    </section>

    <div class="oac-home-grid">
      <section class="oac-card oac-home-panel oac-home-announcements">
        <header class="oac-panel-head">
          <div>
            <h2>公告与通知</h2>
            <span class="oac-muted">置顶优先，未读公告需确认回执</span>
          </div>
          <button class="oac-link" type="button" @click="emit('navigate', 'announcements')">全部公告 →</button>
        </header>
        <ul v-if="overview.announcements.length" class="oac-news-list">
          <li
            v-for="item in overview.announcements"
            :key="item.id"
            class="oac-news"
            role="button"
            tabindex="0"
            @click="emit('open', { tab: 'announcements', id: item.id })"
            @keyup.enter="emit('open', { tab: 'announcements', id: item.id })"
          >
            <span class="oac-news-dot" :class="{ unread: !item.isRead }" aria-hidden="true"></span>
            <div class="oac-news-main">
              <div class="oac-news-title">
                <StatusBadge v-if="item.priority !== 'NORMAL'" :label="ANNOUNCEMENT_PRIORITY_MAP[item.priority].label" :tone="priorityTone(item.priority)" />
                <span class="oac-news-name">{{ item.title }}</span>
              </div>
              <div class="oac-news-meta">
                <span>{{ categoryLabel(item.category) }}</span>
                <span>{{ item.department }} · {{ item.author }}</span>
                <span>{{ relativeTime(item.publishedAt) }}</span>
              </div>
            </div>
            <div class="oac-news-read">
              <span class="oac-num">{{ item.totalCount ? `${item.readCount}/${item.totalCount}` : `${item.readCount} 人` }}</span>
              <span class="oac-muted">已读</span>
            </div>
          </li>
        </ul>
        <div v-else class="oac-inline-empty">暂无已发布公告</div>
      </section>

      <section class="oac-card oac-home-panel">
        <header class="oac-panel-head">
          <div>
            <h2>今日会议</h2>
            <span class="oac-muted">{{ dateLabel }}</span>
          </div>
          <button class="oac-link" type="button" @click="emit('navigate', 'meetings')">会议日历 →</button>
        </header>
        <ol v-if="overview.meetings.length" class="oac-timeline">
          <li v-for="meeting in overview.meetings" :key="meeting.id" class="oac-timeline-item">
            <div class="oac-timeline-time">
              <strong>{{ fmtTime(meeting.startAt) }}</strong>
              <span>{{ fmtTime(meeting.endAt) }}</span>
            </div>
            <div class="oac-timeline-body">
              <button class="oac-timeline-title" type="button" @click="emit('open', { tab: 'meetings', id: meeting.id })">
                {{ meeting.title }}
              </button>
              <div class="oac-timeline-meta">
                <StatusBadge
                  v-if="meeting.status === 'FINISHED'"
                  label="已结束"
                  tone="ok"
                />
                <span>{{ meeting.room }}</span>
                <span>{{ meeting.participants.length }} 人</span>
              </div>
            </div>
          </li>
        </ol>
        <div v-else class="oac-inline-empty">今日暂无会议安排</div>
      </section>

      <section class="oac-card oac-home-panel">
        <header class="oac-panel-head">
          <div>
            <h2>我的待办</h2>
            <span class="oac-muted">公告确认、任务、会议与文档</span>
          </div>
          <span class="oac-panel-count">{{ overview.todos.length }}</span>
        </header>
        <ul v-if="overview.todos.length" class="oac-todo-list">
          <li
            v-for="todo in overview.todos"
            :key="todo.id"
            class="oac-todo"
            :class="{ 'is-overdue': isOverdue(todo.dueAt) }"
            role="button"
            tabindex="0"
            @click="emit('open', { tab: todo.type === 'ANNOUNCEMENT' ? 'announcements' : todo.type === 'MEETING' ? 'meetings' : todo.type === 'DOCUMENT' ? 'documents' : 'tasks', id: todo.relatedId })"
            @keyup.enter="emit('open', { tab: todo.type === 'ANNOUNCEMENT' ? 'announcements' : todo.type === 'MEETING' ? 'meetings' : todo.type === 'DOCUMENT' ? 'documents' : 'tasks', id: todo.relatedId })"
          >
            <span class="oac-todo-type">{{ TODO_TYPES[todo.type] || '协同' }}</span>
            <div class="oac-todo-main">
              <span class="oac-todo-title">{{ todo.title }}</span>
              <span class="oac-todo-due">{{ dueLabel(todo.dueAt) }}</span>
            </div>
            <StatusBadge :label="TASK_PRIORITY_MAP[todo.priority].label" :tone="TASK_PRIORITY_MAP[todo.priority].tone" />
          </li>
        </ul>
        <div v-else class="oac-inline-empty">待办已清空</div>
      </section>

      <section class="oac-card oac-home-panel">
        <header class="oac-panel-head">
          <div>
            <h2>我的任务</h2>
            <span class="oac-muted">按截止时间排序</span>
          </div>
          <button class="oac-link" type="button" @click="emit('navigate', 'tasks')">任务看板 →</button>
        </header>
        <ul v-if="overview.tasks.length" class="oac-task-mini-list">
          <li
            v-for="task in overview.tasks"
            :key="task.id"
            class="oac-task-mini"
            role="button"
            tabindex="0"
            @click="emit('open', { tab: 'tasks', id: task.id })"
            @keyup.enter="emit('open', { tab: 'tasks', id: task.id })"
          >
            <div class="oac-task-mini-head">
              <span class="oac-task-code">{{ task.code }}</span>
              <StatusBadge :label="taskStatusLabel(task)" :tone="taskTone(task)" />
            </div>
            <p class="oac-task-mini-title">{{ task.title }}</p>
            <div class="oac-task-mini-foot">
              <span class="oac-avatar tiny" aria-hidden="true">{{ initials(task.owner) }}</span>
              <span class="oac-muted">{{ priorityLabel(task.priority) }}优先级 · {{ dueLabel(task.dueAt) }}</span>
            </div>
            <div class="oac-progress" :aria-label="`进度 ${task.progress}%`">
              <span :style="{ width: `${task.progress}%` }"></span>
            </div>
          </li>
        </ul>
        <div v-else class="oac-inline-empty">暂无进行中的任务</div>
      </section>
    </div>
  </template>
</template>
