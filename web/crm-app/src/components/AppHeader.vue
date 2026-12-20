<script setup>
import { PERSONAS } from '../constants'

defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: 'director' },
  viewLabel: { type: String, default: '' },
  showPersona: { type: Boolean, default: false }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])
</script>

<template>
  <header class="crm-top">
    <div class="crm-brand">
      <div class="crm-brand-mark" aria-hidden="true">麟</div>
      <div class="crm-brand-text">
        <span class="crm-brand-title">丰麟云客户 · 客户域</span>
        <span class="crm-brand-sub">FENGLIN CLOUD CRM · CUSTOMER / LEAD / QUOTE / ORDER / MEMBER / SERVICE / CHANNEL</span>
      </div>
    </div>

    <div class="crm-top-right">
      <label v-if="showPersona" class="crm-field" style="gap: 0;">
        <select
          class="crm-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="crm-view-label">{{ viewLabel }}</span>
      <div class="crm-tenant">
        <span class="crm-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="crm-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="crm-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/crm/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="crm-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
