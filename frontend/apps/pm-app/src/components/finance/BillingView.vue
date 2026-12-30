<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import { PM_PERMISSIONS } from '../../constants'
import { compactCurrency, currency, dateText, today } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  project: { type: Object, default: null },
  plans: { type: Array, default: () => [] },
  finance: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saving: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['retry', 'update', 'create'])

const showForm = ref(false)
const form = reactive({ name: '', amount: 0, plannedDate: today(), error: '' })

const totals = computed(() => {
  const sum = statuses => props.plans
    .filter(item => statuses.includes(item.status))
    .reduce((total, item) => total + Number(item.amount || 0), 0)
  return {
    planned: sum(['PLANNED']),
    invoiced: sum(['INVOICED', 'RECEIVED', 'OVERDUE']),
    received: sum(['RECEIVED']),
    overdue: sum(['OVERDUE'])
  }
})

const planTotal = computed(() => props.plans.reduce((total, item) => total + Number(item.amount || 0), 0))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.REVENUE_WRITE]))

function submitForm() {
  if (!form.name.trim()) {
    form.error = '请填写开票节点名称'
    return
  }
  if (!(Number(form.amount) > 0)) {
    form.error = '开票金额必须大于 0'
    return
  }
  emit('create', {
    name: form.name.trim(),
    amount: Number(form.amount),
    plannedDate: form.plannedDate
  })
  form.name = ''
  form.amount = 0
  form.error = ''
  showForm.value = false
}
</script>

<template>
  <section>
    <div class="pm-stat-grid cols-4">
      <div class="pm-stat">
        <span class="pm-stat-label">开票计划总额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(planTotal) }}</strong>
        <div class="pm-stat-foot"><span>{{ plans.length }} 个节点</span><span class="pm-muted">按合同分期</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已开票</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.invoiced) }}</strong>
        <div class="pm-stat-foot"><span>含已收款</span><span class="pm-ok-text">开票完成</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已收款</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.received) }}</strong>
        <div class="pm-stat-foot"><span>银行到账</span><span class="pm-muted">核销完成</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">逾期未收</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.overdue) }}</strong>
        <div class="pm-stat-foot"><span>{{ plans.filter(item => item.status === 'OVERDUE').length }} 笔</span><span class="pm-danger-text">需催收</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="开票与收款操作已按权限收起"
      description="当前角色可查看开票计划，以下操作已隐藏或禁用："
    />

    <div class="pm-toolbar">
      <span class="pm-muted" style="font-size: 11.5px;">按合同约定登记预付款与里程碑开票节点，开票后可在下方登记发票号。</span>
      <button v-if="canWrite" class="pm-btn copper small" type="button" @click="showForm = !showForm">
        {{ showForm ? '收起' : '+ 新增开票计划' }}
      </button>
    </div>

    <div v-if="showForm" class="pm-card">
      <div class="pm-inline-form">
        <input v-model="form.name" class="pm-input" placeholder="开票节点名称" aria-label="开票节点名称" />
        <input v-model.number="form.amount" class="pm-input" type="number" min="0" placeholder="开票金额" aria-label="开票金额" />
        <input v-model="form.plannedDate" class="pm-input" type="date" aria-label="计划开票日期" />
        <button class="pm-btn primary small" type="button" :disabled="saving" @click="submitForm">保存</button>
      </div>
      <p v-if="form.error" class="pm-error" style="padding: 0 16px 12px;">{{ form.error }}</p>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载开票计划…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="开票计划加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!plans.length"
      state="empty"
      title="暂无开票计划"
      description="按合同约定设置预付款与里程碑开票节点。"
    />
    <div v-else class="pm-card">
      <div class="pm-card-head">
        <h4>开票与回款计划</h4>
        <span class="pm-muted">{{ project?.customer || '' }} · 合同 {{ compactCurrency(finance?.contractAmount || project?.contractAmount) }}</span>
      </div>
      <div class="pm-table-wrap">
        <table class="pm-table">
          <thead>
            <tr>
              <th>节点</th>
              <th>关联里程碑</th>
              <th class="is-right">金额</th>
              <th>计划开票</th>
              <th>实际开票</th>
              <th>收款日期</th>
              <th>发票号</th>
              <th>状态</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in plans" :key="item.id">
              <td>
                <span class="pm-cell-main">{{ item.name }}</span>
                <span class="pm-cell-sub"><span class="pm-cell-no">{{ item.no }}</span></span>
              </td>
              <td class="pm-cell-sub">{{ item.milestoneName || '—' }}</td>
              <td class="is-right"><span class="pm-num">{{ currency(item.amount) }}</span></td>
              <td class="pm-cell-sub">{{ dateText(item.plannedDate) }}</td>
              <td class="pm-cell-sub">{{ item.invoicedDate ? dateText(item.invoicedDate) : '—' }}</td>
              <td class="pm-cell-sub">{{ item.receivedDate ? dateText(item.receivedDate) : '—' }}</td>
              <td class="pm-cell-sub">{{ item.invoiceNo || '—' }}</td>
              <td><StatusBadge kind="billing" :value="item.status" /></td>
              <td class="is-right">
                <div class="pm-actions">
                  <button
                    v-if="canWrite && item.status === 'PLANNED'"
                    class="pm-link-btn"
                    type="button"
                    :disabled="saving"
                    @click="emit('update', item, 'INVOICED')"
                  >开票</button>
                  <button
                    v-if="canWrite && ['INVOICED', 'OVERDUE'].includes(item.status)"
                    class="pm-link-btn"
                    type="button"
                    :disabled="saving"
                    @click="emit('update', item, 'RECEIVED')"
                  >确认收款</button>
                  <span v-if="!canWrite" class="pm-muted">只读</span>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </section>
</template>
