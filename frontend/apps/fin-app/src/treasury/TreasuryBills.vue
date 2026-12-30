<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { treasuryBillActionState } from './actions'
import {
  TREASURY_BILL_STATUSES,
  TREASURY_BILL_TYPES,
  treasuryBillStatusMeta,
  treasuryBillTypeMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ type: 'ALL', status: 'ALL' })
const dialog = ref({ open: false, target: null, endorsedTo: '', error: '', saving: false })
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)
const can = computed(() => permission => permission === 'fin:treasury:write' && props.canWrite)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

function stateOf(item) {
  return treasuryBillActionState(item, { can: can.value }).endorse
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.treasuryBills(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '票据加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { type: 'ALL', status: 'ALL' }
  load()
}

function openDialog(item) {
  const state = stateOf(item)
  if (!state.visible || !state.allowed) {
    showToast(state.reason)
    return
  }
  dialog.value = { open: true, target: item, endorsedTo: '', error: '', saving: false }
}

async function confirm() {
  const target = dialog.value.target
  if (!target) {
    return
  }
  if (!dialog.value.endorsedTo.trim()) {
    dialog.value.error = '请填写被背书人'
    return
  }
  dialog.value.saving = true
  dialog.value.error = ''
  try {
    await props.client.endorseTreasuryBill(target.id, { endorsedTo: dialog.value.endorsedTo.trim() })
    dialog.value.open = false
    showToast(`票据 ${target.no} 已背书给 ${dialog.value.endorsedTo.trim()}`)
    await load()
    emit('changed', '')
  } catch (e) {
    dialog.value.error = e.message || '票据背书失败'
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
          <span>票据类型</span>
          <select v-model="filters.type" aria-label="按票据类型筛选">
            <option value="ALL">全部类型</option>
            <option v-for="item in TREASURY_BILL_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>票据状态</span>
          <select v-model="filters.status" aria-label="按票据状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in TREASURY_BILL_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          在库 <b>{{ list.summary.inStock || 0 }}</b> 张 / <b>{{ money(list.summary.inStockAmount) }}</b> · 已贴现 <b>{{ list.summary.discounted || 0 }}</b> · 已背书 <b>{{ list.summary.endorsed || 0 }}</b> · 已到期 <b>{{ list.summary.matured || 0 }}</b>
        </div>
        <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
          {{ canWrite ? '可背书票据' : '只读（缺少 fin:treasury:write）' }}
        </span>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">票据背书已禁用：缺少 <code>fin:treasury:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载票据…" />
      <StatusState v-else-if="list.error" state="error" title="票据加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="没有符合条件的票据" description="调整票据类型或状态后重新查询。" />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>票据号 / 类型</th>
              <th>出票人</th>
              <th class="right">票面金额</th>
              <th>出票 / 到期</th>
              <th>承兑银行</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span class="fin-cell-sub fin-muted">{{ treasuryBillTypeMeta(item.type).label }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.drawer }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.memo }}</span>
              </td>
              <td class="right fin-num">{{ item.currency }} {{ money(item.amount) }}</td>
              <td>
                <span class="fin-cell-main">{{ item.issueDate }}</span>
                <span class="fin-cell-sub fin-muted">到期 {{ item.dueDate }}</span>
              </td>
              <td>{{ item.bank }}</td>
              <td>
                <StatusBadge :label="treasuryBillStatusMeta(item.status).label" :tone="treasuryBillStatusMeta(item.status).tone" />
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
                  背书
                </button>
                <span v-else class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="dialog.open" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" aria-label="票据背书">
        <div class="fin-modal-head">
          <div>
            <h3>票据背书</h3>
            <p class="fin-modal-sub fin-muted">
              {{ dialog.target?.no }} · 票面 {{ dialog.target?.currency }} {{ money(dialog.target?.amount) }} · 到期 {{ dialog.target?.dueDate }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="dialog.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>被背书人</span>
              <input v-model="dialog.endorsedTo" type="text" placeholder="如：苏州精密机械有限公司" aria-label="被背书人" />
            </label>
          </div>
          <p class="fin-muted">背书后票据权利转移，需同步登记被背书人与背书日期，并更新票据台账。</p>
          <p v-if="dialog.error" class="fin-form-error">{{ dialog.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="fin-btn primary" type="button" :disabled="dialog.saving" @click="confirm">
            {{ dialog.saving ? '背书中…' : '确认背书' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
