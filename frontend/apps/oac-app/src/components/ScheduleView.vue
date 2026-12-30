<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from './StatusState.vue'
import { SCHEDULE_TYPES, SCHEDULE_TYPE_MAP } from '../constants'
import { fmtFullDate, fmtRange, monthLabel, relativeDay, todayISO, weekDates, weekdayLabel } from '../format'

const props = defineProps({
  scope: { type: String, default: 'mine' },
  weekAnchor: { type: String, default: '' },
  schedules: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  actionLoading: { type: Boolean, default: false },
  actionError: { type: String, default: '' },
  actionNotice: { type: String, default: '' }
})

const emit = defineEmits(['scope-change', 'week-change', 'create', 'retry'])

const showCreate = ref(false)
const formError = ref('')
const form = reactive({
  title: '',
  date: props.weekAnchor || todayISO(),
  startTime: '09:00',
  endTime: '10:00',
  type: 'FOCUS',
  visibility: 'TEAM',
  location: ''
})

const days = computed(() => weekDates(props.weekAnchor || todayISO()))
const rangeLabel = computed(() => {
  const list = days.value
  const first = list[0]
  const last = list[6]
  const start = `${monthLabel(Number(first.slice(0, 4)), Number(first.slice(5, 7)))} ${first.slice(8)}日`
  const end = `${last.slice(8)}日`
  return `${start} – ${end}`
})

const grouped = computed(() => {
  const map = {}
  days.value.forEach(date => {
    map[date] = props.schedules
      .filter(item => String(item.startAt).slice(0, 10) === date)
      .sort((a, b) => String(a.startAt).localeCompare(String(b.startAt)))
  })
  return map
})

const summary = computed(() => {
  let meetingCount = 0
  let focusMinutes = 0
  let otherCount = 0
  props.schedules.forEach(item => {
    if (item.type === 'MEETING' || item.type === 'REVIEW') {
      meetingCount += 1
    } else if (item.type === 'FOCUS') {
      const start = new Date(String(item.startAt).replace(' ', 'T')).getTime()
      const end = new Date(String(item.endAt).replace(' ', 'T')).getTime()
      if (!Number.isNaN(start) && !Number.isNaN(end) && end > start) {
        focusMinutes += Math.round((end - start) / 60000)
      }
    } else {
      otherCount += 1
    }
  })
  return {
    meetingCount,
    focusHours: Math.round((focusMinutes / 60) * 10) / 10,
    otherCount,
    total: props.schedules.length
  }
})

function shiftWeek(offset) {
  emit('week-change', offset)
}

function goToday() {
  emit('week-change', 0)
}

function openCreate() {
  Object.assign(form, {
    title: '',
    date: props.weekAnchor || todayISO(),
    startTime: '09:00',
    endTime: '10:00',
    type: 'FOCUS',
    visibility: 'TEAM',
    location: ''
  })
  formError.value = ''
  showCreate.value = true
}

function submitCreate() {
  if (!form.title.trim()) {
    formError.value = '请填写日程标题'
    return
  }
  if (form.endTime <= form.startTime) {
    formError.value = '结束时间需晚于开始时间'
    return
  }
  formError.value = ''
  emit('create', { ...form, title: form.title.trim() })
  showCreate.value = false
}

function typeOf(item) {
  return SCHEDULE_TYPE_MAP[item.type] || SCHEDULE_TYPE_MAP.MEETING
}

function dayTitle(date) {
  const relative = relativeDay(date)
  const weekday = weekdayLabel(date)
  return relative === weekday ? weekday : `${relative} · ${weekday}`
}
</script>

<template>
  <div v-if="actionError" class="oac-banner error" role="alert">{{ actionError }}</div>
  <div v-else-if="actionNotice" class="oac-banner info" role="status">{{ actionNotice }}</div>

  <section class="oac-toolbar oac-card">
    <div class="oac-filters">
      <div class="oac-seg" role="group" aria-label="日程范围">
        <button
          class="oac-seg-btn"
          :class="{ active: scope === 'mine' }"
          type="button"
          @click="emit('scope-change', 'mine')"
        >
          我的日程
        </button>
        <button
          class="oac-seg-btn"
          :class="{ active: scope === 'team' }"
          type="button"
          @click="emit('scope-change', 'team')"
        >
          团队日程
        </button>
      </div>
      <div class="oac-week-nav">
        <button class="oac-icon-btn" type="button" aria-label="上一周" @click="shiftWeek(-1)">‹</button>
        <span class="oac-week-label">{{ rangeLabel }}</span>
        <button class="oac-icon-btn" type="button" aria-label="下一周" @click="shiftWeek(1)">›</button>
        <button class="oac-btn small ghost" type="button" @click="goToday">本周</button>
      </div>
    </div>
    <div class="oac-toolbar-right">
      <span class="oac-muted">{{ scope === 'mine' ? '仅本人可见' : '团队成员可见' }} · 共 {{ summary.total }} 项</span>
      <button v-if="canWrite" class="oac-btn primary" type="button" @click="openCreate">新建日程</button>
      <span v-else class="oac-readonly-chip" title="缺少 oac:meeting:write 权限">日程只读</span>
    </div>
  </section>

  <section class="oac-week-summary" aria-label="本周概览">
    <article class="oac-summary-item">
      <span class="oac-summary-label">会议与评审</span>
      <strong class="oac-summary-value">{{ summary.meetingCount }}<small> 场</small></strong>
    </article>
    <article class="oac-summary-item">
      <span class="oac-summary-label">专注时间</span>
      <strong class="oac-summary-value">{{ summary.focusHours }}<small> 小时</small></strong>
    </article>
    <article class="oac-summary-item">
      <span class="oac-summary-label">外出与个人</span>
      <strong class="oac-summary-value">{{ summary.otherCount }}<small> 项</small></strong>
    </article>
    <article class="oac-summary-item is-hint">
      <span class="oac-summary-label">视图说明</span>
      <span class="oac-muted">团队日程汇总成员公开日程，私有日程仅本人可见。</span>
    </article>
  </section>

  <StatusState v-if="loading" state="loading" title="正在加载日程…" />
  <StatusState
    v-else-if="error"
    state="error"
    title="日程加载失败"
    :description="error"
    @retry="emit('retry')"
  />
  <StatusState
    v-else-if="!schedules.length"
    state="empty"
    title="本周暂无日程"
    description="可新建会议、专注时间或外出日程，团队成员将按可见范围查看。"
  >
    <template #action>
      <button v-if="canWrite" class="oac-btn primary" type="button" @click="openCreate">新建日程</button>
    </template>
  </StatusState>

  <section v-else class="oac-week" aria-label="周日程">
    <article
      v-for="date in days"
      :key="date"
      class="oac-week-col"
      :class="{ 'is-today': date === todayISO(), 'is-weekend': [0, 6].includes(new Date(`${date}T00:00:00`).getDay()) }"
    >
      <header class="oac-week-head">
        <span class="oac-week-day">{{ dayTitle(date) }}</span>
        <span class="oac-week-date oac-num">{{ fmtFullDate(date) }}</span>
      </header>
      <div class="oac-week-events">
        <div
          v-for="item in grouped[date]"
          :key="item.id"
          class="oac-event"
          :class="`is-${typeOf(item).color}`"
        >
          <div class="oac-event-time oac-num">{{ fmtRange(item.startAt, item.endAt) }}</div>
          <div class="oac-event-title">{{ item.title }}</div>
          <div class="oac-event-meta">
            <span>{{ typeOf(item).label }}</span>
            <span v-if="item.location">· {{ item.location }}</span>
          </div>
          <div v-if="scope === 'team'" class="oac-event-owner">
            <span class="oac-avatar tiny" aria-hidden="true">{{ item.owner.slice(-2) }}</span>
            {{ item.owner }} · {{ item.department }}
          </div>
        </div>
        <div v-if="!grouped[date].length" class="oac-week-empty">—</div>
      </div>
    </article>
  </section>

  <div v-if="showCreate" class="oac-modal-backdrop" role="presentation" @click.self="showCreate = false">
    <section class="oac-modal is-narrow" role="dialog" aria-modal="true" aria-label="新建日程">
      <header class="oac-modal-head">
        <div>
          <span class="oac-kicker">NEW SCHEDULE</span>
          <h2>新建日程</h2>
        </div>
        <button class="oac-icon-btn" type="button" aria-label="关闭" @click="showCreate = false">×</button>
      </header>
      <div class="oac-modal-body">
        <label class="oac-field full">
          <span class="oac-field-label">日程标题 *</span>
          <input v-model="form.title" class="oac-input" placeholder="如：协同办公需求澄清" aria-label="日程标题" />
        </label>
        <div class="oac-form-grid">
          <label class="oac-field">
            <span class="oac-field-label">日期</span>
            <input v-model="form.date" class="oac-input" type="date" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">类型</span>
            <select v-model="form.type" class="oac-select">
              <option v-for="item in SCHEDULE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">开始时间</span>
            <input v-model="form.startTime" class="oac-input" type="time" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">结束时间</span>
            <input v-model="form.endTime" class="oac-input" type="time" />
          </label>
          <label class="oac-field">
            <span class="oac-field-label">可见范围</span>
            <select v-model="form.visibility" class="oac-select">
              <option value="TEAM">团队可见</option>
              <option value="PRIVATE">仅自己可见</option>
            </select>
          </label>
          <label class="oac-field">
            <span class="oac-field-label">地点</span>
            <input v-model="form.location" class="oac-input" placeholder="云枢厅 / 工位 / 客户现场" />
          </label>
        </div>
        <p v-if="formError" class="oac-form-error" role="alert">{{ formError }}</p>
      </div>
      <footer class="oac-modal-foot">
        <button class="oac-btn ghost" type="button" @click="showCreate = false">取消</button>
        <button class="oac-btn primary" type="button" :disabled="actionLoading" @click="submitCreate">
          保存日程
        </button>
      </footer>
    </section>
  </div>
</template>
