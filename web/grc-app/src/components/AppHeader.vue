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
  <header class="grc-top">
    <div class="grc-brand">
      <div class="grc-brand-mark" aria-hidden="true">约</div>
      <div class="grc-brand-text">
        <span class="grc-brand-title">丰麟云合同 · 治理与合规</span>
        <span class="grc-brand-sub">FENGLIN CLOUD GRC · CONTRACT / LEGAL / AUDIT</span>
      </div>
    </div>

    <div class="grc-top-right">
      <label v-if="showPersona" class="grc-field" style="gap: 0;">
        <select
          class="grc-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="grc-tenant-user" style="color: #b9cbd6;">{{ viewLabel }}</span>
      <div class="grc-tenant">
        <span class="grc-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="grc-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="grc-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/grc/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="grc-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
