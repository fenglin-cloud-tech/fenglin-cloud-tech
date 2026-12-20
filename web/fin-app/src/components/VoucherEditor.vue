<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import { AUXILIARY_LABELS, VOUCHER_TYPES } from '../constants'
import { fileSizeText, money } from '../format'

const props = defineProps({
  mode: { type: String, default: 'create' },
  voucher: { type: Object, default: null },
  accounts: { type: Array, default: () => [] },
  periods: { type: Array, default: () => [] },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' },
  defaultPeriod: { type: String, default: '' }
})

const emit = defineEmits(['close', 'save'])

const openPeriods = computed(() => props.periods.filter(item => item.status !== 'CLOSED'))

const initialPeriod = () => {
  if (props.voucher?.period) {
    return props.voucher.period
  }
  return props.defaultPeriod || openPeriods.value[0]?.id || props.periods[0]?.id || ''
}

const form = reactive({
  period: initialPeriod(),
  date: props.voucher?.date || new Date().toISOString().slice(0, 10),
  type: props.voucher?.type || '记',
  summary: props.voucher?.summary || ''
})

const attachments = ref([...(props.voucher?.attachments || [])])
const localError = ref('')
let lineSeq = 0

function newLine(source = {}) {
  lineSeq += 1
  return {
    key: `line_${lineSeq}`,
    summary: source.summary || '',
    accountId: source.accountId || '',
    debit: source.debit ? String(source.debit) : '',
    credit: source.credit ? String(source.credit) : '',
    auxiliary: source.auxiliary || {}
  }
}

const lines = ref(
  props.voucher?.lines?.length
    ? props.voucher.lines.map(line => newLine(line))
    : [newLine(), newLine()]
)

const accountMap = computed(() => new Map(props.accounts.map(item => [item.id, item])))

function accountOf(line) {
  return accountMap.value.get(line.accountId)
}

const totalDebit = computed(() =>
  lines.value.reduce((sum, line) => sum + (Number(line.debit) || 0), 0)
)

const totalCredit = computed(() =>
  lines.value.reduce((sum, line) => sum + (Number(line.credit) || 0), 0)
)

const difference = computed(() => Math.round((totalDebit.value - totalCredit.value) * 100) / 100)
const balanced = computed(() => difference.value === 0 && totalDebit.value > 0)

function addLine() {
  lines.value = [...lines.value, newLine()]
}

function removeLine(index) {
  if (lines.value.length <= 2) {
    localError.value = '凭证至少保留两条分录'
    return
  }
  lines.value = lines.value.filter((_, i) => i !== index)
}

function addAttachment() {
  attachments.value = [
    ...attachments.value,
    { name: `附件占位-${attachments.value.length + 1}.pdf`, size: 128000 + attachments.value.length * 2048 }
  ]
}

function removeAttachment(index) {
  attachments.value = attachments.value.filter((_, i) => i !== index)
}

function accountAuxiliaryText(line) {
  const account = accountOf(line)
  if (!account || !(account.auxiliary || []).length) {
    return ''
  }
  return `需辅助：${account.auxiliary.map(item => AUXILIARY_LABELS[item] || item).join('/')}`
}

function validate() {
  if (!form.period) {
    return '请选择会计期间'
  }
  const period = props.periods.find(item => item.id === form.period)
  if (period?.status === 'CLOSED') {
    return '所属期间已关账，无法录入凭证'
  }
  if (!form.date) {
    return '请选择凭证日期'
  }
  if (lines.value.length < 2) {
    return '凭证至少需要两条分录'
  }
  for (let index = 0; index < lines.value.length; index += 1) {
    const line = lines.value[index]
    if (!line.accountId) {
      return `第 ${index + 1} 行请选择会计科目`
    }
    const debit = Number(line.debit) || 0
    const credit = Number(line.credit) || 0
    if (debit < 0 || credit < 0) {
      return `第 ${index + 1} 行金额不能为负数`
    }
    if (debit > 0 && credit > 0) {
      return `第 ${index + 1} 行不能同时填写借方与贷方金额`
    }
    if (debit === 0 && credit === 0) {
      return `第 ${index + 1} 行请填写借方或贷方金额`
    }
  }
  if (difference.value !== 0) {
    return `借贷不平衡，差额 ${money(Math.abs(difference.value))}`
  }
  if (totalDebit.value <= 0) {
    return '凭证金额必须大于零'
  }
  return ''
}

function submit(submitAfterSave = false) {
  localError.value = ''
  const message = validate()
  if (message) {
    localError.value = message
    return
  }
  const payload = {
    id: props.voucher?.id,
    period: form.period,
    date: form.date,
    type: form.type,
    summary: form.summary.trim() || '手工凭证',
    attachments: attachments.value,
    lines: lines.value.map(line => {
      const account = accountOf(line)
      return {
        accountId: line.accountId,
        accountCode: account?.code || '',
        accountName: account?.name || '',
        summary: line.summary.trim(),
        debit: Number(line.debit) || 0,
        credit: Number(line.credit) || 0,
        auxiliary: line.auxiliary || {}
      }
    })
  }
  emit('save', { payload, submit: submitAfterSave })
}
</script>

<template>
  <div class="fin-mask" @click.self="emit('close')">
    <div class="fin-modal fin-modal-wide" role="dialog" aria-modal="true" aria-label="手工凭证编辑器">
      <div class="fin-modal-head">
        <div>
          <h3>{{ mode === 'edit' ? '编辑凭证' : '手工凭证' }}</h3>
          <p class="fin-muted fin-modal-sub">
            借贷分录需自行平衡；提交后进入审核队列，审核与记账由其他有权限人员完成。
          </p>
        </div>
        <button class="fin-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>

      <div class="fin-modal-body">
        <div class="fin-form-grid fin-editor-meta">
          <label class="fin-field">
            <span>会计期间</span>
            <select v-model="form.period" aria-label="凭证期间">
              <option v-for="item in periods" :key="item.id" :value="item.id" :disabled="item.status === 'CLOSED'">
                {{ item.name || item.id }}{{ item.status === 'CLOSED' ? '（已关账）' : '' }}
              </option>
            </select>
          </label>
          <label class="fin-field">
            <span>凭证日期</span>
            <input v-model="form.date" type="date" aria-label="凭证日期" />
          </label>
          <label class="fin-field">
            <span>凭证字</span>
            <select v-model="form.type" aria-label="凭证类型">
              <option v-for="item in VOUCHER_TYPES" :key="item" :value="item">{{ item }}</option>
            </select>
          </label>
          <label class="fin-field">
            <span>凭证摘要</span>
            <input v-model="form.summary" type="text" aria-label="凭证摘要" placeholder="如 支付办公场地租金" />
          </label>
        </div>

        <div class="fin-editor-lines">
          <div class="fin-editor-lines-head">
            <h4>会计分录</h4>
            <button class="fin-btn small" type="button" @click="addLine">添加分录</button>
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table fin-editor-table">
              <thead>
                <tr>
                  <th class="fin-col-index">#</th>
                  <th>摘要</th>
                  <th>会计科目</th>
                  <th class="right">借方金额</th>
                  <th class="right">贷方金额</th>
                  <th class="fin-col-op"></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(line, index) in lines" :key="line.key">
                  <td class="fin-col-index">{{ index + 1 }}</td>
                  <td>
                    <input
                      v-model="line.summary"
                      class="fin-cell-input"
                      type="text"
                      :aria-label="`分录摘要 ${index + 1}`"
                      placeholder="分录摘要"
                    />
                  </td>
                  <td>
                    <select
                      v-model="line.accountId"
                      class="fin-cell-input"
                      :aria-label="`分录科目 ${index + 1}`"
                    >
                      <option value="">选择科目</option>
                      <option v-for="item in accounts" :key="item.id" :value="item.id">
                        {{ item.code }} {{ item.name }}
                      </option>
                    </select>
                    <span v-if="accountAuxiliaryText(line)" class="fin-cell-hint">{{ accountAuxiliaryText(line) }}</span>
                  </td>
                  <td class="right">
                    <input
                      v-model="line.debit"
                      class="fin-cell-input fin-num"
                      type="number"
                      min="0"
                      step="0.01"
                      :aria-label="`借方金额 ${index + 1}`"
                      placeholder="0.00"
                    />
                  </td>
                  <td class="right">
                    <input
                      v-model="line.credit"
                      class="fin-cell-input fin-num"
                      type="number"
                      min="0"
                      step="0.01"
                      :aria-label="`贷方金额 ${index + 1}`"
                      placeholder="0.00"
                    />
                  </td>
                  <td class="fin-col-op">
                    <button
                      class="fin-icon-btn"
                      type="button"
                      :aria-label="`删除分录 ${index + 1}`"
                      @click="removeLine(index)"
                    >
                      ×
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="fin-balance-bar" :class="balanced ? 'is-balanced' : 'is-unbalanced'">
            <div class="fin-balance-item">
              <span>借方合计</span>
              <b class="fin-num">{{ money(totalDebit) }}</b>
            </div>
            <div class="fin-balance-item">
              <span>贷方合计</span>
              <b class="fin-num">{{ money(totalCredit) }}</b>
            </div>
            <div class="fin-balance-item">
              <span>差额</span>
              <b class="fin-num">{{ money(Math.abs(difference)) }}</b>
            </div>
            <StatusBadge
              :label="balanced ? '借贷平衡' : '借贷不平衡'"
              :tone="balanced ? 'ok' : 'danger'"
            />
          </div>
        </div>

        <div class="fin-editor-attach">
          <div class="fin-card-head">
            <h4>附件占位</h4>
            <button class="fin-btn small ghost" type="button" @click="addAttachment">添加附件占位</button>
          </div>
          <ul v-if="attachments.length" class="fin-attach-list">
            <li v-for="(file, index) in attachments" :key="`${file.name}_${index}`">
              <span class="fin-attach-icon" aria-hidden="true">附件</span>
              <span class="fin-attach-name">{{ file.name }}</span>
              <span class="fin-muted fin-num">{{ fileSizeText(file.size) }}</span>
              <button class="fin-icon-btn" type="button" :aria-label="`移除附件 ${index + 1}`" @click="removeAttachment(index)">×</button>
            </li>
          </ul>
          <p v-else class="fin-muted fin-empty-line">
            演示环境仅保存附件元数据占位；真实模式由对象存储上传后回写 fileId。
          </p>
        </div>

        <p v-if="localError || error" class="fin-form-error" role="alert">{{ localError || error }}</p>
      </div>

      <div class="fin-modal-foot">
        <button class="fin-btn" type="button" :disabled="saving" @click="emit('close')">取消</button>
        <button class="fin-btn" type="button" :disabled="saving" @click="submit(false)">
          {{ saving ? '保存中…' : '保存草稿' }}
        </button>
        <button class="fin-btn primary" type="button" :disabled="saving" @click="submit(true)">
          保存并提交审核
        </button>
      </div>
    </div>
  </div>
</template>
