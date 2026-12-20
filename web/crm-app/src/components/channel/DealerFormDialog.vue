<script setup>
import { reactive } from 'vue'
import { DEALER_LEVELS } from '../../constants'

const props = defineProps({
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  shortName: '',
  region: '华东',
  city: '',
  level: 'BRONZE',
  contact: '',
  phone: '',
  email: '',
  taxNo: '',
  creditLimit: 500000,
  deposit: 50000,
  annualTarget: 1200000,
  remark: ''
})

function submit() {
  if (!form.name.trim() || !form.contact.trim() || !form.phone.trim()) {
    return
  }
  emit('submit', { ...form })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(680px, 96vw);" role="dialog" aria-modal="true" aria-label="经销商准入申请">
      <header class="crm-drawer-head">
        <div>
          <h2>经销商准入申请</h2>
          <p class="crm-drawer-sub">提交后进入「待准入」，由渠道经理审批等级与政策</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">经销商名称 *</span>
            <input v-model="form.name" class="crm-input" aria-label="经销商名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">简称</span>
            <input v-model="form.shortName" class="crm-input" aria-label="简称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">申请等级</span>
            <select v-model="form.level" class="crm-select" aria-label="申请等级">
              <option v-for="item in DEALER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">区域</span>
            <select v-model="form.region" class="crm-select" aria-label="区域">
              <option value="华东">华东</option>
              <option value="华北">华北</option>
              <option value="华南">华南</option>
              <option value="西南">西南</option>
              <option value="西北">西北</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">城市</span>
            <input v-model="form.city" class="crm-input" aria-label="城市" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">联系人 *</span>
            <input v-model="form.contact" class="crm-input" aria-label="联系人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">联系电话 *</span>
            <input v-model="form.phone" class="crm-input" aria-label="联系电话" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">邮箱</span>
            <input v-model="form.email" class="crm-input" type="email" aria-label="邮箱" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">税号</span>
            <input v-model="form.taxNo" class="crm-input" aria-label="税号" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">信用额度（元）</span>
            <input v-model.number="form.creditLimit" class="crm-input" type="number" min="0" aria-label="信用额度" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">保证金（元）</span>
            <input v-model.number="form.deposit" class="crm-input" type="number" min="0" aria-label="保证金" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">年度目标（元）</span>
            <input v-model.number="form.annualTarget" class="crm-input" type="number" min="0" aria-label="年度目标" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">备注</span>
            <textarea v-model="form.remark" class="crm-textarea" rows="2" aria-label="备注"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">准入通过前不可下单与查看返利；等级决定折扣下限、返利比例与账期。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.name.trim() || !form.contact.trim() || !form.phone.trim()"
          @click="submit"
        >
          {{ submitting ? '提交中…' : '提交准入申请' }}
        </button>
      </footer>
    </div>
  </div>
</template>
