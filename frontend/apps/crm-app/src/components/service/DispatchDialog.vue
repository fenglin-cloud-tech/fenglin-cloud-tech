<script setup>
import { computed, reactive } from 'vue'

const props = defineProps({
  request: { type: Object, default: null },
  engineers: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  engineerId: props.request?.engineerId || '',
  planStartAt: '',
  note: ''
})

const selected = computed(() => props.engineers.find(item => item.id === form.engineerId) || null)
const statusLabel = { AVAILABLE: '可接单', BUSY: '处理中', OFF_DUTY: '休息' }

function submit() {
  if (!form.engineerId) {
    return
  }
  emit('submit', {
    engineerId: form.engineerId,
    engineerName: selected.value?.name || '',
    planStartAt: form.planStartAt,
    note: form.note
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(600px, 96vw);" role="dialog" aria-modal="true" aria-label="派单与工程师">
      <header class="crm-drawer-head">
        <div>
          <h2>派单与工程师</h2>
          <p class="crm-drawer-sub">{{ request?.no }} · {{ request?.accountName }}</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">选择工程师 *</span>
            <select v-model="form.engineerId" class="crm-select" aria-label="选择工程师">
              <option value="">请选择工程师</option>
              <option v-for="item in engineers" :key="item.id" :value="item.id">
                {{ item.name }} · {{ item.level }} · {{ item.region }} · {{ statusLabel[item.status] || item.status }}（在办 {{ item.workload }}）
              </option>
            </select>
          </label>
          <div v-if="selected" class="crm-field span-2">
            <span class="crm-field-label">工程师画像</span>
            <div class="crm-mini-list">
              <div class="crm-mini-row"><span>技能标签</span><span>{{ (selected.skills || []).join(' / ') || '—' }}</span></div>
              <div class="crm-mini-row"><span>在办工单</span><span>{{ selected.workload }} 单</span></div>
              <div class="crm-mini-row"><span>客户评分</span><span>{{ selected.rating || '—' }} / 5</span></div>
              <div class="crm-mini-row"><span>累计完成</span><span>{{ selected.closedCount }} 单</span></div>
            </div>
          </div>
          <label class="crm-field">
            <span class="crm-field-label">计划上门时间</span>
            <input v-model="form.planStartAt" class="crm-input" type="datetime-local" aria-label="计划上门时间" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">派单说明</span>
            <textarea v-model="form.note" class="crm-textarea" rows="2" aria-label="派单说明"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">派单后工单状态更新为「已派单」，首次响应时间自动记录；重新派单会保留历史记录。</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn primary" type="button" :disabled="submitting || !form.engineerId" @click="submit">
          {{ submitting ? '派单中…' : '确认派单' }}
        </button>
      </footer>
    </div>
  </div>
</template>
