<script setup>
import { reactive } from 'vue'
import { CAMPAIGN_CHANNELS, CAMPAIGN_TYPES } from '../../constants'
import { addDays, today } from '../../format'

defineProps({
  segments: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  type: 'PROMOTION',
  channel: 'WECHAT',
  segmentId: '',
  budget: 50000,
  startDate: today(),
  endDate: addDays(today(), 30),
  owner: '',
  goal: ''
})

function submit() {
  if (!form.name.trim() || !(Number(form.budget) > 0)) {
    return
  }
  emit('submit', { ...form, budget: Number(form.budget) })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(620px, 96vw);" role="dialog" aria-modal="true" aria-label="新建营销活动">
      <header class="crm-drawer-head">
        <div>
          <h2>新建营销活动</h2>
          <p class="crm-drawer-sub">活动创建后为草稿状态，绑定客群并开始后跟踪触达与 ROI。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">活动名称 *</span>
            <input v-model="form.name" class="crm-input" aria-label="活动名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">活动类型</span>
            <select v-model="form.type" class="crm-select" aria-label="活动类型">
              <option v-for="item in CAMPAIGN_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">投放渠道</span>
            <select v-model="form.channel" class="crm-select" aria-label="投放渠道">
              <option v-for="item in CAMPAIGN_CHANNELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">目标客群</span>
            <select v-model="form.segmentId" class="crm-select" aria-label="目标客群">
              <option value="">暂不绑定客群</option>
              <option v-for="item in segments" :key="item.id" :value="item.id">{{ item.name }} · {{ item.memberCount }} 人</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">活动预算（元）*</span>
            <input v-model.number="form.budget" class="crm-input" type="number" min="0" aria-label="活动预算" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="负责人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">开始日期</span>
            <input v-model="form.startDate" class="crm-input" type="date" aria-label="开始日期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">结束日期</span>
            <input v-model="form.endDate" class="crm-input" type="date" aria-label="结束日期" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">活动目标（数量，可空）</span>
            <input v-model.number="form.goal" class="crm-input" type="number" min="0" aria-label="活动目标" />
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.name.trim() || !(Number(form.budget) > 0)"
          @click="submit"
        >
          {{ submitting ? '保存中…' : '创建活动' }}
        </button>
      </footer>
    </div>
  </div>
</template>
