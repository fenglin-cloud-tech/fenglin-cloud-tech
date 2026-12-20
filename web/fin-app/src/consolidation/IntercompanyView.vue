<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { intercompanyActionState } from './actions'
import {
  INTERCOMPANY_STATUSES,
  intercompanyStatusMeta,
  intercompanyTypeLabel
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ period: '2026-12', status: 'ALL' })
const periods = ref(['2026-10', '2026-11', '2026-12'])
const dialog = ref({ open: false, target: null, matchedAmount: 0, comment: '', error: '', saving: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const can = computed(() => permission => permission === 'fin:consolidation:write' && props.canWrite)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function stateOf(item) {
  return intercompanyActionState(item, { can: can.value }).match
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.intercompanyTransactions(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '内部交易加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { period: '2026-12', status: 'ALL' }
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
    matchedAmount: item.matchedAmount || item.amount,
    comment: '',
    error: '',
    saving: false
  }
}

async function confirm() {
  const target = dialog.value.target
  if (!target) {
    return
  }
  const matchedAmount = Number(dialog.value.matchedAmount) || 0
  if (matchedAmount < 0) {
    dialog.value.error = '已对账金额不能为负数'
    return
  }
  dialog.value.saving = true
  dialog.value.error = ''
  try {
    const result = await props.client.matchIntercompany(target.id, {
      matchedAmount,
      comment: dialog.value.comment
    })
    dialog.value.open = false
    showToast(result?.status === 'MATCHED'
      ? `内部交易 ${target.no} 已对平`
      : `内部交易 ${target.no} 已登记，仍存在差异 ${money(target.amount - matchedAmount)}`)
    await load()
    emit('changed', '')
  } catch (e) {
    dialog.value.error = e.message || '内部交易对账失败'
  } finally {
    dialog.value.saving = false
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
          <span>对账期间</span>
          <select v-model="filters.period" aria-label="按期间筛选内部交易">
            <option v-for="item in periods" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>对账状态</span>
          <select v-model="filters.status" aria-label="按状态筛选内部交易">
            <option value="ALL">全部状态</option>
            <option v-for="item in INTERCOMPANY_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          已对平 <b>{{ list.summary.matched || 0 }}</b> 笔 · 差异 <b class="fin-danger-text">{{ list.summary.diff || 0 }}</b> 笔 · 未对账 <b>{{ list.summary.unmatched || 0 }}</b> 笔 · 差异金额 <b>{{ money(list.summary.difference) }}</b>
        </div>
        <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
          {{ canWrite ? '可登记内部交易对账' : '只读（缺少 fin:consolidation:write）' }}
        </span>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">内部交易对账已禁用：缺少 <code>fin:consolidation:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载内部交易…" />
      <StatusState v-else-if="list.error" state="error" title="内部交易加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="没有符合条件的内部交易" description="切换期间或状态后重新查询。" />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>交易编号 / 类型</th>
              <th>出让方 → 受让方</th>
              <th class="right">交易金额</th>
              <th class="right">已对账</th>
              <th class="right">差异</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ intercompanyTypeLabel(item.type) }} · {{ item.invoiceNo || '无发票号' }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.seller }} → {{ item.buyer }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.memo }}</span>
              </td>
              <td class="right fin-num">{{ money(item.amount) }}</td>
              <td class="right fin-num">{{ money(item.matchedAmount) }}</td>
              <td class="right fin-num" :class="{ 'fin-danger-text': item.difference !== 0 }">{{ money(item.difference) }}</td>
              <td>
                <StatusBadge :label="intercompanyStatusMeta(item.status).label" :tone="intercompanyStatusMeta(item.status).tone" />
                <span v-if="item.matchedAt" class="fin-cell-sub fin-muted">{{ item.matchedAt }}</span>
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
                  对账
                </button>
                <span v-else class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="dialog.open" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="内部交易对账">
        <div class="fin-modal-head">
          <div>
            <h3>内部交易对账</h3>
            <p class="fin-modal-sub fin-muted">
              {{ dialog.target?.no }} · {{ dialog.target?.seller }} → {{ dialog.target?.buyer }} · 交易金额 {{ money(dialog.target?.amount) }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="dialog.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field">
              <span>对方已确认金额</span>
              <input v-model.number="dialog.matchedAmount" type="number" min="0" step="1000" aria-label="对方已确认金额" />
            </label>
            <label class="fin-field fin-field-wide">
              <span>对账说明</span>
              <input v-model="dialog.comment" type="text" placeholder="如：差异为运费归属，已与对方确认" />
            </label>
          </div>
          <p v-if="Number(dialog.matchedAmount) !== dialog.target?.amount" class="fin-form-error">
            对账金额与交易金额差异 {{ money((dialog.target?.amount || 0) - (Number(dialog.matchedAmount) || 0)) }} 元，登记后状态为「存在差异」。
          </p>
          <p v-if="dialog.error" class="fin-form-error">{{ dialog.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="dialog.saving" @click="confirm">
            {{ dialog.saving ? '登记中…' : '确认对账' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
