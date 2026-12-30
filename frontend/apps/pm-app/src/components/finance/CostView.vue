<script setup>
import { computed, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import { COST_TYPES, PM_PERMISSIONS } from '../../constants'
import { compactCurrency, currency, dateText } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  project: { type: Object, default: null },
  costs: { type: Array, default: () => [] },
  finance: { type: Object, default: null },
  meta: { type: Object, default: () => ({}) },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saving: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['retry', 'create'])

const dialog = reactive({ open: false, error: '' })
const form = reactive({
  type: 'EXPENSE',
  category: '',
  description: '',
  amount: 0,
  date: new Date().toISOString().slice(0, 10),
  status: 'CONFIRMED'
})

const totals = computed(() => {
  const byType = { LABOR: 0, EXPENSE: 0, PROCUREMENT: 0, OTHER: 0 }
  props.costs.forEach(item => {
    byType[item.type] = (byType[item.type] || 0) + Number(item.amount || 0)
  })
  return {
    ...byType,
    total: byType.LABOR + byType.EXPENSE + byType.PROCUREMENT + byType.OTHER,
    pending: props.costs.filter(item => item.status === 'PENDING')
      .reduce((total, item) => total + Number(item.amount || 0), 0)
  }
})

// 契约仅允许手工录入 EXPENSE/PURCHASE/OTHER，人工成本由工时审批自动归集
const manualTypes = computed(() => COST_TYPES.filter(item => item.value !== 'LABOR'))

const categories = computed(() => (form.type === 'PROCUREMENT'
  ? (props.meta.procurementCategories || [])
  : (props.meta.expenseCategories || [])))
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.COST_WRITE]))

function openForm() {
  form.type = 'EXPENSE'
  form.category = (props.meta.expenseCategories || [])[0] || ''
  form.description = ''
  form.amount = 0
  form.date = new Date().toISOString().slice(0, 10)
  form.status = 'CONFIRMED'
  dialog.error = ''
  dialog.open = true
}

function submitForm() {
  if (!(Number(form.amount) > 0)) {
    dialog.error = '成本金额必须大于 0'
    return
  }
  emit('create', { ...form, amount: Number(form.amount) })
  dialog.open = false
}
</script>

<template>
  <section>
    <div class="pm-stat-grid cols-5">
      <div class="pm-stat">
        <span class="pm-stat-label">成本合计</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.total) }}</strong>
        <div class="pm-stat-foot"><span>{{ costs.length }} 笔</span><span class="pm-muted">含税</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">人工成本</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.LABOR) }}</strong>
        <div class="pm-stat-foot"><span>工时分摊</span><span class="pm-muted">{{ finance ? `${Math.round((finance.costByType?.find(i => i.type === 'LABOR')?.ratio || 0) * 100)}%` : '—' }}</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">费用成本</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.EXPENSE) }}</strong>
        <div class="pm-stat-foot"><span>差旅 / 会议 / 培训</span><span class="pm-muted">报销归集</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">采购成本</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.PROCUREMENT) }}</strong>
        <div class="pm-stat-foot"><span>硬件 / 许可 / 云</span><span class="pm-muted">采购订单</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">待确认成本</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(totals.pending) }}</strong>
        <div class="pm-stat-foot"><span>待财务确认</span><span class="pm-warn-text">暂不计入损益</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="成本登记入口已按权限收起"
      description="当前角色可查看成本归集，以下操作已隐藏或禁用："
    />

    <div class="pm-toolbar">
      <span class="pm-muted" style="font-size: 11.5px;">
        成本来源：工时系统人工分摊、费用报销、采购订单；已确认成本计入项目损益。
      </span>
      <button v-if="canWrite" class="pm-btn copper small" type="button" @click="openForm">+ 登记成本</button>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载成本归集…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="成本归集加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!costs.length"
      state="empty"
      title="暂无成本记录"
      description="人工分摊、费用报销与采购订单确认后将自动归集到项目。"
    />
    <div v-else class="pm-table-wrap">
      <table class="pm-table">
        <thead>
          <tr>
            <th>编号 / 类别</th>
            <th>成本类型</th>
            <th>说明</th>
            <th>来源</th>
            <th>发生日期</th>
            <th>状态</th>
            <th class="is-right">金额</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in costs" :key="item.id">
            <td>
              <span class="pm-cell-main">{{ item.category }}</span>
              <span class="pm-cell-sub"><span class="pm-cell-no">{{ item.no }}</span></span>
            </td>
            <td><StatusBadge kind="cost" :value="item.type" /></td>
            <td class="pm-cell-sub" style="max-width: 260px;">{{ item.description || '—' }}</td>
            <td class="pm-cell-sub">{{ item.source }}</td>
            <td class="pm-cell-sub">{{ dateText(item.date) }}</td>
            <td><StatusBadge kind="costStatus" :value="item.status" /></td>
            <td class="is-right"><span class="pm-num">{{ currency(item.amount) }}</span></td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="dialog.open" class="pm-modal-mask" role="presentation" @click.self="dialog.open = false">
      <div class="pm-modal" role="dialog" aria-modal="true">
        <header class="pm-modal-head">
          <h2>登记项目成本</h2>
          <p class="pm-muted">{{ project?.name }}</p>
        </header>
        <div class="pm-modal-body">
          <div class="pm-form-grid">
            <label class="pm-field">
              <span class="pm-field-label">成本类型</span>
              <select v-model="form.type" class="pm-select" aria-label="成本类型">
                <option v-for="item in manualTypes" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">成本类别</span>
              <select v-model="form.category" class="pm-select" aria-label="成本类别">
                <option v-for="item in categories" :key="item" :value="item">{{ item }}</option>
                <option value="其他">其他</option>
              </select>
            </label>
            <label class="pm-field">
              <span class="pm-field-label">发生日期</span>
              <input v-model="form.date" class="pm-input" type="date" aria-label="成本日期" />
            </label>
            <label class="pm-field">
              <span class="pm-field-label">金额（元）</span>
              <input v-model.number="form.amount" class="pm-input" type="number" min="0" aria-label="成本金额" />
            </label>
            <label class="pm-field is-span-2">
              <span class="pm-field-label">说明</span>
              <textarea v-model="form.description" class="pm-textarea" rows="2" aria-label="成本说明"></textarea>
            </label>
          </div>
          <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
        </div>
        <footer class="pm-modal-foot">
          <button class="pm-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="pm-btn primary" type="button" :disabled="saving" @click="submitForm">
            {{ saving ? '保存中…' : '保存成本' }}
          </button>
        </footer>
      </div>
    </div>
  </section>
</template>
