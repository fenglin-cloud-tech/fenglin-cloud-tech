<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { dateText, daysBetween, today } from '../../format'

const props = defineProps({
  project: { type: Object, default: null },
  tasks: { type: Array, default: () => [] },
  milestones: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saving: { type: Boolean, default: false }
})

const emit = defineEmits(['retry', 'create-milestone', 'reach-milestone'])

const showForm = ref(false)
const form = reactive({ name: '', dueDate: today(), weight: 10, amount: 0 })

const range = computed(() => {
  const starts = [props.project?.startDate, ...props.tasks.map(item => item.startDate)].filter(Boolean)
  const ends = [props.project?.endDate, ...props.tasks.map(item => item.endDate)].filter(Boolean)
  if (!starts.length || !ends.length) {
    return { start: today(), end: today(), days: 1 }
  }
  const start = starts.sort()[0]
  const end = ends.sort().slice(-1)[0]
  return { start, end, days: Math.max(1, daysBetween(start, end) + 1) }
})

const ticks = computed(() => {
  const count = 6
  return Array.from({ length: count }, (_, index) => {
    const offset = Math.round((range.value.days - 1) * (index / (count - 1)))
    const date = new Date(`${range.value.start}T00:00:00`)
    date.setDate(date.getDate() + offset)
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
  })
})

const todayLeft = computed(() => {
  const offset = daysBetween(range.value.start, today())
  return Math.max(0, Math.min(100, (offset / Math.max(1, range.value.days - 1)) * 100))
})

function barStyle(task) {
  if (!task.startDate || !task.endDate) {
    return { left: '0%', width: '0%' }
  }
  const offset = daysBetween(range.value.start, task.startDate)
  const width = Math.max(1, daysBetween(task.startDate, task.endDate) + 1)
  return {
    left: `${Math.max(0, (offset / Math.max(1, range.value.days - 1)) * 100)}%`,
    width: `${Math.min(100, Math.max(1.5, (width / Math.max(1, range.value.days)) * 100))}%`
  }
}

const dependencies = computed(() => props.tasks
  .filter(task => (task.dependsOn || []).length)
  .map(task => ({
    id: task.id,
    name: `${task.wbs} ${task.name}`,
    dependsOnText: task.dependsOnText
  })))

function submitMilestone() {
  if (!form.name.trim()) {
    return
  }
  emit('create-milestone', {
    name: form.name.trim(),
    dueDate: form.dueDate,
    weight: Number(form.weight || 0),
    amount: Number(form.amount || 0)
  })
  form.name = ''
  form.weight = 10
  form.amount = 0
  showForm.value = false
}
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载里程碑与甘特计划…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="计划加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else-if="project">
      <div class="pm-card">
        <div class="pm-card-head">
          <div>
            <h4>里程碑</h4>
            <span class="pm-muted">按计划权重与确认金额</span>
          </div>
          <button v-if="canWrite" class="pm-btn small" type="button" @click="showForm = !showForm">
            {{ showForm ? '收起' : '+ 新增里程碑' }}
          </button>
        </div>

        <div v-if="showForm" class="pm-inline-form">
          <input v-model="form.name" class="pm-input" placeholder="里程碑名称" aria-label="里程碑名称" />
          <input v-model="form.dueDate" class="pm-input" type="date" aria-label="里程碑日期" />
          <input v-model.number="form.weight" class="pm-input" type="number" min="0" max="100" placeholder="权重 %" aria-label="里程碑权重" />
          <input v-model.number="form.amount" class="pm-input" type="number" min="0" placeholder="确认金额" aria-label="里程碑金额" />
          <button class="pm-btn primary small" type="button" :disabled="saving" @click="submitMilestone">保存</button>
        </div>

        <div class="pm-milestone-list">
          <div v-for="item in milestones" :key="item.id" class="pm-milestone">
            <span class="pm-milestone-dot" :class="item.status.toLowerCase()" aria-hidden="true"></span>
            <div class="pm-milestone-body">
              <strong>{{ item.name }}</strong>
              <span class="pm-cell-sub">{{ dateText(item.dueDate) }} · 权重 {{ item.weight }}% · 确认金额 {{ item.amount ? `¥${Number(item.amount).toLocaleString()}` : '—' }}</span>
            </div>
            <div class="pm-actions">
              <button
                v-if="canWrite && item.status !== 'DONE'"
                class="pm-link-btn"
                type="button"
                :disabled="saving"
                @click="emit('reach-milestone', item)"
              >达成</button>
              <StatusBadge kind="milestone" :value="item.status" />
            </div>
          </div>
          <p v-if="!milestones.length" class="pm-muted">尚未设置里程碑。</p>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head">
          <h4>甘特视图</h4>
          <span class="pm-muted">{{ dateText(range.start) }} ~ {{ dateText(range.end) }} · {{ range.days }} 天</span>
        </div>
        <div class="pm-gantt">
          <div class="pm-gantt-ticks">
            <span v-for="tick in ticks" :key="tick">{{ tick.slice(5) }}</span>
          </div>
          <div class="pm-gantt-body">
            <div v-for="task in tasks" :key="task.id" class="pm-gantt-row">
              <div class="pm-gantt-label">
                <span class="pm-cell-no">{{ task.wbs }}</span>
                <span>{{ task.name }}</span>
              </div>
              <div class="pm-gantt-track">
                <span class="pm-gantt-today" :style="`left: ${todayLeft}%`" aria-hidden="true"></span>
                <span
                  class="pm-gantt-bar"
                  :class="`is-${task.status.toLowerCase()}`"
                  :style="barStyle(task)"
                  :title="`${task.name} · ${dateText(task.startDate)} ~ ${dateText(task.endDate)}`"
                >
                  <span class="pm-gantt-bar-fill" :style="`width: ${task.progress}%`"></span>
                </span>
              </div>
            </div>
            <p v-if="!tasks.length" class="pm-muted" style="padding: 12px;">暂无任务计划。</p>
          </div>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head"><h4>任务依赖关系</h4><span class="pm-muted">{{ dependencies.length }} 组前置关系</span></div>
        <div class="pm-mini-list">
          <div v-for="item in dependencies" :key="item.id" class="pm-mini-row">
            <span class="pm-cell-main">{{ item.name }}</span>
            <span class="pm-cell-sub">前置：{{ item.dependsOnText }}</span>
          </div>
          <p v-if="!dependencies.length" class="pm-muted">暂无任务依赖。</p>
        </div>
      </div>
    </template>
  </section>
</template>
