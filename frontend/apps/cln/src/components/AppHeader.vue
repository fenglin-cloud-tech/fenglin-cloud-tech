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
  <header class="cln-top">
    <div class="cln-brand">
      <div class="cln-brand-mark" aria-hidden="true">医</div>
      <div class="cln-brand-text">
        <span class="cln-brand-title">丰麟云枢 · 医疗门诊</span>
        <span class="cln-brand-sub">FENGLIN CLOUD HUB · OUTPATIENT CARE</span>
      </div>
    </div>

    <div class="cln-top-right">
      <label v-if="showPersona" class="cln-field" style="gap: 0;">
        <select
          class="cln-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="cln-view-label">{{ viewLabel }}</span>
      <div class="cln-tenant">
        <span class="cln-tenant-name">{{ tenantName || '丰麟云创示范医疗集团' }}</span>
        <span class="cln-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="cln-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="cln-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
