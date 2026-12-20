<script setup>
import { reactive, ref } from 'vue'
import { PAYMENT_TERMS, SUPPLIER_LEVELS } from '../../constants'

const props = defineProps({
  supplier: { type: Object, default: null },
  buyers: { type: Array, default: () => [] },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const editing = Boolean(props.supplier?.id)

const form = reactive({
  name: props.supplier?.name || '',
  level: props.supplier?.level || 'GENERAL',
  taxNo: props.supplier?.taxNo || '',
  address: props.supplier?.address || '',
  contactName: props.supplier?.contact?.name || '',
  contactPhone: props.supplier?.contact?.phone || '',
  contactEmail: props.supplier?.contact?.email || '',
  bankName: props.supplier?.bank?.bankName || '',
  bankAccount: props.supplier?.bank?.accountNo || '',
  paymentTerm: props.supplier?.paymentTerm || 'NET_30',
  remark: props.supplier?.remark || ''
})

const error = ref('')
const saving = ref(false)

async function submit() {
  error.value = ''
  if (!form.name.trim()) {
    error.value = '请填写供应商全称'
    return
  }
  if (!form.taxNo.trim()) {
    error.value = '请填写统一社会信用代码'
    return
  }
  if (!form.contactName.trim() || !form.contactPhone.trim()) {
    error.value = '请填写主要联系人姓名与电话'
    return
  }
  saving.value = true
  try {
    const saved = await props.submitHandler({ ...form })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '保存供应商失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" :aria-label="editing ? '编辑供应商' : '新建供应商'">
    <div class="scm-dialog wide">
      <header class="scm-dialog-head">
        <div>
          <h2>{{ editing ? '编辑供应商档案' : '新建供应商' }}</h2>
          <p>档案保存为草稿，提交后进入准入审核；字段与 scm.yaml SupplierRequest 一致。</p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>

        <div class="scm-form-section-title">工商信息</div>
        <div class="scm-form-grid">
          <label class="scm-field span-2">
            <span class="scm-field-label scm-required">供应商全称</span>
            <input v-model="form.name" class="scm-input" placeholder="与营业执照一致" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label scm-required">统一社会信用代码</span>
            <input v-model="form.taxNo" class="scm-input" placeholder="18 位统一社会信用代码" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">供应商等级</span>
            <select v-model="form.level" class="scm-select" aria-label="供应商等级">
              <option v-for="item in SUPPLIER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="scm-field span-2">
            <span class="scm-field-label">注册地址</span>
            <input v-model="form.address" class="scm-input" placeholder="省 / 市 / 区 / 详细地址" />
          </label>
        </div>

        <div class="scm-form-section-title">联系人</div>
        <div class="scm-form-grid">
          <label class="scm-field">
            <span class="scm-field-label scm-required">联系人</span>
            <input v-model="form.contactName" class="scm-input" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label scm-required">联系电话</span>
            <input v-model="form.contactPhone" class="scm-input" placeholder="138-0000-0000" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">邮箱</span>
            <input v-model="form.contactEmail" class="scm-input" type="email" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">付款条件</span>
            <select v-model="form.paymentTerm" class="scm-select">
              <option v-for="item in PAYMENT_TERMS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
        </div>

        <div class="scm-form-section-title">银行账户</div>
        <div class="scm-form-grid">
          <label class="scm-field">
            <span class="scm-field-label">开户银行</span>
            <input v-model="form.bankName" class="scm-input" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">银行账号</span>
            <input v-model="form.bankAccount" class="scm-input" />
          </label>
        </div>

        <div class="scm-form-section-title">备注</div>
        <label class="scm-field">
          <textarea v-model="form.remark" class="scm-textarea" placeholder="准入背景、合作范围或其他说明" />
        </label>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">保存后状态为「草稿」，可提交准入审核。</span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button class="scm-btn primary" type="button" :disabled="saving" @click="submit">
            {{ saving ? '保存中…' : (editing ? '保存修改' : '保存草稿') }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
