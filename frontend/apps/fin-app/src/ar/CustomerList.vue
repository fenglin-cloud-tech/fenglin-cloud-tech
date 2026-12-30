<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import CustomerForm from './CustomerForm.vue'
import { AR_CUSTOMER_LEVELS, AR_CUSTOMER_STATUSES, arCustomerLevelMeta, arCustomerStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = reactive({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = reactive({ keyword: '', level: 'ALL', status: 'ALL' })
const formOpen = ref(false)
const editing = ref(null)
const saving = ref(false)
const formError = ref('')
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.items.length > 0)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  list.loading = true
  list.error = ''
  try {
    const data = await props.client.arCustomers({ ...filters })
    list.items = data?.items || []
    list.total = data?.total || 0
    list.summary = data?.summary || {}
  } catch (e) {
    list.error = e.message || '客户主数据加载失败'
  } finally {
    list.loading = false
  }
}

function search() {
  filters.keyword = filters.keyword.trim()
  load()
}

function reset() {
  filters.keyword = ''
  filters.level = 'ALL'
  filters.status = 'ALL'
  load()
}

function openCreate() {
  if (!props.canWrite) {
    return
  }
  editing.value = null
  formError.value = ''
  formOpen.value = true
}

function openEdit(customer) {
  if (!props.canWrite || customer.status === 'FROZEN') {
    return
  }
  editing.value = customer
  formError.value = ''
  formOpen.value = true
}

async function saveCustomer(payload) {
  saving.value = true
  formError.value = ''
  try {
    const saved = editing.value?.id
      ? await props.client.updateArCustomer(editing.value.id, payload)
      : await props.client.createArCustomer(payload)
    formOpen.value = false
    showToast(editing.value?.id ? '客户信息已更新' : `客户「${saved?.name || payload.name}」已创建`)
    await load()
    emit('changed')
    return saved
  } catch (e) {
    formError.value = e.message || '客户保存失败'
    throw e
  } finally {
    saving.value = false
  }
}

function creditTone(customer) {
  if (customer.creditStatus === 'EXCEEDED') {
    return 'danger'
  }
  return customer.creditStatus === 'WARNING' ? 'warn' : 'ok'
}

function creditLabel(customer) {
  if (customer.creditStatus === 'EXCEEDED') {
    return '已超额'
  }
  return customer.creditStatus === 'WARNING' ? '接近额度' : '正常'
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid">
        <label class="fin-field">
          <span>关键词</span>
          <input v-model="filters.keyword" type="search" placeholder="客户名称 / 编码 / 联系人" aria-label="搜索客户" @keyup.enter="search" />
        </label>
        <label class="fin-field">
          <span>客户等级</span>
          <select v-model="filters.level" aria-label="按客户等级筛选">
            <option value="ALL">全部等级</option>
            <option v-for="item in AR_CUSTOMER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>合作状态</span>
          <select v-model="filters.status" aria-label="按合作状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in AR_CUSTOMER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          共 <b>{{ list.total }}</b> 家客户 · 超额 {{ list.summary.exceeded || 0 }} 家 · 预警 {{ list.summary.warning || 0 }} 家 · 冻结 {{ list.summary.frozen || 0 }} 家
        </div>
        <div class="fin-actions">
          <button
            class="fin-btn primary"
            type="button"
            :disabled="!canWrite"
            :title="canWrite ? '' : '缺少 fin:ar:write 权限'"
            @click="openCreate"
          >
            新建客户
          </button>
        </div>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">新建与编辑客户已禁用：缺少 <code>fin:ar:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载客户主数据…" />
      <StatusState v-else-if="list.error" state="error" title="客户主数据加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="暂无客户"
        description="调整筛选条件，或新建客户后开始开票与收款。"
      >
        <template #action>
          <button class="fin-btn" type="button" :disabled="!canWrite" @click="openCreate">新建客户</button>
        </template>
      </StatusState>

      <template v-else>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>客户</th>
                <th>等级</th>
                <th>联系人</th>
                <th class="right">信用额度</th>
                <th class="right">已用额度</th>
                <th>额度占用</th>
                <th class="right">逾期金额</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list.items" :key="item.id">
                <td>
                  <span class="fin-cell-main">{{ item.name }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.code }} · {{ item.industry }}</span>
                </td>
                <td><StatusBadge :label="arCustomerLevelMeta(item.level).label" :tone="arCustomerLevelMeta(item.level).tone" outline /></td>
                <td>
                  <span class="fin-cell-main">{{ item.contact || '—' }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.phone }}</span>
                </td>
                <td class="right fin-num">{{ money(item.creditLimit) }}</td>
                <td class="right fin-num">{{ money(item.usedCredit) }}</td>
                <td>
                  <div class="fin-bar-track">
                    <span class="fin-bar-fill" :class="`tone-${creditTone(item)}`" :style="{ width: `${Math.min(100, item.creditRatio)}%` }"></span>
                  </div>
                  <div class="fin-aging-meta fin-muted">
                    <span>{{ item.creditRatio }}%</span>
                    <span>{{ creditLabel(item) }}</span>
                  </div>
                </td>
                <td class="right fin-num" :class="{ 'fin-danger-text': item.overdueAmount > 0 }">{{ money(item.overdueAmount) }}</td>
                <td><StatusBadge :label="arCustomerStatusMeta(item.status).label" :tone="arCustomerStatusMeta(item.status).tone" /></td>
                <td class="right">
                  <button
                    class="fin-btn small"
                    type="button"
                    :disabled="!canWrite || item.status === 'FROZEN'"
                    :title="item.status === 'FROZEN' ? '客户已冻结，不可编辑' : (canWrite ? '' : '缺少 fin:ar:write 权限')"
                    @click="openEdit(item)"
                  >
                    编辑
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </section>

    <CustomerForm
      v-if="formOpen"
      :customer="editing"
      :saving="saving"
      :error="formError"
      :submit-handler="saveCustomer"
      @close="formOpen = false"
      @saved="() => {}"
    />

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
