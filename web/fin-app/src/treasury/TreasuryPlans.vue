<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { treasuryPlanActionState } from './actions'
import {
  TREASURY_PLAN_CATEGORIES,
  TREASURY_PLAN_STATUSES,
  treasuryPlanCategoryLabel,
  treasuryPlanStatusMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ period: '2026-12', status: 'ALL' })
const periods = ref(['2026-10', '2026-11', '2026-12'])
const submitting = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const can = computed(() => permission => permission === 'fin:treasury:write' && props.canWrite)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

function stateOf(item) {
  return treasuryPlanActionState(item, { can: can.value }).submit
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.treasuryPlans(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '资金计划加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { period: '2026-12', status: 'ALL' }
  load()
}

async function submit(item) {
  const state = stateOf(item)
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  submitting.value = item.id
  try {
    await props.client.submitTreasuryPlan(item.id)
    showToast(`资金计划 ${item.no} 已提交审批`)
    await load()
    emit('changed', '')
  } catch (e) {
    showToast(e.message || '资金计划提交失败')
  } finally {
    submitting.value = ''
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>计划期间</span>
          <select v-model="filters.period" aria-label="按期间筛选资金计划">
            <option v-for="item in periods" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>计划状态</span>
          <select v-model="filters.status" aria-label="按状态筛选资金计划">
            <option value="ALL">全部状态</option>
            <option v-for="item in TREASURY_PLAN_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          计划流入 <b>{{ money(list.summary.plannedInflow) }}</b> · 计划流出 <b>{{ money(list.summary.plannedOutflow) }}</b> · 实际流入 <b>{{ money(list.summary.actualInflow) }}</b> · 实际流出 <b>{{ money(list.summary.actualOutflow) }}</b>
        </div>
        <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
          {{ canWrite ? '可提交资金计划' : '只读（缺少 fin:treasury:write）' }}
        </span>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">资金计划提交已禁用：缺少 <code>fin:treasury:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载资金计划…" />
      <StatusState v-else-if="list.error" state="error" title="资金计划加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="没有符合条件的资金计划" description="切换期间或状态后重新查询。" />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>计划编号 / 法人主体</th>
              <th>用途</th>
              <th class="right">计划流入 / 流出</th>
              <th class="right">实际流入 / 流出</th>
              <th class="right">净额差异</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.entity }} · {{ item.period }} · {{ item.owner }}</span>
              </td>
              <td>{{ treasuryPlanCategoryLabel(item.category) }}</td>
              <td class="right fin-num">
                {{ money(item.plannedInflow) }}
                <span class="fin-cell-sub fin-muted">{{ money(item.plannedOutflow) }}</span>
              </td>
              <td class="right fin-num">
                {{ money(item.actualInflow) }}
                <span class="fin-cell-sub fin-muted">{{ money(item.actualOutflow) }}</span>
              </td>
              <td class="right fin-num" :class="{ 'fin-danger-text': Math.abs(item.difference) > 100000 }">{{ money(item.difference) }}</td>
              <td>
                <StatusBadge :label="treasuryPlanStatusMeta(item.status).label" :tone="treasuryPlanStatusMeta(item.status).tone" />
              </td>
              <td class="right">
                <button
                  v-if="stateOf(item).visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!stateOf(item).allowed || submitting === item.id"
                  :title="stateOf(item).reason"
                  @click="submit(item)"
                >
                  {{ submitting === item.id ? '提交中…' : '提交审批' }}
                </button>
                <span v-else class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p class="fin-muted" style="margin-top: 10px;">
        资金计划按「法人主体 × 活动类别」编制，计划与实际偏差超过 20% 时禁止提交，需补充差异说明。
      </p>
    </section>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
