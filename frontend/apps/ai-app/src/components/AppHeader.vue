<script setup>
import { PERSONAS } from '../constants'

defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: 'analyst' },
  showPersona: { type: Boolean, default: false }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])
</script>

<template>
  <header class="ai-top">
    <div class="ai-brand">
      <div class="ai-brand-mark" aria-hidden="true">
        <span></span>
        <span></span>
      </div>
      <div class="ai-brand-text">
        <span class="ai-brand-title">丰麟云智能</span>
        <span class="ai-brand-sub">FENGLIN CLOUD INTELLIGENCE · FORECAST / RISK / AUDIT / ASSISTANT</span>
      </div>
    </div>

    <div class="ai-top-right">
      <label v-if="showPersona" class="ai-persona-field">
        <span>视角</span>
        <select
          class="ai-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <div class="ai-tenant">
        <span class="ai-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="ai-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="ai-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/ai/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="ai-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
