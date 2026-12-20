<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { PERSONAS } from '../constants'
import { clockText, dateText } from '../format'

const props = defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: '' },
  viewLabel: { type: String, default: '' },
  showPersona: { type: Boolean, default: false },
  overview: { type: Object, default: () => ({}) },
  loading: { type: Boolean, default: false }
})
const emit = defineEmits(['toggle-mock', 'persona-change', 'refresh'])

const now = ref(new Date())
let timer = null
onMounted(() => {
  timer = setInterval(() => {
    now.value = new Date()
  }, 1000)
})
onBeforeUnmount(() => clearInterval(timer))

const metrics = computed(() => [
  {
    key: 'submitted',
    label: '待确认订单',
    value: Number(props.overview.submitted || 0) + Number(props.overview.draft || 0),
    unit: '单',
    tone: 'warn'
  },
  {
    key: 'active',
    label: '执行中派车',
    value: props.overview.activeDispatches || 0,
    unit: '车',
    tone: 'accent'
  },
  {
    key: 'transit',
    label: '在途运单',
    value: props.overview.inTransit || 0,
    unit: '票',
    tone: 'info'
  },
  {
    key: 'alerts',
    label: '待处理告警',
    value: props.overview.openAlerts || 0,
    unit: '条',
    tone: 'danger'
  },
  {
    key: 'billing',
    label: '待确认计费',
    value: Number(props.overview.draftCalcs || 0) + Number(props.overview.pendingRecons || 0),
    unit: '笔',
    tone: 'ok'
  }
])
</script>

<template>
  <header class="tms-top">
    <div class="tms-top-main">
      <div class="tms-brand">
        <span class="tms-brand-mark" aria-hidden="true">枢</span>
        <div class="tms-brand-text">
          <strong>丰麟云枢 · 物流运输控制塔</strong>
          <em>TMS CONTROL TOWER / SCM-04 SINGLE WAYBILL</em>
        </div>
      </div>

      <div class="tms-top-right">
        <span class="tms-live" :class="{ on: !loading }">
          <i aria-hidden="true"></i>{{ loading ? '数据同步中' : '实时链路' }}
        </span>
        <span class="tms-clock">{{ dateText(now) }} {{ clockText(now) }}</span>
        <span v-if="mock" class="tms-mode-pill">演示数据</span>
        <span v-else class="tms-mode-pill real">真实接口</span>
        <select
          v-if="showPersona"
          class="tms-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">
            {{ item.label }}
          </option>
        </select>
        <span v-if="viewLabel" class="tms-view-label">{{ viewLabel }}</span>
        <div class="tms-user">
          <strong>{{ userName || '当前用户' }}</strong>
          <em>{{ tenantName || '—' }}</em>
        </div>
        <button class="tms-ghost-btn" type="button" @click="emit('refresh')">刷新</button>
        <button class="tms-ghost-btn" type="button" @click="emit('toggle-mock')">
          {{ mock ? '切真实接口' : '切演示数据' }}
        </button>
      </div>
    </div>

    <div class="tms-metric-strip">
      <div v-for="item in metrics" :key="item.key" class="tms-metric" :class="`tone-${item.tone}`">
        <span class="tms-metric-dot" aria-hidden="true"></span>
        <span class="tms-metric-label">{{ item.label }}</span>
        <strong>{{ item.value }}</strong>
        <em>{{ item.unit }}</em>
      </div>
      <div class="tms-strip-note">
        <span>SCM-04 唯一运单 SoR</span>
        <span>网点 / 承运商 / 线路主数据驱动</span>
      </div>
    </div>
  </header>
</template>
