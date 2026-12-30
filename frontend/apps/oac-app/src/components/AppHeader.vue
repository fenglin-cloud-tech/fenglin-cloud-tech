<script setup>
import { PERSONAS } from '../constants'

defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: 'admin' },
  viewLabel: { type: String, default: '' },
  showPersona: { type: Boolean, default: false },
  unread: { type: Number, default: 0 }
})

const emit = defineEmits(['toggle-mock', 'persona-change'])
</script>

<template>
  <header class="oac-top">
    <div class="oac-brand">
      <div class="oac-brand-mark" aria-hidden="true">协</div>
      <div class="oac-brand-text">
        <span class="oac-brand-title">丰麟云协同 · 协同办公</span>
        <span class="oac-brand-sub">FENGLIN CLOUD COLLABORATION · WORKSPACE</span>
      </div>
    </div>

    <div class="oac-top-right">
      <span v-if="unread" class="oac-unread-pill" :title="`${unread} 条未读公告`">
        未读 {{ unread }}
      </span>
      <label v-if="showPersona" class="oac-field" style="gap: 0;">
        <select
          class="oac-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel && !showPersona" class="oac-view-label">{{ viewLabel }}</span>
      <div class="oac-tenant">
        <span class="oac-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="oac-tenant-user">{{ userName || '当前用户' }}</span>
      </div>
      <button
        class="oac-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/oac/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="oac-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
