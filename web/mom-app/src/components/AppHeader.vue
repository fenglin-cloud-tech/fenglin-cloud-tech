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
  <header class="mom-top">
    <div class="mom-brand">
      <div class="mom-brand-mark" aria-hidden="true">麟</div>
      <div class="mom-brand-text">
        <span class="mom-brand-title">丰麟云制造 · 工艺 / 计划 / 执行 / 质量 / 设备</span>
        <span class="mom-brand-sub">FENGLIN CLOUD MOM · BOM / PLANNING / EXECUTION / QUALITY / EQUIPMENT &amp; TPM</span>
      </div>
    </div>

    <div class="mom-top-right">
      <label v-if="showPersona" class="mom-persona-label">
        <span class="mom-sr-only">切换演示视角</span>
        <select
          class="mom-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="mom-view-label">{{ viewLabel }}</span>
      <div class="mom-tenant">
        <span class="mom-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="mom-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="mom-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/mom/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="mom-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
