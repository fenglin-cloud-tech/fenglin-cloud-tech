<script setup>
import { computed } from 'vue'
import { PERSONAS } from '../constants'

const props = defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: true },
  persona: { type: String, default: 'chief' },
  showPersona: { type: Boolean, default: false },
  viewLabel: { type: String, default: '' },
  title: { type: String, default: '财务会计' },
  subtitle: { type: String, default: '会计科目 · 凭证处理 · 期间关账 · 法定报表' }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])

const personaOptions = computed(() => PERSONAS)
</script>

<template>
  <header class="fin-top">
    <div class="fin-brand">
      <span class="fin-logo" aria-hidden="true">丰麟云财务</span>
      <div class="fin-brand-text">
        <h2>{{ title }}</h2>
        <p>{{ subtitle }}</p>
      </div>
    </div>
    <div class="fin-top-right">
      <span v-if="tenantName" class="fin-tenant">{{ tenantName }}</span>
      <span v-if="viewLabel" class="fin-view-label">{{ viewLabel }}</span>
      <span class="fin-mode" :class="{ mock }">{{ mock ? '演示数据' : '真实接口' }}</span>
      <label v-if="showPersona" class="fin-persona">
        <span>视角</span>
        <select
          :value="persona"
          aria-label="切换角色视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in personaOptions" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <button class="fin-btn small ghost-dark" type="button" @click="emit('toggle-mock')">
        {{ mock ? '切换到真实接口' : '切换到演示数据' }}
      </button>
      <span v-if="userName" class="fin-user">{{ userName }}</span>
    </div>
  </header>
</template>
