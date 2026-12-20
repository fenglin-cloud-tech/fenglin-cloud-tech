<script setup>
import { reactive } from 'vue'
import { COUPON_TYPES, MEMBER_LEVELS } from '../../constants'
import { addDays, today } from '../../format'

const props = defineProps({
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  code: '',
  name: '',
  type: 'AMOUNT',
  value: 50,
  threshold: 299,
  validFrom: today(),
  validTo: addDays(today(), 30),
  memberLevel: '',
  status: 'ACTIVE'
})

function submit() {
  if (!form.code.trim() || !form.name.trim()) {
    return
  }
  emit('submit', {
    ...form,
    code: form.code.trim().toUpperCase(),
    value: Number(form.value || 0),
    threshold: Number(form.threshold || 0)
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(600px, 96vw);" role="dialog" aria-modal="true" aria-label="新建优惠券">
      <header class="crm-drawer-head">
        <div>
          <h2>新建优惠券</h2>
          <p class="crm-drawer-sub">券码唯一；折扣券面值填 0-1 比率，如 0.9 表示 9 折。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field">
            <span class="crm-field-label">券码 *</span>
            <input v-model="form.code" class="crm-input" placeholder="如 NEW50" aria-label="券码" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">券名称 *</span>
            <input v-model="form.name" class="crm-input" aria-label="券名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">券类型</span>
            <select v-model="form.type" class="crm-select" aria-label="券类型">
              <option v-for="item in COUPON_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">面值 / 折扣</span>
            <input v-model.number="form.value" class="crm-input" type="number" step="0.01" aria-label="券面值" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">使用门槛（元）</span>
            <input v-model.number="form.threshold" class="crm-input" type="number" aria-label="使用门槛" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">适用等级</span>
            <select v-model="form.memberLevel" class="crm-select" aria-label="适用等级">
              <option value="">全部会员</option>
              <option v-for="item in MEMBER_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">生效日期</span>
            <input v-model="form.validFrom" class="crm-input" type="date" aria-label="生效日期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">失效日期</span>
            <input v-model="form.validTo" class="crm-input" type="date" aria-label="失效日期" />
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.code.trim() || !form.name.trim()"
          @click="submit"
        >
          {{ submitting ? '保存中…' : '创建优惠券' }}
        </button>
      </footer>
    </div>
  </div>
</template>
