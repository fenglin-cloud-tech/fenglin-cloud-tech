<script setup>
import { computed, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import PermissionNote from '../PermissionNote.vue'
import { PM_PERMISSIONS, REVENUE_METHODS } from '../../constants'
import { compactCurrency, currency, dateText, percent, monthOf } from '../../format'
import { missingPermissionNotes } from '../../permissions'

const props = defineProps({
  project: { type: Object, default: null },
  revenues: { type: Array, default: () => [] },
  milestones: { type: Array, default: () => [] },
  finance: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  saving: { type: Boolean, default: false },
  permissionSet: { type: Object, required: true }
})

const emit = defineEmits(['retry', 'create'])

const dialog = reactive({ open: false, error: '' })
const form = reactive({
  method: 'MILESTONE',
  milestoneId: '',
  period: monthOf(),
  percent: 0,
  amount: 0,
  note: ''
})

const contractAmount = computed(() => Number(props.finance?.contractAmount || props.project?.contractAmount || 0))
const recognized = computed(() => Number(props.finance?.recognizedRevenue
  || props.revenues.filter(item => item.status === 'RECOGNIZED')
    .reduce((total, item) => total + Number(item.amount || 0), 0)))
const recognitionRate = computed(() => (contractAmount.value > 0 ? recognized.value / contractAmount.value : 0))
const methodTotals = computed(() => (props.finance?.revenueByMethod || []))
const preview = computed(() => {
  if (form.method === 'PERCENTAGE') {
    return Number(form.percent || 0) > 0
      ? contractAmount.value * (Number(form.percent) > 1 ? Number(form.percent) / 100 : Number(form.percent))
      : Number(form.amount || 0)
  }
  return Number(form.amount || 0)
})
const permissionNotes = computed(() => missingPermissionNotes(props.permissionSet, [PM_PERMISSIONS.REVENUE_WRITE]))

function openForm() {
  form.method = 'MILESTONE'
  form.milestoneId = props.milestones.find(item => item.status !== 'DONE')?.id || props.milestones[0]?.id || ''
  form.period = monthOf()
  form.percent = 0
  form.amount = 0
  form.note = ''
  dialog.error = ''
  dialog.open = true
}

function pickMilestone() {
  const milestone = props.milestones.find(item => item.id === form.milestoneId)
  if (milestone?.amount) {
    form.amount = Number(milestone.amount)
  }
}

function submitForm() {
  if (form.method === 'MILESTONE' && !form.milestoneId) {
    dialog.error = '请选择里程碑'
    return
  }
  if (form.method === 'PERCENTAGE' && !(Number(form.percent) > 0) && !(Number(form.amount) > 0)) {
    dialog.error = '请填写完工百分比或确认金额'
    return
  }
  emit('create', {
    method: form.method,
    milestoneId: form.method === 'MILESTONE' ? form.milestoneId : '',
    period: form.period,
    percent: Number(form.percent || 0),
    amount: Number(preview.value || 0),
    note: form.note
  })
  dialog.open = false
}
</script>

<template>
  <section>
    <div class="pm-stat-grid cols-4">
      <div class="pm-stat">
        <span class="pm-stat-label">合同金额</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(contractAmount) }}</strong>
        <div class="pm-stat-foot"><span>{{ project?.customer || '内部项目' }}</span><span class="pm-muted">含税</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">已确认收入</span>
        <strong class="pm-stat-value is-currency">{{ compactCurrency(recognized) }}</strong>
        <div class="pm-stat-foot"><span>{{ revenues.length }} 笔确认</span><span class="pm-ok-text">累计确认</span></div>
      </div>
      <div class="pm-stat">
        <span class="pm-stat-label">收入确认率</span>
        <strong class="pm-stat-value">{{ percent(recognitionRate, 1) }}</strong>
        <div class="pm-stat-foot"><span>已确认 / 合同额</span><span class="pm-muted">完工进度</span></div>
      </div>
      <div class="pm-stat is-accent">
        <span class="pm-stat-label">确认方式</span>
        <strong class="pm-stat-value" style="font-size: 14px;">
          {{ methodTotals.map(item => `${item.label} ${Math.round((item.ratio || 0) * 100)}%`).join(' · ') || '里程碑 / 完工百分比' }}
        </strong>
        <div class="pm-stat-foot"><span>按履约进度</span><span class="pm-muted">CAS 14</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="收入确认入口已按权限收起"
      description="当前角色可查看收入确认，以下操作已隐藏或禁用："
    />

    <div class="pm-toolbar">
      <span class="pm-muted" style="font-size: 11.5px;">
        里程碑确认按验收节点计入收入；完工百分比按期末履约进度补提，需与项目进度保持一致。
      </span>
      <button v-if="canWrite" class="pm-btn copper small" type="button" @click="openForm">+ 确认收入</button>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载收入确认…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="收入确认加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!revenues.length"
      state="empty"
      title="暂未确认收入"
      description="里程碑验收通过或期末完工进度确认后，在此登记收入。"
    />
    <div v-else class="pm-table-wrap">
      <table class="pm-table">
        <thead>
          <tr>
            <th>确认单号</th>
            <th>确认方式</th>
            <th>里程碑 / 期间</th>
            <th class="is-right">确认比例</th>
            <th class="is-right">确认金额</th>
            <th>确认日期</th>
            <th>状态</th>
            <th>说明</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in revenues" :key="item.id">
            <td><span class="pm-cell-no">{{ item.no }}</span></td>
            <td><StatusBadge kind="method" :value="item.method" /></td>
            <td>
              <span class="pm-cell-main">{{ item.milestoneName || item.period }}</span>
              <span class="pm-cell-sub">{{ item.method === 'MILESTONE' ? '里程碑验收' : '期末完工进度' }}</span>
            </td>
            <td class="is-right"><span class="pm-num">{{ percent(item.percent, 1) }}</span></td>
            <td class="is-right"><span class="pm-num">{{ currency(item.amount) }}</span></td>
            <td class="pm-cell-sub">{{ dateText(item.recognizedAt) }}</td>
            <td><StatusBadge kind="revenue" :value="item.status" /></td>
            <td class="pm-cell-sub" style="max-width: 260px;">{{ item.note || '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="dialog.open" class="pm-modal-mask" role="presentation" @click.self="dialog.open = false">
      <div class="pm-modal" role="dialog" aria-modal="true">
        <header class="pm-modal-head">
          <h2>确认项目收入</h2>
          <p class="pm-muted">{{ project?.name }} · 合同额 {{ currency(contractAmount) }}</p>
        </header>
        <div class="pm-modal-body">
          <div class="pm-form-grid">
            <label class="pm-field">
              <span class="pm-field-label">确认方式</span>
              <select v-model="form.method" class="pm-select" aria-label="确认方式">
                <option v-for="item in REVENUE_METHODS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label v-if="form.method === 'MILESTONE'" class="pm-field">
              <span class="pm-field-label">里程碑</span>
              <select v-model="form.milestoneId" class="pm-select" aria-label="确认里程碑" @change="pickMilestone">
                <option v-for="item in milestones" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label v-else class="pm-field">
              <span class="pm-field-label">会计期间</span>
              <input v-model="form.period" class="pm-input" type="month" aria-label="会计期间" />
            </label>
            <label v-if="form.method === 'MILESTONE'" class="pm-field">
              <span class="pm-field-label">确认金额（元）</span>
              <input v-model.number="form.amount" class="pm-input" type="number" min="0" aria-label="确认金额" />
            </label>
            <label v-else class="pm-field">
              <span class="pm-field-label">完工百分比（%）</span>
              <input v-model.number="form.percent" class="pm-input" type="number" min="0" max="100" aria-label="完工百分比" />
            </label>
            <label class="pm-field">
              <span class="pm-field-label">人民币确认金额</span>
              <input :value="currency(preview)" class="pm-input" disabled aria-label="确认金额预览" />
            </label>
            <label class="pm-field is-span-2">
              <span class="pm-field-label">确认说明</span>
              <textarea v-model="form.note" class="pm-textarea" rows="2" aria-label="确认说明"></textarea>
            </label>
          </div>
          <p v-if="dialog.error" class="pm-error">{{ dialog.error }}</p>
        </div>
        <footer class="pm-modal-foot">
          <button class="pm-btn" type="button" @click="dialog.open = false">取消</button>
          <button class="pm-btn primary" type="button" :disabled="saving" @click="submitForm">
            {{ saving ? '确认中…' : '确认收入' }}
          </button>
        </footer>
      </div>
    </div>
  </section>
</template>
