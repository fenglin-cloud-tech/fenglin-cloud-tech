<script setup>
import { computed, onMounted, reactive, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { currency, today, weekdayText } from '../format'
import { LABELS } from '../constants'

const props = defineProps({
  client: { type: Object, required: true },
  org: { type: Object, required: true },
  can: { type: Function, required: true },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['navigate', 'notify'])

const state = reactive({
  loading: false,
  error: '',
  slots: [],
  queue: null,
  registrations: [],
  charges: [],
  settlements: [],
  supplementError: ''
})

const slotStats = computed(() => {
  const published = state.slots.filter(slot => slot.status === 'PUBLISHED')
  return {
    total: state.slots.length,
    published: published.length,
    available: state.slots.reduce((sum, slot) => sum + slot.available, 0),
    capacity: state.slots.reduce((sum, slot) => sum + slot.capacity, 0)
  }
})

const pendingChargeAmount = computed(() =>
  state.charges
    .filter(charge => ['PENDING_PAYMENT', 'DRAFT'].includes(charge.status))
    .reduce((sum, charge) => sum + charge.selfPayAmount, 0)
)

const fundAmount = computed(() =>
  state.settlements
    .filter(item => ['CONFIRMED', 'CLAIMED', 'RECONCILED'].includes(item.status))
    .reduce((sum, item) => sum + item.fundAmount, 0)
)

const departmentSummary = computed(() => {
  const map = new Map()
  state.slots.forEach(slot => {
    const key = slot.departmentId || 'unknown'
    if (!map.has(key)) {
      map.set(key, {
        departmentId: key,
        departmentName: slot.departmentName || key,
        slots: 0,
        available: 0
      })
    }
    const row = map.get(key)
    row.slots += 1
    row.available += slot.available
  })
  return [...map.values()]
})

const quickActions = computed(() =>
  [
    { key: 'patient', label: '患者建档与查重', desc: 'EMPI 主索引、重复合并', permission: 'cln:patient:read' },
    { key: 'registration', label: '号源与挂号', desc: '选号、挂号、签到', permission: 'cln:registration:read' },
    { key: 'visit', label: '叫号与接诊', desc: '队列、分诊、结束就诊', permission: 'cln:visit:read' },
    { key: 'emr', label: '医嘱与病历', desc: '开医嘱、签名、修订', permission: 'cln:order:read' },
    { key: 'results', label: '检验与影像', desc: 'LIS / PACS 结果', permission: 'cln:lis:read' },
    { key: 'charge', label: '医疗收费', desc: '试算、混合支付、日结', permission: 'fin:medical:read' },
    { key: 'insurance', label: '医保结算', desc: '结算、申报、对账', permission: 'fin:medical:read' }
  ].filter(item => props.can(item.permission))
)

async function load() {
  state.loading = true
  state.error = ''
  state.supplementError = ''
  try {
    const page = await props.client.listSlots({ slotDate: today(), size: 100 })
    state.slots = page.items
    const departmentId = props.org.departments[0]?.id
    if (departmentId) {
      state.queue = await props.client.getQueues({ departmentId, queueDate: today() })
    } else {
      state.queue = null
    }
  } catch (error) {
    state.error = error.message || '诊疗总览加载失败'
  } finally {
    state.loading = false
  }
  if (props.client.mock) {
    try {
      const [registrations, charges, settlements] = await Promise.all([
        props.client.supplement.listRegistrations({ visitDate: today(), size: 100 }),
        props.client.supplement.listCharges({ size: 100 }),
        props.client.supplement.listSettlements({ size: 100 })
      ])
      state.registrations = registrations.items
      state.charges = charges.items
      state.settlements = settlements.items
    } catch (error) {
      state.supplementError = error.message || '演示统计加载失败'
    }
  }
}

watch(() => props.client.mock, load)

onMounted(load)
</script>

<template>
  <section class="cln-view">
    <div v-if="state.error" class="cln-alert danger">
      {{ state.error }}
      <button class="cln-btn tiny" type="button" @click="load">重试</button>
    </div>

    <div class="cln-stat-grid">
      <article class="cln-stat">
        <span class="cln-stat-label">今日号源</span>
        <strong class="cln-stat-value">{{ slotStats.total }}</strong>
        <span class="cln-stat-foot">
          已发布 {{ slotStats.published }} · 余量 {{ slotStats.available }}
        </span>
      </article>
      <article class="cln-stat">
        <span class="cln-stat-label">当前候诊</span>
        <strong class="cln-stat-value">{{ state.queue?.waiting?.length ?? '—' }}</strong>
        <span class="cln-stat-foot">
          叫号中 {{ state.queue?.currentCalled?.length ?? 0 }} · 预计等待
          {{ state.queue?.estimatedWaitMinutes ?? 0 }} 分钟
        </span>
      </article>
      <article class="cln-stat">
        <span class="cln-stat-label">今日挂号</span>
        <strong class="cln-stat-value">
          {{ state.registrations.length || '—' }}
        </strong>
        <span class="cln-stat-foot">
          已签到
          {{ state.registrations.filter(item => ['CHECKED_IN', 'IN_VISIT'].includes(item.status)).length }}
          人次
        </span>
      </article>
      <article class="cln-stat">
        <span class="cln-stat-label">待收自付</span>
        <strong class="cln-stat-value">{{ currency(pendingChargeAmount) }}</strong>
        <span class="cln-stat-foot">已结算基金 {{ currency(fundAmount) }}</span>
      </article>
    </div>

    <div class="cln-overview-grid">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>今日号源结构</h3>
            <p class="cln-muted">按科室汇总的号源与余量，院区与科室来自号源数据本身。</p>
          </div>
          <button class="cln-btn tiny" type="button" @click="emit('navigate', 'registration')">
            进入号源
          </button>
        </header>
        <div v-if="state.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!departmentSummary.length" class="cln-empty">
          今日暂无号源，请先在「号源与挂号」生成并发布号源。
        </div>
        <table v-else class="cln-table">
          <thead>
            <tr>
              <th>科室</th>
              <th class="num">号源数</th>
              <th class="num">可约余量</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in departmentSummary" :key="row.departmentId">
              <td>{{ row.departmentName }}</td>
              <td class="num">{{ row.slots }}</td>
              <td class="num">{{ row.available }}</td>
              <td>
                <StatusBadge :value="row.available > 0 ? 'PUBLISHED' : 'FULL'" kind="SLOT_STATUSES" />
              </td>
            </tr>
          </tbody>
        </table>
      </article>

      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>今日候诊队列</h3>
            <p class="cln-muted">
              {{ state.queue?.departmentName || '首个可用科室' }} · {{ today() }} {{ weekdayText(today()) }}
            </p>
          </div>
          <button class="cln-btn tiny" type="button" @click="emit('navigate', 'visit')">
            进入叫号
          </button>
        </header>
        <div v-if="!state.queue" class="cln-empty">暂无科室上下文，请先在号源中维护科室。</div>
        <template v-else>
          <div v-if="state.queue.currentCalled.length" class="cln-called">
            <span class="cln-muted">正在就诊</span>
            <div class="cln-called-list">
              <span v-for="ticket in state.queue.currentCalled" :key="ticket.ticketId" class="cln-called-no">
                {{ ticket.queueNo }}
                <small>{{ ticket.patientName || ticket.visitNo }}</small>
              </span>
            </div>
          </div>
          <div v-if="!state.queue.waiting.length" class="cln-empty">当前没有候诊患者。</div>
          <ul v-else class="cln-waiting-list">
            <li v-for="ticket in state.queue.waiting.slice(0, 5)" :key="ticket.ticketId">
              <span class="cln-queue-no">{{ ticket.queueNo }}</span>
              <span>{{ ticket.patientName || ticket.visitNo }}</span>
              <span class="cln-muted">{{ ticket.doctorName }}</span>
              <StatusBadge :value="ticket.status" kind="TICKET_STATUSES" />
            </li>
          </ul>
        </template>
      </article>
    </div>

    <article class="cln-card">
      <header class="cln-card-head">
        <div>
          <h3>门诊闭环入口</h3>
          <p class="cln-muted">建档 → 挂号 → 签到叫号 → 接诊 → 医嘱/病历 → 收费 → 医保结算</p>
        </div>
      </header>
      <div class="cln-action-grid">
        <button
          v-for="item in quickActions"
          :key="item.key"
          class="cln-action-card"
          type="button"
          @click="emit('navigate', item.key)"
        >
          <strong>{{ item.label }}</strong>
          <span>{{ item.desc }}</span>
        </button>
      </div>
      <p v-if="state.supplementError" class="cln-muted" style="margin-top: 10px;">
        {{ state.supplementError }}
      </p>
    </article>

    <article class="cln-card">
      <header class="cln-card-head">
        <div>
          <h3>闭环状态说明</h3>
          <p class="cln-muted">
            当前为{{ client.mock ? '演示数据' : '真实接口' }}模式；真实接口只调用契约内路径，演示列表查询不会发往网关。
          </p>
        </div>
      </header>
      <div class="cln-flow">
        <span>患者建档</span><i>→</i><span>号源挂号</span><i>→</i><span>签到分诊</span><i>→</i>
        <span>接诊叫号</span><i>→</i><span>医嘱病历</span><i>→</i><span>医疗收费</span><i>→</i>
        <span>医保结算</span><i>→</i><span>申报对账</span>
      </div>
      <p class="cln-muted" style="margin-top: 8px;">
        演示视角：{{ userName || '当前用户' }}；当前状态字典 {{ Object.keys(LABELS).length }} 组。
      </p>
    </article>
  </section>
</template>
