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
  <header class="pm-top">
    <div class="pm-brand">
      <div class="pm-brand-mark" aria-hidden="true">麟</div>
      <div class="pm-brand-text">
        <span class="pm-brand-title">丰麟云项目 · 项目域</span>
        <span class="pm-brand-sub">FENGLIN CLOUD PM · INITIATION / PLANNING / EXECUTION / COST / REVENUE</span>
      </div>
    </div>

    <div class="pm-top-right">
      <label v-if="showPersona" class="pm-field" style="gap: 0;">
        <select
          class="pm-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="pm-view-label">{{ viewLabel }}</span>
      <div class="pm-tenant">
        <span class="pm-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="pm-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="pm-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/pm/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="pm-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
