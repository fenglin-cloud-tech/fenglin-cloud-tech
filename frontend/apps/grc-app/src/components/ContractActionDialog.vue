<script setup>
import { computed, reactive, ref } from 'vue'
import { ACTION_MAP } from '../constants'
import { addDays, currency, dateText, today } from '../format'

const props = defineProps({
  action: { type: String, required: true },
  contract: { type: Object, required: true },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const meta = computed(() => ACTION_MAP[props.action] || { label: '合同操作', description: '' })
const saving = ref(false)
const error = ref('')

const form = reactive({
  decision: 'APPROVE',
  comment: '',
  signer: '周敏',
  method: 'ESIGN',
  date: today(),
  summary: '',
  amount: props.contract.amount,
  expireDate:
    props.action === 'renew'
      ? addDays(props.contract.expireDate, 365)
      : props.contract.expireDate,
  terminateDate: today(),
  reason: '',
  remark: ''
})

const title = computed(() => {
  if (props.action === 'approve') {
    return '合同审批'
  }
  if (props.action === 'sign') {
    return '合同签署登记'
  }
  if (props.action === 'change') {
    return '合同变更'
  }
  if (props.action === 'renew') {
    return '合同续签'
  }
  if (props.action === 'terminate') {
    return '合同终止'
  }
  if (props.action === 'archive') {
    return '合同归档'
  }
  return '提交合同审批'
})

function validate() {
  if (props.action === 'approve' && !form.comment.trim()) {
    return '请填写审批意见'
  }
  if (props.action === 'sign' && !form.signer.trim()) {
    return '请填写我方签署人'
  }
  if (props.action === 'change' && !form.summary.trim()) {
    return '请填写变更说明'
  }
  if (props.action === 'renew' && !form.expireDate) {
    return '请选择续签后的到期日期'
  }
  if (props.action === 'renew' && form.expireDate <= props.contract.expireDate) {
    return '续签到期日期必须晚于当前到期日期'
  }
  if (props.action === 'terminate' && !form.reason.trim()) {
    return '请填写终止原因'
  }
  return ''
}

async function submit() {
  const message = validate()
  if (message) {
    error.value = message
    return
  }
  saving.value = true
  error.value = ''
  try {
    const saved = await props.submitHandler(props.action, { ...form })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '合同操作失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="grc-overlay" role="dialog" aria-modal="true" :aria-label="title" @click.self="emit('close')">
    <div class="grc-dialog">
      <header class="grc-dialog-head">
        <div>
          <h2>{{ title }}</h2>
          <p>{{ contract.contractNo }} · {{ contract.name }}</p>
        </div>
        <button class="grc-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="grc-dialog-body">
        <p v-if="error" class="grc-dialog-error" role="alert">{{ error }}</p>

        <div class="grc-dialog-summary">
          <div>
            <span>合同金额</span>
            <strong>{{ currency(contract.amount) }}</strong>
          </div>
          <div>
            <span>到期日期</span>
            <strong>{{ dateText(contract.expireDate) }}</strong>
          </div>
          <div>
            <span>负责人</span>
            <strong>{{ contract.owner }}</strong>
          </div>
        </div>

        <template v-if="action === 'submit'">
          <div class="grc-confirm-box">
            提交后将进入 <strong>商务初审 → 法务会签 → 财务会签</strong> 审批流，正文与金额将锁定；
            如需修改请先撤回或等待驳回。
          </div>
          <label class="grc-field" style="margin-top: 12px;">
            <span class="grc-field-label">提交说明</span>
            <textarea v-model="form.comment" class="grc-textarea" placeholder="补充提交背景或商务说明"></textarea>
          </label>
        </template>

        <template v-else-if="action === 'approve'">
          <div class="grc-decision">
            <button
              type="button"
              class="grc-decision-option"
              :class="{ 'is-active': form.decision === 'APPROVE' }"
              @click="form.decision = 'APPROVE'"
            >
              <strong>审批通过</strong>
              <span>条款、金额与相对方资质符合要求，进入待签署</span>
            </button>
            <button
              type="button"
              class="grc-decision-option is-danger"
              :class="{ 'is-active': form.decision === 'REJECT' }"
              @click="form.decision = 'REJECT'"
            >
              <strong>驳回修订</strong>
              <span>条款存在风险或信息不完整，退回起草人修订</span>
            </button>
          </div>
          <label class="grc-field">
            <span class="grc-field-label grc-required">审批意见</span>
            <textarea
              v-model="form.comment"
              class="grc-textarea"
              :placeholder="form.decision === 'APPROVE' ? '同意合同条款与金额，建议按期签署。' : '请说明需修订的条款与风险点'"
            ></textarea>
          </label>
        </template>

        <template v-else-if="action === 'sign'">
          <div class="grc-form-grid">
            <label class="grc-field">
              <span class="grc-field-label grc-required">我方签署人</span>
              <input v-model="form.signer" class="grc-input" type="text" placeholder="姓名" />
            </label>
            <label class="grc-field">
              <span class="grc-field-label">签署方式</span>
              <select v-model="form.method" class="grc-select">
                <option value="ESIGN">电子签章</option>
                <option value="PAPER">纸质用印</option>
              </select>
            </label>
            <label class="grc-field">
              <span class="grc-field-label">签署日期</span>
              <input v-model="form.date" class="grc-input" type="date" />
            </label>
            <label class="grc-field">
              <span class="grc-field-label">相对方</span>
              <input class="grc-input" type="text" :value="contract.counterpartyName" disabled />
            </label>
            <label class="grc-field span-2">
              <span class="grc-field-label">备注</span>
              <textarea v-model="form.remark" class="grc-textarea" placeholder="签章说明或纸质合同编号"></textarea>
            </label>
          </div>
          <div class="grc-inline-note" style="margin-top: 12px;">
            <span aria-hidden="true">◆</span>
            <span>签署完成后合同进入执行中，双方签署记录与签章文件哈希将写入合同档案。</span>
          </div>
        </template>

        <template v-else-if="action === 'change'">
          <div class="grc-form-grid">
            <label class="grc-field span-2">
              <span class="grc-field-label grc-required">变更说明</span>
              <input v-model="form.summary" class="grc-input" type="text" placeholder="如：因交付范围扩大追加合同金额" />
            </label>
            <label class="grc-field">
              <span class="grc-field-label">变更后金额（元）</span>
              <input v-model="form.amount" class="grc-input" type="number" min="0" step="0.01" />
              <span class="grc-form-hint">当前 {{ currency(contract.amount) }}</span>
            </label>
            <label class="grc-field">
              <span class="grc-field-label">变更后到期日</span>
              <input v-model="form.expireDate" class="grc-input" type="date" />
              <span class="grc-form-hint">当前 {{ dateText(contract.expireDate) }}</span>
            </label>
            <label class="grc-field span-2">
              <span class="grc-field-label">备注</span>
              <textarea v-model="form.remark" class="grc-textarea" placeholder="补充协议编号或双方确认情况"></textarea>
            </label>
          </div>
        </template>

        <template v-else-if="action === 'renew'">
          <div class="grc-form-grid">
            <label class="grc-field">
              <span class="grc-field-label grc-required">续签后到期日</span>
              <input v-model="form.expireDate" class="grc-input" type="date" />
              <span class="grc-form-hint">建议 {{ addDays(contract.expireDate, 365) }}</span>
            </label>
            <label class="grc-field">
              <span class="grc-field-label">续签金额（元）</span>
              <input v-model="form.amount" class="grc-input" type="number" min="0" step="0.01" />
              <span class="grc-form-hint">当前 {{ currency(contract.amount) }}</span>
            </label>
            <label class="grc-field span-2">
              <span class="grc-field-label">续签说明</span>
              <textarea v-model="form.remark" class="grc-textarea" placeholder="续签背景、价格调整与审批依据"></textarea>
            </label>
          </div>
        </template>

        <template v-else-if="action === 'terminate'">
          <div class="grc-form-grid">
            <label class="grc-field">
              <span class="grc-field-label grc-required">终止生效日期</span>
              <input v-model="form.terminateDate" class="grc-input" type="date" />
            </label>
            <label class="grc-field">
              <span class="grc-field-label">当前到期日</span>
              <input class="grc-input" type="text" :value="dateText(contract.expireDate)" disabled />
            </label>
            <label class="grc-field span-2">
              <span class="grc-field-label grc-required">终止原因</span>
              <textarea v-model="form.reason" class="grc-textarea" placeholder="请说明提前终止的原因、结算安排与双方确认情况"></textarea>
            </label>
          </div>
          <div class="grc-inline-note" style="margin-top: 12px; border-color: #e5bdb3; background: #fdf3f1;">
            <span aria-hidden="true">◆</span>
            <span>终止后合同不可恢复，未履约里程碑将停止计算，可在终止后归档。</span>
          </div>
        </template>

        <template v-else-if="action === 'archive'">
          <div class="grc-confirm-box">
            归档后合同将转为<strong>只读</strong>，正文、签署记录、履约里程碑与变更历史一并留存，
            不可再发起变更、续签或终止。
          </div>
          <label class="grc-field" style="margin-top: 12px;">
            <span class="grc-field-label">归档说明</span>
            <textarea v-model="form.remark" class="grc-textarea" placeholder="归档原因或档案编号"></textarea>
          </label>
        </template>

        <p class="grc-form-hint" style="margin-top: 12px;">{{ meta.description }}</p>
      </div>

      <footer class="grc-dialog-foot">
        <span class="grc-form-hint">操作将写入合同全生命周期时间线</span>
        <div style="display: flex; gap: 8px;">
          <button class="grc-btn" type="button" @click="emit('close')">取消</button>
          <button
            class="grc-btn primary"
            :class="{ danger: action === 'terminate' }"
            type="button"
            :disabled="saving"
            @click="submit"
          >
            {{ saving ? '提交中…' : `确认${meta.label}` }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
