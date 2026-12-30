<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import ReceiptForm from './ReceiptForm.vue'
import WriteOffDialog from './WriteOffDialog.vue'
import { arReceiptActionState } from './actions'
import { AR_RECEIPT_STATUSES, arReceiptMethodLabel, arReceiptStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canReceipt: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = reactive({ items: [], total: 0, page: 1, size: 10, summary: {}, loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL' })
const customers = ref([])
const formOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const writeOffTarget = ref(null)
const writeOffInvoices = ref([])
const writeOffSaving = ref(false)
const writeOffError = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.items.length > 0)

function can(permission) {
  return permission === 'fin:ar:receipt' ? props.canReceipt : false
}

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load(page = list.page) {
  list.loading = true
  list.error = ''
  try {
    const data = await props.client.arReceipts({ ...filters, page, size: list.size })
    list.items = data?.items || []
    list.total = data?.total || 0
    list.page = data?.page || page
    list.summary = data?.summary || {}
  } catch (e) {
    list.error = e.message || '收款单加载失败'
  } finally {
    list.loading = false
  }
}

async function loadCustomers() {
  try {
    const data = await props.client.arCustomers({ size: 200 })
    customers.value = data?.items || []
  } catch {
    customers.value = []
  }
}

function search() {
  filters.keyword = filters.keyword.trim()
  load(1)
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  load(1)
}

async function saveReceipt(payload) {
  saving.value = true
  formError.value = ''
  try {
    const saved = await props.client.createArReceipt(payload)
    formOpen.value = false
    showToast(`收款单 ${saved?.no || ''} 已登记`)
    await load(1)
    emit('changed')
    return saved
  } catch (e) {
    formError.value = e.message || '收款单保存失败'
    throw e
  } finally {
    saving.value = false
  }
}

async function openWriteOff(receipt) {
  const state = arReceiptActionState(receipt, { can }).writeOff
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  writeOffTarget.value = receipt
  writeOffError.value = ''
  writeOffInvoices.value = []
  try {
    const data = await props.client.arInvoices({ customerId: receipt.customerId, status: 'ALL', size: 100 })
    writeOffInvoices.value = data?.items || []
  } catch {
    writeOffInvoices.value = []
  }
}

async function submitWriteOff(payload) {
  writeOffSaving.value = true
  writeOffError.value = ''
  try {
    const saved = await props.client.writeOffArReceipt(writeOffTarget.value.id, payload)
    writeOffTarget.value = null
    showToast(`收款单 ${saved?.no || ''} 核销成功`)
    await load(list.page)
    emit('changed')
    return saved
  } catch (e) {
    writeOffError.value = e.message || '核销失败'
    throw e
  } finally {
    writeOffSaving.value = false
  }
}

onMounted(() => {
  load(1)
  loadCustomers()
})

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="收款单号 / 客户 / 备注" aria-label="搜索收款单" @keyup.enter="search" />
        </label>
        <label class="fin-field">
          <span>核销状态</span>
          <select v-model="filters.status" aria-label="按核销状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in AR_RECEIPT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          共 <b>{{ list.total }}</b> 张 · 收款合计 <b>{{ money(list.summary.amount) }}</b> · 待核销 <b>{{ money(list.summary.unallocated) }}</b>
        </div>
        <button
          class="fin-btn primary"
          type="button"
          :disabled="!canReceipt"
          :title="canReceipt ? '' : '缺少 fin:ar:receipt 权限'"
          @click="formOpen = true"
        >
          登记收款单
        </button>
      </div>
      <p v-if="!canReceipt" class="fin-perm-hint">登记收款单与核销已禁用：缺少 <code>fin:ar:receipt</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载收款单…" />
      <StatusState v-else-if="list.error" state="error" title="收款单加载失败" :description="list.error" @retry="load(list.page)" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="暂无收款单"
        description="登记收款单后可核销销售发票，发票未收金额将实时更新。"
      >
        <template #action>
          <button class="fin-btn" type="button" :disabled="!canReceipt" @click="formOpen = true">登记收款单</button>
        </template>
      </StatusState>

      <template v-else>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>收款单号</th>
                <th>客户</th>
                <th>收款日期</th>
                <th>方式</th>
                <th class="right">收款金额</th>
                <th class="right">已核销</th>
                <th class="right">待核销</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list.items" :key="item.id">
                <td>
                  <span class="fin-cell-main">{{ item.no }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.memo }}</span>
                </td>
                <td>{{ item.customerName }}</td>
                <td>{{ item.date }}</td>
                <td>{{ arReceiptMethodLabel(item.method) }}</td>
                <td class="right fin-num">{{ money(item.amount) }}</td>
                <td class="right fin-num">{{ money(item.allocatedAmount) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': item.remaining > 0 }">{{ money(item.remaining) }}</td>
                <td><StatusBadge :label="arReceiptStatusMeta(item.status).label" :tone="arReceiptStatusMeta(item.status).tone" /></td>
                <td class="right">
                  <button
                    v-if="arReceiptActionState(item, { can }).writeOff.visible"
                    class="fin-btn small"
                    type="button"
                    :disabled="!arReceiptActionState(item, { can }).writeOff.allowed"
                    :title="arReceiptActionState(item, { can }).writeOff.reason"
                    @click="openWriteOff(item)"
                  >
                    核销
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="fin-pagination">
          <span class="fin-muted">第 {{ list.page }} 页 · 共 {{ list.total }} 条</span>
          <div class="fin-page-buttons">
            <button class="fin-btn small" type="button" :disabled="list.page <= 1" @click="load(list.page - 1)">上一页</button>
            <button class="fin-btn small" type="button" :disabled="list.page * list.size >= list.total" @click="load(list.page + 1)">下一页</button>
          </div>
        </div>
      </template>
    </section>

    <ReceiptForm
      v-if="formOpen"
      :client="client"
      :customers="customers"
      :saving="saving"
      :error="formError"
      :submit-handler="saveReceipt"
      @close="formOpen = false"
      @saved="() => {}"
    />

    <WriteOffDialog
      v-if="writeOffTarget"
      :receipt="writeOffTarget"
      :invoices="writeOffInvoices"
      :saving="writeOffSaving"
      :error="writeOffError"
      :submit-handler="submitWriteOff"
      @close="writeOffTarget = null"
      @saved="() => {}"
    />

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
