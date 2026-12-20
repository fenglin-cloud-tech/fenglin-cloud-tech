<script setup>
import { PERSONAS } from '../constants'

defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: 'manager' },
  viewLabel: { type: String, default: '' },
  showPersona: { type: Boolean, default: false }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])
</script>

<template>
  <header class="scm-top">
    <div class="scm-brand">
      <div class="scm-brand-mark" aria-hidden="true">链</div>
      <div class="scm-brand-text">
        <span class="scm-brand-title">丰麟云供应链 · 供应链管理</span>
        <span class="scm-brand-sub">FENGLIN CLOUD SUPPLY CHAIN · SOURCING / INVENTORY / LOGISTICS / REPLENISHMENT</span>
      </div>
    </div>

    <div class="scm-top-right">
      <label v-if="showPersona" class="scm-field" style="gap: 0;">
        <select
          class="scm-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="scm-view-label">{{ viewLabel }}</span>
      <div class="scm-tenant">
        <span class="scm-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="scm-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="scm-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/scm/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="scm-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
