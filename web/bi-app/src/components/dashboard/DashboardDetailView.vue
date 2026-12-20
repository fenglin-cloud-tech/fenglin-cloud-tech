<script setup>
import { reactive, watch } from 'vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import KpiCard from '../KpiCard.vue'
import LineChart from '../charts/LineChart.vue'
import BarChart from '../charts/BarChart.vue'
import DonutChart from '../charts/DonutChart.vue'
import { formatCurrency, formatDateTime, formatNumber, formatPercent } from '../../format'

const props = defineProps({
  detail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  busy: { type: String, default: '' },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['back', 'refresh', 'publish', 'apply', 'retry'])

const filters = reactive({ period: '2026-12', org: '集团', region: '全部' })

watch(() => props.detail?.appliedFilters, value => {
  if (value) {
    filters.period = value.period
    filters.org = value.org
    filters.region = value.region
  }
}, { immediate: true })

function applyFilters() {
  emit('apply', { ...filters })
}

function resetFilters() {
  const options = props.detail?.filterOptions || {}
  filters.period = options.periods?.[0] || '2026-12'
  filters.org = options.orgs?.[0] || '集团'
  filters.region = options.regions?.[0] || '全部'
  emit('apply', { ...filters })
}

function cellValue(row, column) {
  const value = row[column.key]
  if (column.format === 'currency') {
    return formatCurrency(value)
  }
  if (column.format === 'percent') {
    return formatPercent(value)
  }
  if (column.format === 'number') {
    return formatNumber(value)
  }
  return value ?? '—'
}

function actionTitle(action, fallback) {
  if (!action) {
    return fallback
  }
  return action.allowed ? fallback : action.reason
}
</script>

<template>
  <section class="bi-dashboard-detail">
    <StatusState v-if="loading && !detail" state="loading" title="正在加载驾驶舱数据…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="驾驶舱加载失败"
      :description="error"
      @retry="emit('retry')"
    />

    <template v-else-if="detail">
      <header class="bi-detail-head">
        <div class="bi-detail-title">
          <button class="bi-back" type="button" @click="emit('back')">← 返回列表</button>
          <div class="bi-detail-title-row">
            <h2>{{ detail.name }}</h2>
            <span class="bi-badge" :class="detail.status === 'PUBLISHED' ? 'is-ok' : 'is-warn'">
              {{ detail.status === 'PUBLISHED' ? '已发布' : '草稿' }}
            </span>
            <span class="bi-badge is-quiet">{{ detail.domain }}</span>
          </div>
          <p class="bi-muted">{{ detail.description }}</p>
          <div class="bi-detail-meta">
            <span class="bi-num">{{ detail.code }}</span>
            <span>负责人 {{ detail.owner }} · {{ detail.ownerDept }}</span>
            <span>刷新 {{ formatDateTime(detail.refreshAt) }}</span>
            <span>{{ detail.cadence }}</span>
          </div>
        </div>
        <div class="bi-detail-actions">
          <button
            v-if="actions.refresh?.visible !== false"
            class="bi-btn"
            type="button"
            :disabled="!actions.refresh?.allowed || busy === 'refresh'"
            :title="actionTitle(actions.refresh, '刷新驾驶舱数据')"
            @click="emit('refresh')"
          >
            {{ busy === 'refresh' ? '刷新中…' : '刷新数据' }}
          </button>
          <button
            v-if="actions.publish?.visible"
            class="bi-btn primary"
            type="button"
            :disabled="!actions.publish.allowed || busy === 'publish'"
            :title="actionTitle(actions.publish, '发布驾驶舱')"
            @click="emit('publish')"
          >
            {{ busy === 'publish' ? '发布中…' : '发布驾驶舱' }}
          </button>
        </div>
      </header>

      <PermissionNote
        :notes="permissionNotes"
        title="驾驶舱操作受限"
        description="刷新与发布入口已按权限隐藏或禁用："
      />

      <div class="bi-filterbar bi-panel">
        <label class="bi-field">
          <span>期间</span>
          <select v-model="filters.period">
            <option v-for="item in detail.filterOptions?.periods || []" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="bi-field">
          <span>组织</span>
          <select v-model="filters.org">
            <option v-for="item in detail.filterOptions?.orgs || []" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="bi-field">
          <span>区域</span>
          <select v-model="filters.region">
            <option v-for="item in detail.filterOptions?.regions || []" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <div class="bi-filter-actions">
          <button class="bi-btn primary" type="button" :disabled="loading" @click="applyFilters">
            {{ loading ? '查询中…' : '应用筛选' }}
          </button>
          <button class="bi-btn ghost" type="button" :disabled="loading" @click="resetFilters">重置</button>
          <span v-if="detail.filtersActive" class="bi-filter-tag">已应用筛选</span>
        </div>
      </div>

      <div class="bi-kpi-grid" :class="{ 'is-six': detail.kpis.length > 4 }">
        <KpiCard
          v-for="(kpi, index) in detail.kpis"
          :key="kpi.key"
          :kpi="kpi"
          :index="index"
        />
      </div>

      <div class="bi-chart-grid">
        <article class="bi-panel bi-chart-card is-wide">
          <header class="bi-panel-head">
            <div>
              <h3>{{ detail.trend.title }}</h3>
              <p>{{ detail.trend.subtitle }}</p>
            </div>
            <span class="bi-badge is-quiet">趋势</span>
          </header>
          <LineChart :labels="detail.trend.labels" :series="detail.trend.series" />
        </article>

        <article class="bi-panel bi-chart-card">
          <header class="bi-panel-head">
            <div>
              <h3>{{ detail.bar.title }}</h3>
              <p>{{ detail.bar.subtitle }}</p>
            </div>
          </header>
          <BarChart :items="detail.bar.items" />
        </article>

        <article class="bi-panel bi-chart-card">
          <header class="bi-panel-head">
            <div>
              <h3>{{ detail.donut.title }}</h3>
              <p>{{ detail.donut.subtitle }}</p>
            </div>
          </header>
          <DonutChart :items="detail.donut.items" />
        </article>

        <article class="bi-panel bi-chart-card is-wide">
          <header class="bi-panel-head">
            <div>
              <h3>{{ detail.table.title }}</h3>
              <p>{{ detail.table.subtitle }}</p>
            </div>
            <span class="bi-badge is-quiet">{{ detail.table.rows.length }} 行</span>
          </header>
          <div class="bi-table-wrap">
            <table class="bi-table">
              <thead>
                <tr>
                  <th v-for="column in detail.table.columns" :key="column.key">{{ column.label }}</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, index) in detail.table.rows" :key="index">
                  <td v-for="column in detail.table.columns" :key="column.key" :class="{ 'bi-num': column.format !== 'text' }">
                    {{ cellValue(row, column) }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </article>

        <aside class="bi-panel bi-insight is-wide">
          <header class="bi-panel-head">
            <div>
              <h3>经营提示</h3>
              <p>基于当前筛选口径自动生成</p>
            </div>
          </header>
          <ul>
            <li v-for="item in detail.insight" :key="item">{{ item }}</li>
          </ul>
        </aside>
      </div>
    </template>
  </section>
</template>
