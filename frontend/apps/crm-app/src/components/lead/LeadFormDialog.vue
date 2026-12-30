<script setup>
import { reactive } from 'vue'
import { INDUSTRIES, LEAD_SOURCES } from '../../constants'

const props = defineProps({
  initial: { type: Object, default: null },
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' },
  owners: { type: Array, default: () => [] }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: props.initial?.name || '',
  company: props.initial?.company || '',
  contactName: props.initial?.contactName || '',
  title: props.initial?.title || '',
  phone: props.initial?.phone || '',
  email: props.initial?.email || '',
  source: props.initial?.source || 'WEB',
  industry: props.initial?.industry || 'IT',
  region: props.initial?.region || '',
  score: props.initial?.score ?? 60,
  estimatedAmount: props.initial?.estimatedAmount ?? 0,
  owner: props.initial?.owner || props.owners[0] || '',
  remark: props.initial?.remark || ''
})

function submit() {
  if (!form.name.trim() || !form.contactName.trim()) {
    return
  }
  emit('submit', { ...form, score: Number(form.score), estimatedAmount: Number(form.estimatedAmount) })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" role="dialog" aria-modal="true" aria-label="线索表单">
      <header class="crm-drawer-head">
        <div>
          <h2>{{ initial ? '编辑线索' : '新建线索' }}</h2>
          <p class="crm-drawer-sub">线索确认后可通过「转客户」建立客户档案并沉淀联系人。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">线索名称 *</span>
            <input v-model="form.name" class="crm-input" placeholder="如：瑞康医药 · 统一工作台" aria-label="线索名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">公司名称</span>
            <input v-model="form.company" class="crm-input" aria-label="公司名称" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">联系人 *</span>
            <input v-model="form.contactName" class="crm-input" aria-label="联系人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">职位</span>
            <input v-model="form.title" class="crm-input" aria-label="职位" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">联系电话</span>
            <input v-model="form.phone" class="crm-input" aria-label="联系电话" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">邮箱</span>
            <input v-model="form.email" class="crm-input" type="email" aria-label="邮箱" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">来源</span>
            <select v-model="form.source" class="crm-select" aria-label="线索来源">
              <option v-for="item in LEAD_SOURCES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">行业</span>
            <select v-model="form.industry" class="crm-select" aria-label="行业">
              <option v-for="item in INDUSTRIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="crm-field">
            <span class="crm-field-label">区域</span>
            <input v-model="form.region" class="crm-input" aria-label="区域" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="负责人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">线索评分（0-100）</span>
            <input v-model.number="form.score" class="crm-input" type="number" min="0" max="100" aria-label="线索评分" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">预估金额（元）</span>
            <input v-model.number="form.estimatedAmount" class="crm-input" type="number" min="0" aria-label="预估金额" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">备注</span>
            <textarea v-model="form.remark" class="crm-textarea" aria-label="备注"></textarea>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button
          class="crm-btn copper"
          type="button"
          :disabled="submitting || !form.name.trim() || !form.contactName.trim()"
          @click="submit"
        >
          {{ submitting ? '保存中…' : (initial ? '保存修改' : '创建线索') }}
        </button>
      </footer>
    </div>
  </div>
</template>
