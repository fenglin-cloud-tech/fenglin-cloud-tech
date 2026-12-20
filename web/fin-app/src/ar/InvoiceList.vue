<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import InvoiceForm from './InvoiceForm.vue'
import InvoiceDetail from './InvoiceDetail.vue'
import { arInvoiceActionState } from './actions'
import { AR_INVOICE_STATUSES, arInvoiceStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canIssue: { type: Boolean, default: false },
  canReceipt: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = reactive({ items: [], total: 0, page: 1, size: 10, summary: {}, loading: true, error: '' })
const filters = reactive({ keyword: '', status: 'ALL' })
const customers = ref([])
const formOpen = ref(false)
const saving = ref(false)
const formError = ref('')
const selectedId = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.items.length > 0)

function can(permission) {
  if (permission === 'fin:ar:issue') return props.canIssue
  if (permission === 'fin:ar:receipt') return props.canReceipt
  return props.canWrite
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
    const data = await props.client.arInvoices({ ...filters, page, size: list.size })
    list.items = data?.items || []
    list.total = data?.total || 0
    list.page = data?.page || page
    list.summary = data?.summary || {}
  } catch (e) {
    list.error = e.message || '销售发票加载失败'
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

async function saveInvoice(payload) {
  saving.value = true
  formError.value = ''
  try {
    const saved = await props.client.createArInvoice(payload)
    formOpen.value = false
    showToast(`销售发票 ${saved?.no || ''} 已保存为草稿`)
    await load(1)
    emit('changed')
    return saved
  } catch (e) {
    formError.value = e.message || '销售发票保存失败'
    throw e
  } finally {
    saving.value = false
  }
}

async function issue(item) {
  const state = arInvoiceActionState(item, { can }).issue
  if (!state.allowed) {
    showToast(state.reason)
    return
  }
  try {
    await props.client.issueArInvoice(item.id)
    showToast(`发票 ${item.no} 已确认开票`)
    await load(list.page)
    emit('changed')
  } catch (e) {
    showToast(e.message || '开票失败')
  }
}

function openDetail(id) {
  selectedId.value = id
}

function backToList() {
  selectedId.value = ''
  load(list.page)
}

function onDetailChanged(message) {
  if (message) {
    showToast(message)
  }
  load(list.page)
  emit('changed')
}

onMounted(() => {
  load(1)
  loadCustomers()
})

onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <template v-if="selectedId">
      <InvoiceDetail
        :client="client"
        :invoice-id="selectedId"
        :can-write="canWrite"
        :can-issue="canIssue"
        :can-receipt="canReceipt"
        @back="backToList"
        @changed="onDetailChanged"
      />
    </template>

    <template v-else>
      <section class="fin-card fin-toolbar">
        <div class="fin-filter-grid fin-voucher-filter">
          <label class="fin-field">
            <span>关键词</span>
            <input v-model="filters.keyword" type="search" placeholder="发票号 / 客户 / 摘要" aria-label="搜索销售发票" @keyup.enter="search" />
          </label>
          <label class="fin-field">
            <span>发票状态</span>
            <select v-model="filters.status" aria-label="按发票状态筛选">
              <option value="ALL">全部状态</option>
              <option v-for="item in AR_INVOICE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <div class="fin-filter-actions">
            <button class="fin-btn primary" type="button" @click="search">查询</button>
            <button class="fin-btn" type="button" @click="reset">重置</button>
          </div>
        </div>
        <div class="fin-toolbar-foot">
          <div class="fin-toolbar-note fin-muted">
            共 <b>{{ list.total }}</b> 张 · 含税合计 <b>{{ money(list.summary.amount) }}</b> · 未收 <b>{{ money(list.summary.outstanding) }}</b> · 逾期 <b class="fin-danger-text">{{ money(list.summary.overdue) }}</b>
          </div>
          <button
            class="fin-btn primary"
            type="button"
            :disabled="!canWrite"
            :title="canWrite ? '' : '缺少 fin:ar:write 权限'"
            @click="formOpen = true"
          >
            新建销售发票
          </button>
        </div>
        <p v-if="!canWrite" class="fin-perm-hint">新建销售发票已禁用：缺少 <code>fin:ar:write</code> 权限。</p>
      </section>

      <section class="fin-card fin-list-card">
        <StatusState v-if="list.loading" state="loading" title="正在加载销售发票…" />
        <StatusState v-else-if="list.error" state="error" title="销售发票加载失败" :description="list.error" @retry="load(list.page)" />
        <StatusState
          v-else-if="!hasItems"
          state="empty"
          title="没有符合条件的销售发票"
          description="调整筛选条件，或新建一张销售发票。"
        >
          <template #action>
            <button class="fin-btn" type="button" :disabled="!canWrite" @click="formOpen = true">新建销售发票</button>
          </template>
        </StatusState>

        <template v-else>
          <div class="fin-table-wrap">
            <table class="fin-table">
              <thead>
                <tr>
                  <th>发票号</th>
                  <th>客户</th>
                  <th>开票 / 到期</th>
                  <th class="right">含税金额</th>
                  <th class="right">已收款</th>
                  <th class="right">未收</th>
                  <th>状态</th>
                  <th class="right">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in list.items" :key="item.id">
                  <td>
                    <button class="fin-link" type="button" @click="openDetail(item.id)">{{ item.no }}</button>
                    <span class="fin-cell-sub fin-muted">{{ item.owner }}</span>
                  </td>
                  <td>
                    <span class="fin-cell-main">{{ item.customerName }}</span>
                    <span class="fin-cell-sub fin-muted">{{ item.customerCode }}</span>
                  </td>
                  <td>
                    <span class="fin-cell-main">{{ item.issueDate }}</span>
                    <span class="fin-cell-sub fin-muted" :class="{ 'fin-danger-text': item.overdue }">
                      {{ item.dueDate }}{{ item.overdue ? ` · 逾期 ${item.overdueDays} 天` : '' }}
                    </span>
                  </td>
                  <td class="right fin-num">{{ money(item.amount) }}</td>
                  <td class="right fin-num">{{ money(item.paidAmount) }}</td>
                  <td class="right fin-num" :class="{ 'fin-danger-text': item.outstanding > 0 && item.overdue }">{{ money(item.outstanding) }}</td>
                  <td>
                    <StatusBadge :label="arInvoiceStatusMeta(item.status).label" :tone="arInvoiceStatusMeta(item.status).tone" />
                  </td>
                  <td class="right">
                    <div class="fin-row-actions">
                      <button class="fin-btn small" type="button" @click="openDetail(item.id)">查看</button>
                      <button
                        v-if="arInvoiceActionState(item, { can }).issue.visible"
                        class="fin-btn small"
                        type="button"
                        :disabled="!arInvoiceActionState(item, { can }).issue.allowed"
                        :title="arInvoiceActionState(item, { can }).issue.reason"
                        @click="issue(item)"
                      >
                        开票
                      </button>
                    </div>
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
    </template>

    <InvoiceForm
      v-if="formOpen"
      :customers="customers"
      :saving="saving"
      :error="formError"
      :submit-handler="saveInvoice"
      @close="formOpen = false"
      @saved="() => {}"
    />

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
