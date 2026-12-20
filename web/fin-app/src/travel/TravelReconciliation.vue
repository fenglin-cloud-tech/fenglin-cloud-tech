<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { travelReconActionState } from './actions'
import { travelReconStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const periods = ref([])
const filters = ref({ period: '' })
const dialog = ref({ open: false, target: null, reportNo: '', error: '', saving: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const can = computed(() => permission => permission === 'fin:travel:write' && props.canWrite)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function stateOf(item) {
  return travelReconActionState(item, { can: can.value }).writeBack
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.travelReconciliations({ period: filters.value.period })
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
    if (!periods.value.length) {
      periods.value = (data?.items || []).map(item => item.period)
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '对账单加载失败' }
  }
}

async function loadPeriods() {
  try {
    const data = await props.client.travelReconciliations({})
    periods.value = [...new Set((data?.items || []).map(item => item.period))].sort().reverse()
  } catch {
    periods.value = []
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { period: '' }
  load()
}

function openDialog(item) {
  const state = stateOf(item)
  if (!state.visible || !state.allowed) {
    showToast(state.reason)
    return
  }
  dialog.value = {
    open: true,
    target: item,
    reportNo: `EXP-${item.period}-`,
    error: '',
    saving: false
  }
}

async function confirm() {
  const target = dialog.value.target
  if (!target) {
    return
  }
  if (!dialog.value.reportNo.trim()) {
    dialog.value.error = '请填写回写的费用报销单号'
    return
  }
  dialog.value.saving = true
  dialog.value.error = ''
  try {
    await props.client.writeBackTravelReconciliation(target.id, { expenseReportNo: dialog.value.reportNo.trim() })
    dialog.value.open = false
    showToast(`对账单 ${target.no} 已回写报销单 ${dialog.value.reportNo.trim()}`)
    await load()
    emit('changed', '')
  } catch (e) {
    dialog.value.error = e.message || '回写报销失败'
  } finally {
    dialog.value.saving = false
  }
}

onMounted(() => {
  load()
  loadPeriods()
})
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>对账期间</span>
          <select v-model="filters.period" aria-label="按期间筛选对账单">
            <option value="">全部期间</option>
            <option v-for="item in periods" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          已确认待回写 <b>{{ (list.summary.confirmed || 0) }}</b> 期 · 已回写 <b>{{ list.summary.writtenBack || 0 }}</b> 期 · 对账金额 <b>{{ money(list.summary.amount) }}</b> · 发票 <b>{{ list.summary.invoiceCount || 0 }}</b> 张
        </div>
        <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
          {{ canWrite ? '可回写报销' : '只读（缺少 fin:travel:write）' }}
        </span>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">回写报销已禁用：缺少 <code>fin:travel:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载月度对账单…" />
      <StatusState v-else-if="list.error" state="error" title="对账单加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="没有符合条件的对账单"
        description="切换对账期间查看历史对账与回写记录。"
      />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>对账单号 / 渠道</th>
              <th>期间</th>
              <th class="right">申请 / 预订</th>
              <th class="right">对账金额</th>
              <th class="right">差异</th>
              <th>状态</th>
              <th>报销单号</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.channel }}</span>
              </td>
              <td>{{ item.period }}</td>
              <td class="right fin-num">{{ item.requestCount }} / {{ item.bookingCount }}</td>
              <td class="right fin-num">{{ money(item.totalAmount) }}</td>
              <td class="right fin-num" :class="{ 'fin-danger-text': item.difference !== 0 }">{{ money(item.difference) }}</td>
              <td>
                <StatusBadge :label="travelReconStatusMeta(item.status).label" :tone="travelReconStatusMeta(item.status).tone" />
              </td>
              <td>
                <span class="fin-cell-main">{{ item.expenseReportNo || '—' }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.writtenBackAt || item.confirmedAt }}</span>
              </td>
              <td class="right">
                <button
                  v-if="stateOf(item).visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!stateOf(item).allowed"
                  :title="stateOf(item).reason"
                  @click="openDialog(item)"
                >
                  回写报销
                </button>
                <span v-else class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="dialog.open" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="回写报销">
        <div class="fin-modal-head">
          <div>
            <h3>回写费用报销</h3>
            <p class="fin-modal-sub fin-muted">
              {{ dialog.target?.no }} · {{ dialog.target?.period }} · 对账金额 {{ money(dialog.target?.totalAmount) }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="dialog.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>费用报销单号</span>
              <input v-model="dialog.reportNo" type="text" placeholder="如 EXP-2026-12-0201" aria-label="费用报销单号" />
            </label>
          </div>
          <p class="fin-muted">
            回写将把本期对账金额与发票按出差人拆分至费用报销单，生成差旅费报销明细并关联发票池。
          </p>
          <p v-if="dialog.error" class="fin-form-error">{{ dialog.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="dialog.saving" @click="confirm">
            {{ dialog.saving ? '回写中…' : '确认回写' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
