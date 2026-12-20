<script setup>
import { reactive } from 'vue'
import { MEMBER_LEVELS } from '../../constants'

defineProps({
  submitting: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const form = reactive({
  name: '',
  description: '',
  owner: '',
  status: 'ACTIVE',
  levels: ['GOLD', 'PLATINUM'],
  tags: '',
  regions: '',
  minSpend: 0,
  lastActiveDays: 90
})

function toggleLevel(value) {
  if (form.levels.includes(value)) {
    form.levels = form.levels.filter(item => item !== value)
  } else {
    form.levels = [...form.levels, value]
  }
}

function submit() {
  if (!form.name.trim()) {
    return
  }
  emit('submit', {
    name: form.name,
    description: form.description,
    owner: form.owner,
    status: form.status,
    criteria: {
      levels: form.levels,
      tags: form.tags.split(/[,，]/).map(item => item.trim()).filter(Boolean),
      regions: form.regions.split(/[,，]/).map(item => item.trim()).filter(Boolean),
      minSpend: Number(form.minSpend || 0),
      lastActiveDays: Number(form.lastActiveDays || 0)
    }
  })
}
</script>

<template>
  <div class="crm-drawer-mask" role="presentation" @click.self="emit('close')">
    <div class="crm-modal" style="width: min(620px, 96vw);" role="dialog" aria-modal="true" aria-label="新建客群">
      <header class="crm-drawer-head">
        <div>
          <h2>新建客群分群</h2>
          <p class="crm-drawer-sub">按会员等级、标签、区域、累计消费与活跃天数组合圈选。</p>
        </div>
        <button class="crm-close" type="button" aria-label="关闭" @click="emit('close')">关闭</button>
      </header>

      <div class="crm-drawer-body">
        <div class="crm-form-grid">
          <label class="crm-field span-2">
            <span class="crm-field-label">客群名称 *</span>
            <input v-model="form.name" class="crm-input" aria-label="客群名称" />
          </label>
          <label class="crm-field span-2">
            <span class="crm-field-label">客群描述</span>
            <textarea v-model="form.description" class="crm-textarea" aria-label="客群描述"></textarea>
          </label>
          <div class="crm-field span-2">
            <span class="crm-field-label">会员等级</span>
            <div class="crm-tags">
              <button
                v-for="item in MEMBER_LEVELS"
                :key="item.value"
                class="crm-btn small"
                :class="{ primary: form.levels.includes(item.value) }"
                type="button"
                @click="toggleLevel(item.value)"
              >
                {{ item.label }}
              </button>
            </div>
          </div>
          <label class="crm-field">
            <span class="crm-field-label">会员标签</span>
            <input v-model="form.tags" class="crm-input" placeholder="逗号分隔，如：高复购，母婴" aria-label="会员标签" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">所在区域</span>
            <input v-model="form.regions" class="crm-input" placeholder="逗号分隔，如：华东，华南" aria-label="所在区域" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">累计消费 ≥（元）</span>
            <input v-model.number="form.minSpend" class="crm-input" type="number" min="0" aria-label="最低累计消费" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">近 N 天活跃</span>
            <input v-model.number="form.lastActiveDays" class="crm-input" type="number" min="0" aria-label="活跃天数" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">负责人</span>
            <input v-model="form.owner" class="crm-input" aria-label="负责人" />
          </label>
          <label class="crm-field">
            <span class="crm-field-label">客群状态</span>
            <select v-model="form.status" class="crm-select" aria-label="客群状态">
              <option value="ACTIVE">启用中</option>
              <option value="DRAFT">草稿</option>
            </select>
          </label>
        </div>
        <p v-if="error" class="crm-error">{{ error }}</p>
      </div>

      <footer class="crm-drawer-foot">
        <button class="crm-btn" type="button" @click="emit('close')">取消</button>
        <button class="crm-btn copper" type="button" :disabled="submitting || !form.name.trim()" @click="submit">
          {{ submitting ? '保存中…' : '创建客群' }}
        </button>
      </footer>
    </div>
  </div>
</template>
