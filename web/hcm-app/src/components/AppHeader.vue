<script setup>
import { computed } from 'vue'
import { PERSONAS } from '../constants'

const props = defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: true },
  persona: { type: String, default: 'hr' },
  showPersona: { type: Boolean, default: false },
  viewLabel: { type: String, default: '' },
  title: { type: String, default: '组织人事' },
  subtitle: { type: String, default: '组织架构 · 编制 · 员工全生命周期 · 通讯录' }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])

const personaOptions = computed(() => PERSONAS)
</script>

<template>
  <header class="hcm-top">
    <div class="hcm-brand">
      <span class="hcm-logo" aria-hidden="true">丰麟云人力</span>
      <div class="hcm-brand-text">
        <h2>{{ title }}</h2>
        <p>{{ subtitle }}</p>
      </div>
    </div>
    <div class="hcm-top-right">
      <span v-if="tenantName" class="hcm-tenant">{{ tenantName }}</span>
      <span v-if="viewLabel" class="hcm-view-label">{{ viewLabel }}</span>
      <span class="hcm-mode" :class="{ mock }">{{ mock ? '演示数据' : '真实接口' }}</span>
      <label v-if="showPersona" class="hcm-persona">
        <span>视角</span>
        <select
          :value="persona"
          aria-label="切换角色视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in personaOptions" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <button class="hcm-btn small ghost-dark" type="button" @click="emit('toggle-mock')">
        {{ mock ? '切换到真实接口' : '切换到演示数据' }}
      </button>
      <span v-if="userName" class="hcm-user">{{ userName }}</span>
    </div>
  </header>
</template>
