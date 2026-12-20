<script setup>
import { computed } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { TASK_STATUSES, TASK_STATUS_FLOW } from '../../constants'
import { dateText, progressPercent } from '../../format'

const props = defineProps({
  project: { type: Object, default: null },
  tasks: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saving: { type: Boolean, default: false }
})

const emit = defineEmits(['retry', 'move', 'progress', 'edit'])

const columns = computed(() => TASK_STATUSES.map(meta => ({
  ...meta,
  items: props.tasks.filter(task => task.status === meta.value)
})))

function nextStatus(status) {
  const index = TASK_STATUS_FLOW.indexOf(status)
  return index >= 0 && index < TASK_STATUS_FLOW.length - 1 ? TASK_STATUS_FLOW[index + 1] : ''
}

function advance(task) {
  const next = nextStatus(task.status)
  if (next) {
    emit('move', task, next)
  }
}
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载任务看板…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="任务看板加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else>
      <div class="pm-board">
        <div v-for="column in columns" :key="column.value" class="pm-board-col">
          <header class="pm-board-head">
            <span>{{ column.label }}</span>
            <strong>{{ column.items.length }}</strong>
          </header>
          <div class="pm-board-body">
            <article v-for="task in column.items" :key="task.id" class="pm-board-card">
              <div class="pm-board-card-head">
                <span class="pm-cell-no">{{ task.wbs }}</span>
                <StatusBadge kind="priority" :value="task.priority" />
              </div>
              <h4>{{ task.name }}</h4>
              <p class="pm-cell-sub">{{ task.owner || '未指定' }} · {{ dateText(task.endDate) }}</p>
              <div class="pm-progress"><span :style="`width: ${progressPercent(task.progress)}%`"></span></div>
              <div class="pm-board-card-foot">
                <span class="pm-muted">{{ progressPercent(task.progress) }}%</span>
                <div class="pm-actions">
                  <button v-if="canWrite && task.status !== 'DONE'" class="pm-link-btn" type="button" @click="emit('progress', task, 10)">+10%</button>
                  <button v-if="canWrite && task.status !== 'DONE'" class="pm-link-btn" type="button" @click="advance(task)">推进</button>
                  <button v-if="canWrite" class="pm-link-btn" type="button" @click="emit('edit', task)">编辑</button>
                </div>
              </div>
            </article>
            <p v-if="!column.items.length" class="pm-board-empty">暂无任务</p>
          </div>
        </div>
      </div>
      <p class="pm-muted" style="margin-top: 10px; font-size: 11.5px;">
        看板按状态推进：待开始 → 进行中 → 待验收 → 已完成；已完成任务需通过编辑回退状态后才能继续调整。
      </p>
    </template>
  </section>
</template>
