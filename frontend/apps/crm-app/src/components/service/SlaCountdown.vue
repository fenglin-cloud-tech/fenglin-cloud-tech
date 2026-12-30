<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { SLA_STATUSES, metaOf } from '../../constants'
import { countdownText, slaSnapshot } from '../../sla'

const props = defineProps({
  request: { type: Object, default: () => ({}) },
  now: { type: [Number, Date], default: 0 },
  showHint: { type: Boolean, default: false },
  canEscalate: { type: Boolean, default: false },
  escalateLabel: { type: String, default: '升级' }
})

const emit = defineEmits(['escalate'])

// 30 秒刷新一次倒计时；外部传入 now 时用于测试与截图固定时刻
const tick = ref(Date.now())
let timer = null

onMounted(() => {
  timer = setInterval(() => {
    tick.value = Date.now()
  }, 30000)
})

onBeforeUnmount(() => {
  if (timer) {
    clearInterval(timer)
  }
})

const current = computed(() => (props.now ? props.now : tick.value))
const snapshot = computed(() => slaSnapshot(props.request, current.value))
const meta = computed(() => metaOf(SLA_STATUSES, snapshot.value.state))
const totalMinutes = computed(() => Number(props.request?.resolveMinutes || 0))
const timeLabel = computed(() => {
  if (snapshot.value.state === 'MET') {
    return '已达标'
  }
  if (snapshot.value.state === 'PAUSED') {
    return '已暂停'
  }
  return countdownText(snapshot.value.remainingMinutes)
})
const usedPercent = computed(() => {
  if (!totalMinutes.value) {
    return snapshot.value.state === 'BREACHED' ? 100 : 0
  }
  const used = totalMinutes.value - Number(snapshot.value.remainingMinutes || 0)
  return Math.min(100, Math.max(0, Math.round((used / totalMinutes.value) * 100)))
})
</script>

<template>
  <div class="crm-sla" :class="`is-${meta.tone}`" :title="`解决时限 ${request.resolveDueAt || '—'}`">
    <div class="crm-sla-top">
      <span class="crm-sla-state">{{ meta.label }}</span>
      <span class="crm-sla-time">{{ timeLabel }}</span>
    </div>
    <div class="crm-sla-bar" aria-hidden="true">
      <span :style="{ width: `${usedPercent}%` }"></span>
    </div>
    <p v-if="showHint" class="crm-sla-hint">{{ snapshot.hint }}</p>
    <button
      v-if="canEscalate && snapshot.escalate && !request.escalated"
      class="crm-btn danger small"
      type="button"
      @click="emit('escalate')"
    >
      {{ escalateLabel }}
    </button>
    <span v-else-if="request.escalated" class="crm-sla-escalated">已升级</span>
  </div>
</template>
