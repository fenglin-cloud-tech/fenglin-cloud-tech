<script setup>
import { ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'

const props = defineProps({
  supplier: { type: Object, required: true },
  mode: { type: String, default: 'freeze' },
  submitHandler: { type: Function, required: true }
})

const emit = defineEmits(['close', 'submitted'])

const reason = ref('')
const error = ref('')
const saving = ref(false)

const isBlacklist = props.mode === 'blacklist'

async function submit() {
  error.value = ''
  if (reason.value.trim().length < 6) {
    error.value = '请填写不少于 6 个字的原因，便于审计追溯'
    return
  }
  saving.value = true
  try {
    const saved = await props.submitHandler({ reason: reason.value.trim() })
    emit('submitted', saved)
  } catch (e) {
    error.value = e.message || '操作失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="scm-overlay" role="dialog" aria-modal="true" :aria-label="isBlacklist ? '加入黑名单' : '冻结供应商'">
    <div class="scm-dialog">
      <header class="scm-dialog-head">
        <div>
          <h2>{{ isBlacklist ? '将供应商加入黑名单' : '冻结供应商' }}</h2>
          <p>
            {{ isBlacklist
              ? '列入黑名单后永久停止合作，不可再创建采购订单；历史单据保留。'
              : '冻结后暂停新采购订单，在途订单仍可收货，待整改完成后可解冻。' }}
          </p>
        </div>
        <button class="scm-dialog-close" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </header>

      <div class="scm-dialog-body">
        <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
        <div class="scm-confirm-box">
          供应商：<strong>{{ supplier.name }}</strong>（{{ supplier.code }}）<br />
          当前状态：<StatusBadge kind="supplier" :value="supplier.status" /><br />
          年度采购额：<strong>¥ {{ Number(supplier.metrics?.amountYtd || 0).toLocaleString('zh-CN') }}</strong>
        </div>
        <label class="scm-field" style="margin-top: 14px;">
          <span class="scm-field-label scm-required">{{ isBlacklist ? '黑名单原因' : '冻结原因' }}</span>
          <textarea v-model="reason" class="scm-textarea" placeholder="说明质量、交付、合规或其他原因，将写入供应商风控记录" />
        </label>
      </div>

      <footer class="scm-dialog-foot">
        <span class="scm-muted" style="font-size: 11px;">操作将记录操作人与时间，并同步至采购下单校验。</span>
        <div class="scm-dialog-actions">
          <button class="scm-btn" type="button" @click="emit('close')">取消</button>
          <button class="scm-btn danger" type="button" :disabled="saving" @click="submit">
            {{ saving ? '提交中…' : (isBlacklist ? '确认加入黑名单' : '确认冻结') }}
          </button>
        </div>
      </footer>
    </div>
  </div>
</template>
