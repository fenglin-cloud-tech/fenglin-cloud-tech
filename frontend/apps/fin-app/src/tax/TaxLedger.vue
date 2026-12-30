<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { TAX_PAYMENT_TYPES, taxPaymentTypeLabel } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const emit = defineEmits(['open-voucher'])

const list = ref({ items: [], total: 0, summary: {}, loading: true, error: '' })
const filters = ref({ period: '', taxType: 'ALL' })
const periods = ref([])
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => list.value.items.length > 0)

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load() {
  list.value = { ...list.value, loading: true, error: '' }
  try {
    const data = await props.client.taxLedger(filters.value)
    list.value = {
      items: data?.items || [],
      total: data?.total || 0,
      summary: data?.summary || {},
      loading: false,
      error: ''
    }
  } catch (e) {
    list.value = { ...list.value, loading: false, error: e.message || '税务台账加载失败' }
  }
}

async function loadPeriods() {
  try {
    const data = await props.client.taxPeriods()
    periods.value = data?.items || []
  } catch {
    periods.value = []
  }
}

function openVoucher(item) {
  if (!item.voucherNo) {
    showToast('该台账记录尚未生成凭证')
    return
  }
  emit('open-voucher', item)
  showToast(`凭证 ${item.voucherNo} 已记账，可在「凭证」页签查看`)
}

onMounted(() => {
  load()
  loadPeriods()
})
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>所属期</span>
          <select v-model="filters.period" aria-label="按所属期筛选台账">
            <option value="">全部期间</option>
            <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || item.id }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>税种</span>
          <select v-model="filters.taxType" aria-label="按税种筛选台账">
            <option value="ALL">全部税种</option>
            <option v-for="item in TAX_PAYMENT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="load">查询</button>
          <button class="fin-btn" type="button" @click="filters = { period: '', taxType: 'ALL' }; load()">重置</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          共 <b>{{ list.total }}</b> 条 · 借方 <b>{{ money(list.summary.debit) }}</b> · 贷方 <b>{{ money(list.summary.credit) }}</b> · 期末余额 <b>{{ money(list.summary.balance) }}</b>
        </div>
        <span class="fin-badge tone-info">凭证入口</span>
      </div>
    </section>

    <section class="fin-card fin-list-card">
      <StatusState v-if="list.loading" state="loading" title="正在加载税务台账…" />
      <StatusState v-else-if="list.error" state="error" title="税务台账加载失败" :description="list.error" @retry="load" />
      <StatusState
        v-else-if="!hasItems"
        state="empty"
        title="没有符合条件的台账记录"
        description="调整筛选条件，或先在发票池与税款缴纳中生成涉税凭证。"
      />

      <div v-else class="fin-table-wrap">
        <table class="fin-table">
          <thead>
            <tr>
              <th>日期</th>
              <th>所属期</th>
              <th>税种</th>
              <th>摘要</th>
              <th class="right">借方</th>
              <th class="right">贷方</th>
              <th class="right">余额</th>
              <th>凭证</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in list.items" :key="item.id">
              <td>{{ item.date }}</td>
              <td>{{ item.period }}</td>
              <td>{{ taxPaymentTypeLabel(item.taxType) }}</td>
              <td>
                <span class="fin-cell-main">{{ item.summary }}</span>
                <span class="fin-cell-sub fin-muted">应交税费 · {{ taxPaymentTypeLabel(item.taxType) }}</span>
              </td>
              <td class="right fin-num">{{ item.debit ? money(item.debit) : '—' }}</td>
              <td class="right fin-num">{{ item.credit ? money(item.credit) : '—' }}</td>
              <td class="right fin-num">{{ money(item.balance) }}</td>
              <td>
                <button v-if="item.voucherNo" class="fin-link" type="button" @click="openVoucher(item)">{{ item.voucherNo }}</button>
                <span v-else class="fin-muted">—</span>
              </td>
              <td class="right">
                <button class="fin-btn small" type="button" :disabled="!item.voucherNo" @click="openVoucher(item)">查看凭证</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <p class="fin-perm-hint">
      税务台账与总账共用凭证数据；点击凭证号可跳转「凭证」页签查看对应记账凭证，凭证由后端按涉税业务自动生成。
    </p>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
