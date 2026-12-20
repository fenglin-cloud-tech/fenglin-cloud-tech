<script setup>
import { computed, reactive, ref } from 'vue'
import { CONTRACT_TYPES } from '../constants'
import { addDays, currency, today } from '../format'

const props = defineProps({
  contract: { type: Object, default: null },
  template: { type: Object, default: null },
  templates: { type: Array, default: () => [] },
  clauses: { type: Array, default: () => [] },
  parties: { type: Array, default: () => [] },
  owners: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const mode = computed(() => (props.contract ? 'edit' : 'create'))
const firstTemplate = computed(() => props.template || props.templates[0] || null)

const form = reactive({
  name: props.contract?.name || '',
  type: props.contract?.type || firstTemplate.value?.type || 'SALES',
  counterpartyId: props.contract?.counterpartyId || props.parties[0]?.id || '',
  amount: props.contract?.amount ?? '',
  owner: props.contract?.owner || props.owners[0]?.name || '',
  department: props.contract?.department || props.owners[0]?.department || props.departments[0]?.name || '',
  signDate: props.contract?.signDate || '',
  effectiveDate: props.contract?.effectiveDate || today(),
  expireDate: props.contract?.expireDate || addDays(today(), 365),
  autoRenew: Boolean(props.contract?.autoRenew),
  templateId: props.contract?.templateId || firstTemplate.value?.id || '',
  clauseIds: [
    ...(props.contract?.clauseIds || firstTemplate.value?.clauseIds || firstTemplate.value?.clauses?.map(item => item.id) || [])
  ],
  remark: props.contract?.remark || ''
})

const saving = ref(false)
const error = ref('')

const selectedTemplate = computed(() =>
  props.templates.find(item => item.id === form.templateId) || null
)
const selectedCounterparty = computed(() =>
  props.parties.find(item => item.id === form.counterpartyId) || null
)

function pickTemplate(template) {
  if (!template) {
    form.templateId = ''
    return
  }
  form.templateId = template.id
  if (template.type) {
    form.type = template.type
  }
  form.clauseIds = [...(template.clauseIds || template.clauses?.map(item => item.id) || [])]
}

function toggleClause(id) {
  form.clauseIds = form.clauseIds.includes(id)
    ? form.clauseIds.filter(item => item !== id)
    : [...form.clauseIds, id]
}

function onOwnerChange() {
  const owner = props.owners.find(item => item.name === form.owner)
  if (owner?.department) {
    form.department = owner.department
  }
}

function validate() {
  if (!form.name.trim()) {
    return '请输入合同名称'
  }
  if (!form.counterpartyId) {
    return '请选择合同相对方'
  }
  if (!form.owner) {
    return '请选择合同负责人'
  }
  const amount = Number(form.amount)
  if (!Number.isFinite(amount) || amount < 0) {
    return '请输入有效的合同金额'
  }
  if (!form.effectiveDate) {
    return '请选择生效日期'
  }
  if (!form.expireDate) {
    return '请选择到期日期'
  }
  if (form.expireDate <= form.effectiveDate) {
    return '到期日期必须晚于生效日期'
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
    const saved = await props.submitHandler({
      ...form,
      amount: Number(form.amount) || 0,
      counterpartyName: selectedCounterparty.value?.name || ''
    })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '合同保存失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div
    class="grc-overlay"
    role="dialog"
    aria-modal="true"
    :aria-label="mode === 'edit' ? '编辑合同' : '起草合同'"
    @click.self="emit('close')"
  >
    <div class="grc-dialog wide">
      <header class="grc-dialog-head">
        <div>
          <h2>{{ mode === 'edit' ? '编辑合同' : '起草合同' }}</h2>
          <p>
            {{ mode === 'edit'
              ? `修订 ${contract.contractNo} 的基本信息、条款与金额`
              : '选择合同模板并登记相对方、金额、日期与负责人，保存后进入审批流' }}
          </p>
        </div>
        <button class="grc-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="grc-dialog-body">
        <p v-if="error" class="grc-dialog-error" role="alert">{{ error }}</p>

        <section class="grc-form-section">
          <div class="grc-form-section-title">合同模板</div>
          <div class="grc-template-pick">
            <button
              type="button"
              class="grc-template-option"
              :class="{ 'is-active': !form.templateId }"
              @click="pickTemplate(null)"
            >
              <strong>不使用模板</strong>
              <span>自拟条款，适用于非标准合同</span>
            </button>
            <button
              v-for="item in templates"
              :key="item.id"
              type="button"
              class="grc-template-option"
              :class="{ 'is-active': form.templateId === item.id }"
              @click="pickTemplate(item)"
            >
              <strong>{{ item.name }}</strong>
              <span>{{ item.typeLabel || item.type }} · {{ item.version }} · {{ item.clauseCount || item.clauses?.length || 0 }} 条条款</span>
            </button>
          </div>
          <p v-if="selectedTemplate" class="grc-form-hint" style="margin-top: 8px;">
            已套用「{{ selectedTemplate.name }}」，自动带出 {{ form.clauseIds.length }} 条标准条款，可按需增删。
          </p>
        </section>

        <section class="grc-form-section">
          <div class="grc-form-section-title">基本信息</div>
          <div class="grc-form-grid">
            <label class="grc-field span-2">
              <span class="grc-field-label grc-required">合同名称</span>
              <input v-model="form.name" class="grc-input" type="text" placeholder="如：智能制造产线升级项目销售合同" />
            </label>

            <label class="grc-field">
              <span class="grc-field-label">合同编号</span>
              <input
                class="grc-input"
                type="text"
                :value="contract?.contractNo || '保存后自动生成'"
                disabled
              />
            </label>
            <label class="grc-field">
              <span class="grc-field-label grc-required">合同类型</span>
              <select v-model="form.type" class="grc-select">
                <option v-for="item in CONTRACT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>

            <label class="grc-field">
              <span class="grc-field-label grc-required">相对方</span>
              <select v-model="form.counterpartyId" class="grc-select">
                <option value="">请选择相对方</option>
                <option v-for="item in parties" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="grc-field">
              <span class="grc-field-label grc-required">合同金额（元）</span>
              <input v-model="form.amount" class="grc-input" type="number" min="0" step="0.01" placeholder="0.00" />
              <span v-if="form.amount !== ''" class="grc-form-hint">{{ currency(form.amount) }}</span>
            </label>

            <label class="grc-field">
              <span class="grc-field-label grc-required">负责人</span>
              <select v-model="form.owner" class="grc-select" @change="onOwnerChange">
                <option value="">请选择负责人</option>
                <option v-for="item in owners" :key="item.id" :value="item.name">{{ item.name }} · {{ item.department }}</option>
              </select>
            </label>
            <label class="grc-field">
              <span class="grc-field-label">所属部门</span>
              <select v-model="form.department" class="grc-select">
                <option value="">请选择部门</option>
                <option v-for="item in departments" :key="item.id" :value="item.name">{{ item.name }}</option>
              </select>
            </label>
          </div>
        </section>

        <section class="grc-form-section">
          <div class="grc-form-section-title">日期与续签</div>
          <div class="grc-form-grid">
            <label class="grc-field">
              <span class="grc-field-label">签署日期</span>
              <input v-model="form.signDate" class="grc-input" type="date" />
              <span class="grc-form-hint">审批通过后签署时自动回填</span>
            </label>
            <label class="grc-field">
              <span class="grc-field-label grc-required">生效日期</span>
              <input v-model="form.effectiveDate" class="grc-input" type="date" />
            </label>
            <label class="grc-field">
              <span class="grc-field-label grc-required">到期日期</span>
              <input v-model="form.expireDate" class="grc-input" type="date" />
            </label>
            <label class="grc-field">
              <span class="grc-field-label">自动续签</span>
              <span style="display: flex; align-items: center; gap: 8px; height: 32px;">
                <input id="grc-auto-renew" v-model="form.autoRenew" type="checkbox" style="accent-color: #b07a2e;" />
                <span style="font-size: 12px; color: #435a65;">到期前 60 天自动发起续签提醒</span>
              </span>
            </label>
          </div>
        </section>

        <section class="grc-form-section">
          <div class="grc-form-section-title">合同条款</div>
          <div class="grc-clause-picker">
            <label v-for="item in clauses" :key="item.id" class="grc-clause-check">
              <input
                type="checkbox"
                :checked="form.clauseIds.includes(item.id)"
                @change="toggleClause(item.id)"
              />
              <span>
                {{ item.title }}
                <span class="grc-risk" :class="String(item.risk).toLowerCase()" style="margin-left: 4px;">
                  {{ item.risk === 'HIGH' ? '高' : item.risk === 'MEDIUM' ? '中' : '低' }}
                </span>
              </span>
            </label>
          </div>
          <p class="grc-form-hint" style="margin-top: 6px;">
            已选择 {{ form.clauseIds.length }} 条条款；高风险条款提交后将由法务重点会签。
          </p>
        </section>

        <label class="grc-field">
          <span class="grc-field-label">备注</span>
          <textarea v-model="form.remark" class="grc-textarea" placeholder="合同背景、特殊约定或审批说明"></textarea>
        </label>

        <div class="grc-inline-note" style="margin-top: 14px;">
          <span aria-hidden="true">◆</span>
          <span>
            保存后合同状态为草稿，可继续编辑；提交审批后将锁定正文并进入法务与财务会签，
            金额与到期日变更需通过「变更」「续签」动作留痕。
          </span>
        </div>
      </div>

      <footer class="grc-dialog-foot">
        <span class="grc-form-hint">{{ mode === 'edit' ? '保存后回到合同详情' : '保存后进入合同详情，可提交审批' }}</span>
        <div style="display: flex; gap: 8px;">
          <button class="grc-btn" type="button" @click="emit('close')">取消</button>
          <button class="grc-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '保存中…' : mode === 'edit' ? '保存修改' : '保存草稿' }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
