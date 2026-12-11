<script setup lang="ts">
import type { Component } from 'vue'

withDefaults(
  defineProps<{
    label: string
    value: string | number
    hint?: string
    icon?: Component
    tone?: 'default' | 'success' | 'warning' | 'danger'
    loading?: boolean
  }>(),
  { tone: 'default', loading: false },
)
</script>

<template>
  <div class="portal-stat" :data-tone="tone">
    <div class="portal-stat__top">
      <span class="portal-stat__label">{{ label }}</span>
      <span v-if="icon" class="portal-stat__icon">
        <el-icon><component :is="icon" /></el-icon>
      </span>
    </div>
    <strong v-if="!loading" class="portal-stat__value">{{ value }}</strong>
    <span v-else class="portal-stat__value portal-stat__value--loading">加载中…</span>
    <span v-if="hint" class="portal-stat__hint">{{ hint }}</span>
  </div>
</template>

<style scoped>
.portal-stat {
  display: flex;
  flex-direction: column;
  min-height: 140px;
  padding: 18px 20px 16px;
  background: #fff;
  border: 1px solid rgba(224, 224, 224, 0.85);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
  transition:
    transform 0.2s ease,
    box-shadow 0.2s ease,
    border-color 0.2s ease;
}
.portal-stat:hover {
  transform: translateY(-2px);
  border-color: rgba(29, 117, 231, 0.4);
  box-shadow: 0 6px 16px rgba(0, 0, 0, 0.08);
}
.portal-stat__top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.portal-stat__label {
  padding-top: 2px;
  color: var(--fl-color-text-secondary);
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 0.02em;
}
.portal-stat__icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 8px;
  background: rgba(29, 117, 231, 0.1);
  color: var(--fl-color-primary);
  font-size: 20px;
  flex-shrink: 0;
}
.portal-stat__value {
  margin-top: 10px;
  color: var(--fl-color-text-primary);
  font-size: 28px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: -0.01em;
  font-variant-numeric: tabular-nums;
}
.portal-stat__value--loading {
  color: var(--fl-color-text-tertiary);
  font-size: 14px;
  font-weight: 400;
}
.portal-stat__hint {
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid #f0f0f0;
  color: var(--fl-color-text-tertiary);
  font-size: 12px;
  line-height: 1.5;
}
.portal-stat[data-tone='success'] .portal-stat__icon {
  background: #e9f8ef;
  color: #00a844;
}
.portal-stat[data-tone='warning'] .portal-stat__icon {
  background: #fff7e8;
  color: #d98400;
}
.portal-stat[data-tone='danger'] .portal-stat__icon {
  background: #fdeeed;
  color: #e33b30;
}
.portal-stat[data-tone='success'] .portal-stat__value {
  color: #00a844;
}
.portal-stat[data-tone='warning'] .portal-stat__value {
  color: #d98400;
}
.portal-stat[data-tone='danger'] .portal-stat__value {
  color: #e33b30;
}
</style>
