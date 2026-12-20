<script setup>
import { reactive } from 'vue'
import { today } from '../../format'

const props = defineProps({
  order: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  carrier: '顺丰速运',
  trackingNo: '',
  shippedAt: today(),
  quantity: 1,
  receiver: props.order?.contactName || '',
  note: ''
})

function submit() {
  if (!form.carrier.trim() || !form.trackingNo.trim()) {
    return
  }
  emit('submit', { ...form })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(560px, 96vw);" role="dialog" aria-modal="true" aria-label="登记发货">
      <header class="crm-drawer-head">
        <div>
          <h2>登记发货</h2>
          <p class="crm-drawer-sub">{{ order?.no }} · {{ order?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field">
            <span class="crm-field-label">承运商 *</span>
            <input v-model="form.carrier" class="crm-input" aria-label="承运商" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">运单号 *</span>
            <input v-model="form.trackingNo" class="crm-input" placeholder="如 SF13982647021" aria-label="运单号" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">发货日期</span>
            <input v-model="form.shippedAt" class="crm-input" type="date" aria-label="发货日期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">收件人</span>
            <input v-model="form.receiver" class="crm-input" aria-label="收件人" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">发货备注</span>
            <textarea v-model="form.note" class="crm-textarea" aria-label="发货备注"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">登记发货后订单状态更新为「已发货」，可继续办理签收或退货。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.carrier.trim() || !form.trackingNo.trim()"
          @click="submit"
        >
          {{ submitting ? '提交中…' : '确认发货' }}
        </button>
      </footer>
    </div>
  </div>
</template>
