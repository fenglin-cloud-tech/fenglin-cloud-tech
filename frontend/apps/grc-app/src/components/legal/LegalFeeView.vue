<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import RecordDialog from '../RecordDialog.vue'
import PermissionNote from '../PermissionNote.vue'
import { GRC_PERMISSIONS, LEGAL_FEE_STATUSES, LEGAL_FEE_TYPES } from '../../constants'
import { legalCreateState, missingPermissionNotes } from '../../permissions'
import { compactCurrency, currency, dateText, integer } from '../../format'

const props = defineProps({
  permissionSet: { type: Object, required: true }
})

const { client, showToast } = inject('grc')

const list = reactive({ items: [], summary: null, loading: true, error: '' })
const filters = reactive({ keyword: '', type: 'ALL', status: 'ALL' })
const creating = ref(false)

const createState = computed(() => legalCreateState({ permissionSet: props.permissionSet, label: '法律费用' }))
const writeNote = computed(() => missingPermissionNotes(props.permissionSet, [GRC_PERMISSIONS.LEGAL_WRITE]))

const filtered = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.type !== 'ALL' && item.type !== filters.type) return false
    if (filters.status !== 'ALL' && item.status !== filters.status) return false
    if (!keyword) return true
    return `${item.feeNo} ${item.caseNo} ${item.payee} ${item.applicant} ${item.invoiceNo}`
      .toLowerCase()
      .includes(keyword)
  })
})

const totals = computed(() => {
  const items = filtered.value
  const amount = items.reduce((sum, item) => sum + item.amount, 0)
  const paid = items.filter(item => item.status === 'PAID').reduce((sum, item) => sum + item.amount, 0)
  const pending = items
    .filter(item => ['PLANNED', 'APPROVED'].includes(item.status))
    .reduce((sum, item) => sum + item.amount, 0)
  return { amount, paid, pending }
})

const caseOptions = computed(() => [
  { value: '', label: '不关联具体案件' },
  ...list.items
    .map(item => item.caseNo)
    .filter((value, index, array) => value && array.indexOf(value) === index)
    .map(value => ({ value, label: value }))
])

async function load() {
  list.loading = true
  list.error = ''
  try {
    const data = await client.legalFees()
    list.items = data.items || []
    list.summary = data.summary || null
  } catch (e) {
    list.error = e.message || '法律费用加载失败'
  } finally {
    list.loading = false
  }
}

async function submitCreate(payload) {
  const fee = await client.createLegalFee({ ...payload, amount: Number(payload.amount) })
  creating.value = false
  showToast(`法律费用已登记：${fee.feeNo}`)
  await load()
}

function statusTone(status) {
  return LEGAL_FEE_STATUSES.find(item => item.value === status)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <PermissionNote :notes="writeNote" suffix="费用登记入口已禁用，费用台账仍可查看。" />

    <div class="grc-stat-grid three">
      <div class="grc-stat"><span class="grc-stat-label">费用合计</span><div class="grc-stat-value is-currency">{{ compactCurrency(totals.amount) }}</div><div class="grc-stat-foot"><span>当前筛选范围</span><span class="grc-muted">{{ integer(filtered.length) }} 笔</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">已支付</span><div class="grc-stat-value is-currency">{{ compactCurrency(totals.paid) }}</div><div class="grc-stat-foot"><span>已完成付款与核销</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">待审批 / 待支付</span><div class="grc-stat-value is-currency">{{ compactCurrency(totals.pending) }}</div><div class="grc-stat-foot"><span>需法务与财务会签</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="费用单号、案件、收款方或发票号" aria-label="法律费用关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">费用类型</span>
          <select v-model="filters.type" class="grc-select" aria-label="法律费用类型">
            <option value="ALL">全部类型</option>
            <option v-for="item in LEGAL_FEE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">支付状态</span>
          <select v-model="filters.status" class="grc-select" aria-label="法律费用状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in LEGAL_FEE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button
          class="grc-btn primary"
          type="button"
          :disabled="!createState.visible || !createState.allowed"
          :title="createState.reason"
          @click="creating = true"
        >
          登记法律费用
        </button>
        <span class="grc-toolbar-note">共 {{ integer(filtered.length) }} 笔</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在加载法律费用…" />
    <StatusState v-else-if="list.error" state="error" title="法律费用加载失败" :description="list.error" @retry="load" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有匹配的费用记录" description="调整类型、状态或关键词筛选后重试。" />
    <div v-else class="grc-table-wrap">
      <table class="grc-table is-wider" aria-label="法律费用台账">
        <thead>
          <tr>
            <th>费用单</th>
            <th style="width: 110px;">关联案件</th>
            <th style="width: 88px;">类型</th>
            <th>收款方</th>
            <th class="grc-cell-amount" style="width: 108px;">金额</th>
            <th style="width: 82px;">状态</th>
            <th style="width: 128px;">发票号</th>
            <th style="width: 96px;">发生日期</th>
            <th style="width: 82px;">申请人</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td class="grc-cell-no">{{ item.feeNo }}</td>
            <td>{{ item.caseNo || '—' }}</td>
            <td>{{ item.typeLabel }}</td>
            <td>{{ item.payee }}</td>
            <td class="grc-cell-amount grc-num">{{ currency(item.amount) }}</td>
            <td><StatusBadge :label="item.statusLabel" :tone="statusTone(item.status)" /></td>
            <td class="grc-cell-no">{{ item.invoiceNo || '—' }}</td>
            <td>{{ dateText(item.incurredDate) }}</td>
            <td>{{ item.applicant }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <RecordDialog
      v-if="creating"
      title="登记法律费用"
      description="费用登记后进入法务负责人审批，批准后由财务共享中心支付。"
      :fields="[
        { key: 'caseNo', label: '关联案件', type: 'select', options: caseOptions },
        { key: 'type', label: '费用类型', type: 'select', value: 'COUNSEL', options: LEGAL_FEE_TYPES.map(item => ({ value: item.value, label: item.label })) },
        { key: 'payee', label: '收款方', required: true, placeholder: '律所、法院、公证处等' },
        { key: 'amount', label: '金额（元）', type: 'number', required: true, min: 0 },
        { key: 'incurredDate', label: '发生日期', type: 'date' },
        { key: 'remark', label: '费用说明', type: 'textarea', placeholder: '说明费用阶段、计费依据与审批依据' }
      ]"
      submit-text="提交费用"
      :submit-handler="submitCreate"
      @close="creating = false"
      @submitted="creating = false"
    />
  </div>
</template>
