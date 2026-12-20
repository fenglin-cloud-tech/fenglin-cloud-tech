<script setup>
import { reactive } from 'vue'
import { OPPORTUNITY_STAGES } from '../../constants'
import { today } from '../../format'

const props = defineProps({
  accounts: { type: Array, default: () => [] },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' },
  owners: { type: Array, default: () => [] }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  accountId: props.accounts[0]?.id || '',
  stage: 'QUALIFY',
  amount: 0,
  probability: 20,
  expectedCloseDate: today(),
  owner: props.owners[0] || '',
  source: '手工创建'
})

function submit() {
  if (!form.name.trim() || !form.accountId || !(Number(form.amount) > 0)) {
    return
  }
  emit('submit', {
    ...form,
    amount: Number(form.amount),
    probability: Number(form.probability) / 100
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" role="dialog" aria-modal="true" aria-label="新建商机">
      <header class="crm-drawer-head">
        <div>
          <h2>新建商机</h2>
          <p class="crm-drawer-sub">商机必须关联客户；金额与赢率将进入管道预测。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">商机名称 *</span>
            <input v-model="form.name" class="crm-input" placeholder="如：某集团 · 统一工作台一期" aria-label="商机名称" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">关联客户 *</span>
            <select v-model="form.accountId" class="crm-select" aria-label="关联客户">
              <option value="">请选择客户</option>
              <option v-for="item in accounts" :key="item.id" :value="item.id">{{ item.name }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">商机金额（元）*</span>
            <input v-model.number="form.amount" class="crm-input" type="number" min="0" aria-label="商机金额" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">赢率（%）</span>
            <input v-model.number="form.probability" class="crm-input" type="number" min="0" max="100" step="5" aria-label="赢率" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">初始阶段</span>
            <select v-model="form.stage" class="crm-select" aria-label="初始阶段">
              <option v-for="item in OPPORTUNITY_STAGES.filter(s => s.value !== 'WON' && s.value !== 'LOST')" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">预计成交日期</span>
            <input v-model="form.expectedCloseDate" class="crm-input" type="date" aria-label="预计成交日期" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="负责人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">商机来源</span>
            <input v-model="form.source" class="crm-input" aria-label="商机来源" />
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.name.trim() || !form.accountId || !(Number(form.amount) > 0)"
          @click="submit"
        >
          {{ submitting ? '保存中…' : '创建商机' }}
        </button>
      </footer>
    </div>
  </div>
</template>
