<script setup>
import { PERSONAS } from '../constants'

defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: 'admin' },
  viewLabel: { type: String, default: '' },
  showPersona: { type: Boolean, default: false }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])
</script>

<template>
  <header class="pay-top">
    <div class="pay-brand">
      <div class="pay-brand-mark" aria-hidden="true">薪</div>
      <div class="pay-brand-text">
        <span class="pay-brand-title">丰麟云人力 · 薪酬与个税</span>
        <span class="pay-brand-sub">FENGLIN CLOUD PAYROLL · COMPENSATION &amp; TAX</span>
      </div>
    </div>

    <div class="pay-top-right">
      <label v-if="showPersona" class="pay-field" style="gap: 0;">
        <select
          class="pay-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="pay-view-label">{{ viewLabel }}</span>
      <div class="pay-tenant">
        <span class="pay-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="pay-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="pay-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/pay/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="pay-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
