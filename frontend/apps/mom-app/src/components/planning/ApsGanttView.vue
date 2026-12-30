<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { MOM_PERMISSIONS } from '../../constants'
import { missingPermissionNotes, runActionState } from '../../permissions'
import { dateRange, daySpan, daysBetween, integer, isWeekend, shortDate, timeText, today, weekdayLabel } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('mom')

const state = reactive({ loading: true, error: '', schedule: null })
const rescheduling = ref(false)

const days = computed(() => {
  const { from, to } = state.schedule || {}
  return from && to ? dateRange(from, to) : []
})
const rows = computed(() => state.schedule?.rows || [])
const rescheduleAction = computed(() => runActionState({
  permissionSet: props.permissionSet,
  permission: MOM_PERMISSIONS.PLAN_RUN,
  label: 'APS 重新排程'
}))
const notes = computed(() => missingPermissionNotes(props.permissionSet, [MOM_PERMISSIONS.PLAN_RUN]))
const todayLine = computed(() => {
  if (!state.schedule?.from || !days.value.length) {
    return -1
  }
  return days.value.indexOf(today())
})

function leftOf(start) {
  if (!state.schedule?.from || !days.value.length) {
    return 0
  }
  return Math.max(0, daysBetween(state.schedule.from, start) / days.value.length * 100)
}

function widthOf(task) {
  if (!days.value.length) {
    return 0
  }
  return Math.min(100, daySpan(task.start, task.end) / days.value.length * 100)
}

function statusClass(status) {
  return `is-${String(status || 'PLANNED').toLowerCase().replace(/_/g, '-')}`
}

function taskTitle(task, workCenterName) {
  return `${task.orderNo} · ${task.materialName} ${taskQty(task)} · ${workCenterName} · ${task.start} ~ ${task.end}`
}

/** 排程由计划订单生成时没有工单数量，回落到工序名 */
function taskQty(task) {
  return task.qty ? `${task.qty}${task.unit}` : (task.operationName || '工序')
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    state.schedule = await client.value.apsSchedule()
  } catch (error) {
    state.error = error.message || 'APS 排程加载失败'
    state.schedule = null
  } finally {
    state.loading = false
  }
}

async function reschedule() {
  if (!rescheduleAction.value.allowed || rescheduling.value) {
    return
  }
  rescheduling.value = true
  try {
    state.schedule = await client.value.rescheduleAps()
    showToast(`已生成排程版本 ${state.schedule.version}，周末任务顺延至工作日`)
  } catch (error) {
    showToast(error.message || '重新排程失败')
  } finally {
    rescheduling.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <div class="mom-legend">
          <span><i class="mom-dot is-planned"></i>计划</span>
          <span><i class="mom-dot is-released"></i>已下达</span>
          <span><i class="mom-dot is-in-progress"></i>生产中</span>
          <span><i class="mom-dot is-done"></i>已完工</span>
        </div>
      </div>
      <div class="mom-toolbar-group">
        <span v-if="state.schedule" class="mom-version">{{ state.schedule.version }}</span>
        <button
          v-if="rescheduleAction.visible"
          class="mom-btn small primary"
          type="button"
          :disabled="!rescheduleAction.allowed || rescheduling"
          :title="rescheduleAction.allowed ? '按工作中心产能重新排程' : rescheduleAction.reason"
          @click="reschedule"
        >
          {{ rescheduling ? '排程中…' : '重新排程' }}
        </button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div v-if="state.schedule" class="mom-metric-grid">
      <div class="mom-metric">
        <span>排程任务</span>
        <strong>{{ integer(state.schedule.summary.taskCount) }}</strong>
        <em>{{ state.schedule.summary.workCenterCount }} 个工作中心</em>
      </div>
      <div class="mom-metric">
        <span>生产中 / 已下达</span>
        <strong>{{ integer(state.schedule.summary.inProgress) }} / {{ integer(state.schedule.summary.released) }}</strong>
        <em>APS 按日粒度排程</em>
      </div>
      <div class="mom-metric">
        <span>排程窗口</span>
        <strong>{{ shortDate(state.schedule.from) }} – {{ shortDate(state.schedule.to) }}</strong>
        <em>{{ days.length }} 天滚动窗口</em>
      </div>
      <div class="mom-metric">
        <span>最近排程</span>
        <strong>{{ state.schedule.version }}</strong>
        <em>{{ timeText(state.schedule.updatedAt) }}</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载 APS 排程甘特…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="APS 排程加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!rows.length || !days.length"
      state="empty"
      title="暂无排程结果"
      description="确认工单与工作中心产能后执行排程。"
    />

    <div v-else class="mom-card mom-gantt-card">
      <div class="mom-gantt">
        <div class="mom-gantt-head">
          <div class="mom-gantt-label-head">工作中心 / 任务</div>
          <div class="mom-gantt-day-head">
            <div
              v-for="day in days"
              :key="day"
              class="mom-gantt-day"
              :class="{ 'is-weekend': isWeekend(day), 'is-today': day === today() }"
            >
              <strong>{{ shortDate(day) }}</strong>
              <span>{{ weekdayLabel(day) }}</span>
            </div>
          </div>
        </div>

        <div v-for="row in rows" :key="row.workCenterCode" class="mom-gantt-row">
          <div class="mom-gantt-label">
            <strong>{{ row.workCenterName }}</strong>
            <code>{{ row.workCenterCode }}</code>
            <span class="mom-muted">{{ row.tasks.length }} 项任务</span>
          </div>
          <div class="mom-gantt-track">
            <div class="mom-gantt-bg" aria-hidden="true">
              <div
                v-for="day in days"
                :key="day"
                class="mom-gantt-col"
                :class="{ 'is-weekend': isWeekend(day) }"
              ></div>
            </div>
            <div
              v-if="todayLine >= 0"
              class="mom-gantt-today-line"
              :style="{ left: `${todayLine / days.length * 100}%` }"
              aria-hidden="true"
            ></div>
            <div
              v-for="task in row.tasks"
              :key="task.id"
              class="mom-gantt-bar"
              :class="statusClass(task.status)"
              :style="{ left: `${leftOf(task.start)}%`, width: `${widthOf(task)}%` }"
              :title="taskTitle(task, row.workCenterName)"
            >
              <strong>{{ task.orderNo }}</strong>
              <em>{{ task.materialName }} · {{ taskQty(task) }}</em>
            </div>
          </div>
        </div>
      </div>

      <div class="mom-gantt-foot">
        <span>甘特按日排程，同一工作中心的任务条不重叠；周末列以深色底标记</span>
        <span class="mom-muted">重新排程需 <code>mom:plan:run</code> · 窗口 {{ days.length }} 天</span>
      </div>
    </div>

    <PermissionNote
      :notes="notes"
      title="排程调整入口已按权限收起"
      description="当前角色可查看 APS 甘特；重新排程需要以下授权："
    />
  </section>
</template>
