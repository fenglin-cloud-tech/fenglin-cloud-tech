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
  <header class="eam-top">
    <div class="eam-brand">
      <div class="eam-brand-mark" aria-hidden="true">资</div>
      <div class="eam-brand-text">
        <span class="eam-brand-title">丰麟云资产 · 固定资产</span>
        <span class="eam-brand-sub">FENGLIN CLOUD EAM · FIXED ASSET LEDGER</span>
      </div>
    </div>

    <div class="eam-top-right">
      <label v-if="showPersona" class="eam-field" style="gap: 0;">
        <select
          class="eam-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="eam-tenant-user" style="color: #c7d6d2;">{{ viewLabel }}</span>
      <div class="eam-tenant">
        <span class="eam-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="eam-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="eam-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/eam/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="eam-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
