<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import SupplierForm from './SupplierForm.vue'
import { AP_SUPPLIER_CATEGORIES, AP_SUPPLIER_STATUSES, apSupplierCategoryLabel, apSupplierStatusMeta } from './constants'
import { money } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const list = reactive({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = reactive({ keyword: '', category: 'ALL', status: 'ALL' })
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
    const data = await props.client.apSuppliers({ ...filters })
    list.items = data?.items || []
    list.total = data?.total || 0
    list.summary = data?.summary || {}
  } catch (e) {
    list.error = e.message || '供应商主数据加载失败'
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
  filters.category = 'ALL'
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

function openEdit(supplier) {
  if (!props.canWrite || supplier.status === 'FROZEN') {
    return
  }
  editing.value = supplier
  formError.value = ''
  formOpen.value = true
}

async function saveSupplier(payload) {
  saving.value = true
  formError.value = ''
  try {
    const saved = editing.value?.id
      ? await props.client.updateApSupplier(editing.value.id, payload)
      : await props.client.createApSupplier(payload)
    formOpen.value = false
    showToast(editing.value?.id ? '供应商信息已更新' : `供应商「${saved?.name || payload.name}」已创建`)
    await load()
    emit('changed')
    return saved
  } catch (e) {
    formError.value = e.message || '供应商保存失败'
    throw e
  } finally {
    saving.value = false
  }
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
          <input v-model="filters.keyword" type="search" placeholder="供应商名称 / 编码 / 联系人" aria-label="搜索供应商" @keyup.enter="search" />
        </label>
        <label class="fin-field">
          <span>供应商类别</span>
          <select v-model="filters.category" aria-label="按供应商类别筛选">
            <option value="ALL">全部类别</option>
            <option v-for="item in AP_SUPPLIER_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>合作状态</span>
          <select v-model="filters.status" aria-label="按合作状态筛选">
            <option value="ALL">全部状态</option>
            <option v-for="item in AP_SUPPLIER_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="search">查询</button>
          <button class="fin-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          共 <b>{{ list.total }}</b> 家供应商 · 应付合计 <b>{{ money(list.summary.payable) }}</b> · 预付余额 <b>{{ money(list.summary.prepaid) }}</b> · 冻结 <b>{{ list.summary.frozen || 0 }}</b> 家
        </div>
        <button
          class="fin-btn primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少 fin:ap:write 权限'"
          @click="openCreate"
        >
          新建供应商
        </button>
      </div>
      <p v-if="!canWrite" class="fin-perm-hint">新建与编辑供应商已禁用：缺少 <code>fin:ap:write</code> 权限。</p>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载供应商主数据…" />
      <StatusState v-else-if="list.error" state="error" title="供应商主数据加载失败" :description="list.error" @retry="load" />
      <StatusState v-else-if="!hasItems" state="empty" title="暂无供应商" description="调整筛选条件，或新建供应商后开始录入采购发票。">
        <template #action>
          <button class="fin-btn" type="button" :disabled="!canWrite" @click="openCreate">新建供应商</button>
        </template>
      </StatusState>

      <template v-else>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>供应商</th>
                <th>类别</th>
                <th>联系人</th>
                <th class="right">应付余额</th>
                <th class="right">其中逾期</th>
                <th class="right">预付余额</th>
                <th>账期</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in list.items" :key="item.id">
                <td>
                  <span class="fin-cell-main">{{ item.name }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.code }}</span>
                </td>
                <td>{{ apSupplierCategoryLabel(item.category) }}</td>
                <td>
                  <span class="fin-cell-main">{{ item.contact || '—' }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.phone }}</span>
                </td>
                <td class="right fin-num">{{ money(item.payableBalance) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': item.overdueAmount > 0 }">{{ money(item.overdueAmount) }}</td>
                <td class="right fin-num">{{ money(item.prepaidBalance) }}</td>
                <td>{{ item.paymentTerms }} 天</td>
                <td><StatusBadge :label="apSupplierStatusMeta(item.status).label" :tone="apSupplierStatusMeta(item.status).tone" /></td>
                <td class="right">
                  <button
                    class="fin-btn small"
                    type="button"
                    :disabled="!canWrite || item.status === 'FROZEN'"
                    :title="item.status === 'FROZEN' ? '供应商已冻结，不可编辑' : (canWrite ? '' : '缺少 fin:ap:write 权限')"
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

    <SupplierForm
      v-if="formOpen"
      :supplier="editing"
      :saving="saving"
      :error="formError"
      :submit-handler="saveSupplier"
      @close="formOpen = false"
      @saved="() => {}"
    />

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
