<script setup>
import { PERSONAS } from '../constants'

defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: 'analyst' },
  viewLabel: { type: String, default: '' },
  showPersona: { type: Boolean, default: false }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])
</script>

<template>
  <header class="bi-top">
    <div class="bi-brand">
      <div class="bi-brand-mark" aria-hidden="true">
        <span></span>
      </div>
      <div class="bi-brand-text">
        <span class="bi-brand-title">丰麟云数据 · 数据域</span>
        <span class="bi-brand-sub">FENGLIN CLOUD DATA · COCKPIT / ANALYTICS / GOVERNANCE</span>
      </div>
    </div>

    <div class="bi-top-right">
      <label v-if="showPersona" class="bi-persona-field">
        <span>视角</span>
        <select
          class="bi-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="bi-view-label">{{ viewLabel }}</span>
      <div class="bi-tenant">
        <span class="bi-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="bi-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="bi-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/bi/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="bi-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
