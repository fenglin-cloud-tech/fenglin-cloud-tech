<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { travelBookingActionState } from './actions'
import {
  TRAVEL_BOOKING_STATUSES,
  TRAVEL_BOOKING_TYPES,
  travelBookingStatusMeta,
  travelBookingTypeMeta
} from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ type: 'ALL', status: 'ALL' })
const dialog = ref({ open: false, mode: 'change', target: null, error: '', saving: false })
const form = ref({ departDate: '', returnDate: '', changeFee: 200, reason: '' })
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
  return travelBookingActionState(item, { can: can.value })
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.travelBookings(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '预订记录加载失败' }
  }
}

function search() {
  load()
}

function reset() {
  filters.value = { type: 'ALL', status: 'ALL' }
  load()
}

function openDialog(item, mode) {
  const state = stateOf(item)[mode]
  if (!state.visible || !state.allowed) {
    showToast(state.reason)
    return
  }
  form.value = {
    departDate: String(item.departDate || '').slice(0, 10),
    returnDate: String(item.returnDate || '').slice(0, 10),
    changeFee: 200,
    reason: ''
  }
  dialog.value = { open: true, mode, target: item, error: '', saving: false }
}

async function confirm() {
  const target = dialog.value.target
  if (!target) {
    return
  }
  if (!form.value.reason.trim()) {
    dialog.value.error = dialog.value.mode === 'cancel' ? '请填写取消原因' : '请填写改签原因'
    return
  }
  dialog.value.saving = true
  dialog.value.error = ''
  try {
    if (dialog.value.mode === 'change') {
      await props.client.changeTravelBooking(target.id, {
        departDate: form.value.departDate,
        returnDate: form.value.returnDate,
        changeFee: Number(form.value.changeFee) || 0,
        reason: form.value.reason
      })
      showToast(`预订 ${target.no} 已改签，产生手续费 ${money(form.value.changeFee)} 元`)
    } else {
      await props.client.cancelTravelBooking(target.id, { reason: form.value.reason })
      showToast(`预订 ${target.no} 已取消`)
    }
    dialog.value.open = false
    await load()
    emit('changed', '')
  } catch (e) {
    dialog.value.error = e.message || '操作失败'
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
          <span>预订类型</span>
          <select v-model="filters.type" aria-label="按预订类型筛选">
            <option value="ALL">全部类型</option>
            <option v-for="item in TRAVEL_BOOKING_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>预订状态</span>
          <select v-model="filters.status" aria-label="按预订状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in TRAVEL_BOOKING_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          已预订 <b>{{ list.summary.booked || 0 }}</b> · 已改签 <b>{{ list.summary.changed || 0 }}</b> · 已取消 <b>{{ list.summary.cancelled || 0 }}</b> · 有效金额 <b>{{ money(list.summary.amount) }}</b>
        </div>
        <span class="fin-badge" :class="canWrite ? 'tone-ok' : 'tone-warn'">
          {{ canWrite ? '可改签 / 取消预订' : '只读（缺少 fin:travel:write）' }}
        </span>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">改签与取消已禁用：缺少 <code>fin:travel:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载预订记录…" />
      <StatusState v-else-if="list.error" state="error" title="预订记录加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="没有符合条件的预订"
        description="调整预订类型或状态后重新查询。"
      />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>预订单号</th>
              <th>类型 / 产品</th>
              <th>出差人 / 申请单</th>
              <th>行程日期</th>
              <th class="right">金额</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>
                <span class="fin-cell-main">{{ item.no }}</span>
                <span v-if="item.changedFrom" class="fin-cell-sub fin-muted">原：{{ item.changedFrom }}</span>
                <span v-else class="fin-cell-sub fin-muted">{{ item.supplier }}</span>
              </td>
              <td>
                <span class="fin-badge" :class="`tone-${travelBookingTypeMeta(item.type).tone}`">
                  {{ travelBookingTypeMeta(item.type).label }}
                </span>
                <span class="fin-cell-sub fin-muted">{{ item.title }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.traveler }}</span>
                <span class="fin-cell-sub fin-muted">{{ item.requestNo }}</span>
              </td>
              <td>
                <span class="fin-cell-main">{{ item.departDate }}</span>
                <span class="fin-cell-sub fin-muted">至 {{ item.returnDate }}</span>
              </td>
              <td class="right fin-num">
                {{ money(item.amount) }}
                <span v-if="item.changeFee" class="fin-cell-sub fin-muted">含手续费 {{ money(item.changeFee) }}</span>
              </td>
              <td>
                <StatusBadge :label="travelBookingStatusMeta(item.status).label" :tone="travelBookingStatusMeta(item.status).tone" />
                <span v-if="item.policy === 'OVER'" class="fin-cell-sub fin-danger-text">超标准</span>
              </td>
              <td class="right">
                <button
                  v-if="stateOf(item).change.visible"
                  class="fin-btn small"
                  type="button"
                  :disabled="!stateOf(item).change.allowed"
                  :title="stateOf(item).change.reason"
                  @click="openDialog(item, 'change')"
                >
                  改签
                </button>
                <button
                  v-if="stateOf(item).cancel.visible"
                  class="fin-btn small ghost"
                  type="button"
                  :disabled="!stateOf(item).cancel.allowed"
                  :title="stateOf(item).cancel.reason"
                  @click="openDialog(item, 'cancel')"
                >
                  取消
                </button>
                <span v-if="!stateOf(item).change.visible" class="fin-muted">—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <div v-if="dialog.open" class="fin-mask" role="presentation">
      <div class="fin-modal" role="dialog" aria-modal="true" :aria-label="dialog.mode === 'change' ? '改签预订' : '取消预订'">
        <div class="fin-modal-head">
          <div>
            <h3>{{ dialog.mode === 'change' ? '改签预订' : '取消预订' }}</h3>
            <p class="fin-modal-sub fin-muted">
              {{ dialog.target?.no }} · {{ dialog.target?.title }} · 当前金额 {{ money(dialog.target?.amount) }}
            </p>
          </div>
          <button class="fin-icon-btn" type="button" aria-label="关闭" @click="dialog.open = false">×</button>
        </div>
        <div class="fin-modal-body">
          <div v-if="dialog.mode === 'change'" class="fin-form-grid">
            <label class="fin-field">
              <span>新出发日期</span>
              <input v-model="form.departDate" type="date" />
            </label>
            <label class="fin-field">
              <span>新返回日期</span>
              <input v-model="form.returnDate" type="date" />
            </label>
            <label class="fin-field">
              <span>改签手续费（元）</span>
              <input v-model.number="form.changeFee" type="number" min="0" step="10" />
            </label>
            <label class="fin-field fin-field-wide">
              <span>改签原因</span>
              <input v-model="form.reason" type="text" placeholder="如：客户会议延期" />
            </label>
          </div>
          <div v-else class="fin-form-grid">
            <label class="fin-field fin-field-wide">
              <span>取消原因</span>
              <input v-model="form.reason" type="text" placeholder="如：行程取消，改为线上会议" />
            </label>
          </div>
          <p class="fin-muted">
            {{ dialog.mode === 'change'
              ? '改签将按供应商规则产生差价与手续费，并同步更新对账金额。'
              : '取消后按供应商规则退款，退款金额进入下期对账。' }}
          </p>
          <p v-if="dialog.error" class="fin-form-error">{{ dialog.error }}</p>
        </div>
        <div class="fin-modal-foot">
          <button class="fin-btn" type="button" @click="dialog.open = false">返回</button>
          <button class="fin-btn primary" type="button" :disabled="dialog.saving" @click="confirm">
            {{ dialog.saving ? '处理中…' : (dialog.mode === 'change' ? '确认改签' : '确认取消') }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
