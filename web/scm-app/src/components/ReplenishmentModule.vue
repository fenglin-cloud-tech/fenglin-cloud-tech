<script setup>
import { computed, inject, onMounted, reactive, watch } from 'vue'
import ForecastView from './replenishment/ForecastView.vue'
import InventoryPolicyView from './replenishment/InventoryPolicyView.vue'
import ReplenishmentSuggestionView from './replenishment/ReplenishmentSuggestionView.vue'
import ShortageView from './replenishment/ShortageView.vue'
import { SCM_PERMISSIONS } from '../constants'
import { missingPermissionNotes } from '../permissions'

const props = defineProps({
  sub: { type: String, default: 'forecast' }
})

const ctx = inject('scm')
const client = ctx.client
const permissionSet = computed(() => ctx.permissionSet.value)

const forecasts = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', abcClass: 'ALL' },
  selectedId: ''
})

const policies = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', abcClass: 'ALL' }
})

const suggestions = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null,
  filters: { keyword: '', type: 'ALL', status: 'ALL' }
})

const shortages = reactive({
  items: [], total: 0, page: 1, size: 10, loading: false, error: '', summary: null, alerts: [],
  filters: { keyword: '', status: 'ALL' },
  selectedId: ''
})

const permissionNotes = computed(() => missingPermissionNotes(permissionSet.value, [
  SCM_PERMISSIONS.REPLENISH_WRITE,
  SCM_PERMISSIONS.REPLENISH_APPROVE
]))

function applyResult(target, data) {
  target.items = data.items || []
  target.total = data.total || 0
  target.page = data.page || target.page
  target.summary = data.summary || null
}

async function loadForecasts(page = forecasts.page) {
  forecasts.loading = true
  forecasts.error = ''
  try {
    applyResult(forecasts, await client.value.forecasts({ ...forecasts.filters, page, size: forecasts.size }))
    if (!forecasts.items.some(item => item.id === forecasts.selectedId)) {
      forecasts.selectedId = forecasts.items[0]?.id || ''
    }
  } catch (e) {
    forecasts.error = e.message || '需求预测加载失败'
  } finally {
    forecasts.loading = false
  }
}

async function loadPolicies(page = policies.page) {
  policies.loading = true
  policies.error = ''
  try {
    applyResult(policies, await client.value.inventoryPolicies({ ...policies.filters, page, size: policies.size }))
  } catch (e) {
    policies.error = e.message || '库存策略加载失败'
  } finally {
    policies.loading = false
  }
}

async function loadSuggestions(page = suggestions.page) {
  suggestions.loading = true
  suggestions.error = ''
  try {
    applyResult(suggestions, await client.value.replenishSuggestions({ ...suggestions.filters, page, size: suggestions.size }))
  } catch (e) {
    suggestions.error = e.message || '补货建议加载失败'
  } finally {
    suggestions.loading = false
  }
}

async function loadShortages(page = shortages.page) {
  shortages.loading = true
  shortages.error = ''
  try {
    const data = await client.value.shortages({ ...shortages.filters, page, size: shortages.size })
    applyResult(shortages, data)
    shortages.alerts = data.alerts || []
    if (!shortages.items.some(item => item.id === shortages.selectedId)) {
      shortages.selectedId = shortages.items[0]?.id || ''
    }
  } catch (e) {
    shortages.error = e.message || '缺料与齐套预警加载失败'
  } finally {
    shortages.loading = false
  }
}

function loadCurrent() {
  if (props.sub === 'forecast') {
    loadForecasts(1)
  } else if (props.sub === 'policy') {
    loadPolicies(1)
  } else if (props.sub === 'suggestions') {
    loadSuggestions(1)
  } else {
    loadShortages(1)
  }
}

async function onUpdatePolicy(policy, payload) {
  try {
    await client.value.updateInventoryPolicy(policy.id, payload)
    ctx.showToast(`「${policy.materialName}」库存策略已更新`)
    await loadPolicies(policies.page)
  } catch (e) {
    ctx.showToast(e.message || '库存策略更新失败')
  }
}

async function onApproveSuggestion(item) {
  try {
    await client.value.approveReplenishSuggestion(item.id)
    ctx.showToast(`建议 ${item.no} 已批准`)
    await loadSuggestions(suggestions.page)
  } catch (e) {
    ctx.showToast(e.message || '建议审批失败')
  }
}

async function onExecuteSuggestion(item) {
  try {
    await client.value.executeReplenishSuggestion(item.id)
    ctx.showToast(`建议 ${item.no} 已执行`)
    await loadSuggestions(suggestions.page)
  } catch (e) {
    ctx.showToast(e.message || '建议执行失败')
  }
}

async function onDismissSuggestion(item) {
  try {
    await client.value.dismissReplenishSuggestion(item.id, { reason: '当前周期暂不补货' })
    ctx.showToast(`建议 ${item.no} 已忽略`)
    await loadSuggestions(suggestions.page)
  } catch (e) {
    ctx.showToast(e.message || '建议忽略失败')
  }
}

async function onCreateSuggestion(payload) {
  try {
    const created = await client.value.createReplenishSuggestion(payload)
    ctx.showToast(`补货建议 ${created.no} 已生成`)
    await Promise.all([loadShortages(shortages.page), loadSuggestions(1)])
  } catch (e) {
    ctx.showToast(e.message || '补货建议生成失败')
  }
}

watch(() => props.sub, loadCurrent)

onMounted(loadCurrent)

defineExpose({ loadForecasts, loadPolicies })
</script>

<template>
  <section class="scm-module">
    <ForecastView
      v-if="sub === 'forecast'"
      :forecasts="forecasts"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(forecasts.filters, value); loadForecasts(1) }"
      @page-change="page => loadForecasts(page)"
      @size-change="size => { forecasts.size = size; loadForecasts(1) }"
      @select="id => { forecasts.selectedId = id }"
      @retry="loadForecasts(forecasts.page)"
    />

    <InventoryPolicyView
      v-else-if="sub === 'policy'"
      :policies="policies"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(policies.filters, value); loadPolicies(1) }"
      @page-change="page => loadPolicies(page)"
      @size-change="size => { policies.size = size; loadPolicies(1) }"
      @update="onUpdatePolicy"
      @retry="loadPolicies(policies.page)"
    />

    <ReplenishmentSuggestionView
      v-else-if="sub === 'suggestions'"
      :suggestions="suggestions"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(suggestions.filters, value); loadSuggestions(1) }"
      @page-change="page => loadSuggestions(page)"
      @size-change="size => { suggestions.size = size; loadSuggestions(1) }"
      @approve="onApproveSuggestion"
      @execute="onExecuteSuggestion"
      @dismiss="onDismissSuggestion"
      @retry="loadSuggestions(suggestions.page)"
    />

    <ShortageView
      v-else
      :shortages="shortages"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(shortages.filters, value); loadShortages(1) }"
      @page-change="page => loadShortages(page)"
      @size-change="size => { shortages.size = size; loadShortages(1) }"
      @select="id => { shortages.selectedId = id }"
      @create-suggestion="onCreateSuggestion"
      @retry="loadShortages(shortages.page)"
    />
  </section>
</template>
