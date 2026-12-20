<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import { session } from '../store'

const props = defineProps({
  modelValue: { type: String, default: '' },
  loading: { type: Boolean, default: false }
})

const emit = defineEmits(['update:modelValue', 'change', 'refresh'])

const tenants = ref([])
const error = ref('')

const selected = computed(() =>
  tenants.value.find(tenant => tenant.tenantId === props.modelValue) || null
)

async function load() {
  error.value = ''
  try {
    tenants.value = (await api.tenants(session.token)) || []
    if (!props.modelValue && tenants.value.length) {
      emit('update:modelValue', tenants.value[0].tenantId)
      emit('change', tenants.value[0].tenantId)
    }
  } catch (e) {
    error.value = e.message || '租户列表加载失败'
  }
}

function change(event) {
  emit('update:modelValue', event.target.value)
  emit('change', event.target.value)
}

onMounted(load)
</script>

<template>
  <section class="card tenant-bar">
    <div class="tenant-bar-main">
      <label class="tenant-bar-label" for="billing-tenant">租户</label>
      <select id="billing-tenant" :value="modelValue" @change="change">
        <option v-for="tenant in tenants" :key="tenant.tenantId" :value="tenant.tenantId">
          {{ tenant.tenantName }}（{{ tenant.tenantCode }}）
        </option>
      </select>
      <template v-if="selected">
        <span class="pill" :class="{ gray: selected.status !== 'ACTIVE' }">{{ selected.status }}</span>
        <span class="muted tenant-meta">套餐 {{ selected.planCode }}</span>
        <span class="muted tenant-meta">席位 {{ selected.seatQuota }}</span>
        <span class="muted tenant-meta">隔离 L{{ selected.isolationLevel }}</span>
      </template>
    </div>
    <div class="tenant-bar-actions">
      <span v-if="error" class="error">{{ error }}</span>
      <button class="btn" type="button" :disabled="loading" @click="emit('refresh')">
        {{ loading ? '刷新中…' : '刷新' }}
      </button>
    </div>
  </section>
</template>
