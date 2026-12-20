<script setup>
import StatusState from '../StatusState.vue'
import { DASHBOARD_DOMAINS, DASHBOARD_STATUSES } from '../../constants'
import { formatDateTime, formatRelative } from '../../format'

defineProps({
  dashboards: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  keyword: { type: String, default: '' },
  status: { type: String, default: 'ALL' },
  domain: { type: String, default: 'ALL' },
  total: { type: Number, default: 0 }
})

const emit = defineEmits(['update:keyword', 'update:status', 'update:domain', 'search', 'reset', 'open', 'retry'])

function onKeyword(event) {
  emit('update:keyword', event.target.value)
}
</script>

<template>
  <section class="bi-dashboard-list">
    <div class="bi-toolbar bi-panel">
      <div class="bi-search">
        <input
          :value="keyword"
          type="search"
          placeholder="搜索驾驶舱名称、编码、负责人"
          aria-label="搜索驾驶舱"
          @input="onKeyword"
          @keyup.enter="emit('search')"
        />
        <button class="bi-btn primary" type="button" @click="emit('search')">搜索</button>
      </div>
      <div class="bi-toolbar-filters">
        <label class="bi-field">
          <span>状态</span>
          <select :value="status" @change="emit('update:status', $event.target.value)">
            <option v-for="item in DASHBOARD_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="bi-field">
          <span>业务域</span>
          <select :value="domain" @change="emit('update:domain', $event.target.value)">
            <option v-for="item in DASHBOARD_DOMAINS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="bi-btn ghost" type="button" @click="emit('reset')">重置</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载驾驶舱清单…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="驾驶舱清单加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!dashboards.length"
      state="empty"
      title="没有匹配的驾驶舱"
      description="尝试调整关键词或业务域筛选；也可以清空条件查看全部驾驶舱。"
    >
      <template #action>
        <button class="bi-btn" type="button" @click="emit('reset')">清空筛选</button>
      </template>
    </StatusState>

    <template v-else>
      <div class="bi-list-meta">
        <span>共 <strong class="bi-num">{{ total || dashboards.length }}</strong> 个驾驶舱</span>
        <span class="bi-muted">状态、业务域与负责人由指标治理体系统一维护</span>
      </div>
      <div class="bi-dashboard-grid">
        <button
          v-for="(dashboard, index) in dashboards"
          :key="dashboard.id"
          class="bi-dashboard-card"
          type="button"
          :style="{ animationDelay: `${index * 45}ms` }"
          @click="emit('open', dashboard)"
        >
          <header>
            <span class="bi-card-code bi-num">{{ dashboard.code || dashboard.id }}</span>
            <span class="bi-badge" :class="dashboard.status === 'PUBLISHED' ? 'is-ok' : 'is-warn'">
              {{ dashboard.status === 'PUBLISHED' ? '已发布' : '草稿' }}
            </span>
          </header>
          <h3>{{ dashboard.name }}</h3>
          <p class="bi-card-desc">{{ dashboard.description }}</p>
          <div class="bi-card-facts">
            <span><strong class="bi-num">{{ dashboard.kpiCount }}</strong> 个 KPI</span>
            <span><strong class="bi-num">{{ dashboard.chartCount }}</strong> 张图表</span>
            <span>{{ dashboard.domain }}</span>
          </div>
          <footer>
            <span class="bi-owner">
              <i aria-hidden="true">{{ String(dashboard.owner || '—').charAt(0) }}</i>
              {{ dashboard.owner || '未指定' }} · {{ dashboard.ownerDept || '—' }}
            </span>
            <span class="bi-muted" :title="formatDateTime(dashboard.refreshAt)">
              刷新 {{ formatRelative(dashboard.refreshAt) }}
            </span>
          </footer>
        </button>
      </div>
    </template>
  </section>
</template>
