<script setup>
import { reactive } from 'vue'
import { ACCOUNT_LEVELS, INDUSTRIES } from '../../constants'

const props = defineProps({
  lead: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: props.lead?.company || '',
  shortName: '',
  industry: props.lead?.industry || 'IT',
  level: 'B',
  owner: props.lead?.owner || '',
  region: props.lead?.region || ''
})

function submit() {
  if (!form.name.trim()) {
    return
  }
  emit('submit', { ...form })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="max-width: 560px;" role="dialog" aria-modal="true" aria-label="线索转客户">
      <header class="crm-drawer-head">
        <div>
          <h2>线索转客户</h2>
          <p class="crm-drawer-sub">将「{{ lead?.name }}」转换为客户档案，线索联系人自动成为首要联系人。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">客户名称 *</span>
            <input v-model="form.name" class="crm-input" aria-label="客户名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">客户简称</span>
            <input v-model="form.shortName" class="crm-input" aria-label="客户简称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">行业</span>
            <select v-model="form.industry" class="crm-select" aria-label="行业">
              <option v-for="item in INDUSTRIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">客户等级</span>
            <select v-model="form.level" class="crm-select" aria-label="客户等级">
              <option v-for="item in ACCOUNT_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="负责人" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">区域</span>
            <input v-model="form.region" class="crm-input" aria-label="区域" />
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
        <p class="crm-hint">
          转换后线索状态变为「已转客户」，仍保留原始线索与来源信息用于归因分析。
        </p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting || !form.name.trim()" @click="submit">
          {{ submitting ? '转换中…' : '确认转客户' }}
        </button>
      </footer>
    </div>
  </div>
</template>
