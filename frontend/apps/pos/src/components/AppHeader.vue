<script setup>
import { computed } from 'vue'
import { PERSONAS } from '../constants'

const props = defineProps({
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  mock: { type: Boolean, default: false },
  persona: { type: String, default: 'manager' },
  viewLabel: { type: String, default: '' },
  showPersona: { type: Boolean, default: false },
  stores: { type: Array, default: () => [] },
  storeId: { type: String, default: '' },
  loadingStores: { type: Boolean, default: false }
})

const emit = defineEmits(['toggle-mock', 'persona-change', 'store-change', 'reload-stores'])

const activeStores = computed(() => props.stores.filter(item => item.status === 'ACTIVE'))
</script>

<template>
  <header class="pos-top">
    <div class="pos-brand">
      <div class="pos-brand-mark" aria-hidden="true">麟</div>
      <div class="pos-brand-text">
        <span class="pos-brand-title">丰麟云枢 · 零售 POS</span>
        <span class="pos-brand-sub">FENGLIN CLOUD HUB · STORE / SHIFT / CHECKOUT / OMNI / INVENTORY</span>
      </div>
    </div>

    <div class="pos-top-right">
      <div class="pos-store-pick" :class="{ 'is-empty': !stores.length }">
        <span class="pos-store-label">营业门店</span>
        <select
          class="pos-store-select"
          :value="storeId"
          :disabled="loadingStores || !activeStores.length"
          aria-label="选择营业门店"
          @change="emit('store-change', $event.target.value)"
        >
          <option v-if="!activeStores.length" value="">暂无营业门店</option>
          <option v-for="store in activeStores" :key="store.id" :value="store.id">
            {{ store.name }} · {{ store.storeNo }}
          </option>
        </select>
        <button
          class="pos-icon-btn"
          type="button"
          title="刷新门店列表"
          aria-label="刷新门店列表"
          @click="emit('reload-stores')"
        >↻</button>
      </div>

      <label v-if="showPersona" class="pos-persona-wrap">
        <select
          class="pos-persona"
          :value="persona"
          aria-label="切换演示视角"
          @change="emit('persona-change', $event.target.value)"
        >
          <option v-for="item in PERSONAS" :key="item.key" :value="item.key">{{ item.label }}</option>
        </select>
      </label>
      <span v-if="viewLabel" class="pos-view-label">{{ viewLabel }}</span>

      <div class="pos-tenant">
        <span class="pos-tenant-name">{{ tenantName || '丰麟云创示范集团' }}</span>
        <span class="pos-tenant-user">{{ userName || '当前用户' }}</span>
      </div>

      <button
        class="pos-mode"
        :class="{ 'is-real': !mock }"
        type="button"
        :title="mock ? '当前为演示数据，点击切换到真实接口 /api/crm/**' : '当前为真实接口，点击切换到演示数据'"
        @click="emit('toggle-mock')"
      >
        <span class="pos-mode-dot" aria-hidden="true"></span>
        {{ mock ? '演示数据' : '真实接口' }}
      </button>
    </div>
  </header>
</template>
