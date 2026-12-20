<script setup>
import { computed } from 'vue'
import { formatDateTime, formatNumber } from '../../format'

const props = defineProps({
  datasets: { type: Array, default: () => [] },
  dataset: { type: Object, default: null },
  query: { type: Object, required: true },
  running: { type: Boolean, default: false }
})

const emit = defineEmits(['update:dataset', 'update:query', 'run'])

const OPERATORS = [
  { value: 'EQ', label: '等于' },
  { value: 'NE', label: '不等于' },
  { value: 'GT', label: '大于' },
  { value: 'GTE', label: '大于等于' },
  { value: 'LT', label: '小于' },
  { value: 'LTE', label: '小于等于' },
  { value: 'CONTAINS', label: '包含' }
]

const fields = computed(() => [
  ...(props.dataset?.dimensions || []).map(item => ({ ...item, type: 'dimension' })),
  ...(props.dataset?.measures || []).map(item => ({ ...item, type: 'measure' }))
])

const sortField = computed(() => props.query.sorts?.[0]?.field || '')
const sortDirection = computed(() => props.query.sorts?.[0]?.direction || 'desc')

const canRun = computed(() => Boolean(props.dataset) && props.query.measures.length > 0 && !props.running)

function patch(changes) {
  emit('update:query', { ...props.query, ...changes })
}

function toggleDimension(key) {
  const dimensions = props.query.dimensions.includes(key)
    ? props.query.dimensions.filter(item => item !== key)
    : [...props.query.dimensions, key]
  patch({ dimensions })
}

function toggleMeasure(key) {
  const measures = props.query.measures.includes(key)
    ? props.query.measures.filter(item => item !== key)
    : [...props.query.measures, key]
  patch({ measures })
}

function addFilter() {
  const field = fields.value[0]?.key || ''
  patch({
    filters: [...props.query.filters, { field, operator: 'EQ', value: '' }]
  })
}

function updateFilter(index, key, value) {
  const filters = props.query.filters.map((item, position) =>
    (position === index ? { ...item, [key]: value } : item))
  patch({ filters })
}

function removeFilter(index) {
  patch({ filters: props.query.filters.filter((_, position) => position !== index) })
}

function updateSort(field) {
  patch({ sorts: field ? [{ field, direction: sortDirection.value }] : [] })
}

function updateDirection(direction) {
  if (!sortField.value) {
    return
  }
  patch({ sorts: [{ field: sortField.value, direction }] })
}

function updateLimit(event) {
  const value = Math.max(1, Math.min(500, Number(event.target.value) || 100))
  patch({ limit: value })
}

function resetQuery() {
  emit('update:query', {
    dimensions: [],
    measures: [],
    filters: [],
    sorts: [],
    limit: 100
  })
}
</script>

<template>
  <div class="bi-query">
    <section class="bi-panel bi-dataset-panel">
      <div class="bi-dataset-select">
        <label class="bi-field">
          <span>数据集</span>
          <select
            :value="dataset?.id || ''"
            aria-label="选择数据集"
            @change="emit('update:dataset', $event.target.value)"
          >
            <option v-for="item in datasets" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <div v-if="dataset" class="bi-dataset-meta">
          <span class="bi-badge is-quiet">{{ dataset.domain }}</span>
          <span class="bi-num">{{ formatNumber(dataset.rowCount) }} 行</span>
          <span>{{ dataset.owner }}</span>
          <span>更新 {{ formatDateTime(dataset.updatedAt) }}</span>
        </div>
      </div>
      <p v-if="dataset" class="bi-dataset-desc">{{ dataset.description }}</p>
    </section>

    <div class="bi-query-grid">
      <section class="bi-panel bi-field-panel">
        <header class="bi-panel-head">
          <div>
            <h3>字段</h3>
            <p>选择分析维度与度量，度量至少选择一项</p>
          </div>
        </header>
        <div class="bi-field-group">
          <h4>维度 <span>{{ query.dimensions.length }}</span></h4>
          <div class="bi-chip-list">
            <button
              v-for="item in dataset?.dimensions || []"
              :key="item.key"
              class="bi-chip"
              :class="{ active: query.dimensions.includes(item.key) }"
              type="button"
              :aria-pressed="query.dimensions.includes(item.key)"
              @click="toggleDimension(item.key)"
            >
              {{ item.label }}
            </button>
          </div>
        </div>
        <div class="bi-field-group">
          <h4>度量 <span>{{ query.measures.length }}</span></h4>
          <div class="bi-chip-list">
            <button
              v-for="item in dataset?.measures || []"
              :key="item.key"
              class="bi-chip is-measure"
              :class="{ active: query.measures.includes(item.key) }"
              type="button"
              :aria-pressed="query.measures.includes(item.key)"
              @click="toggleMeasure(item.key)"
            >
              {{ item.label }}
              <em>{{ item.aggregation === 'AVG' ? '平均' : '求和' }}</em>
            </button>
          </div>
        </div>
      </section>

      <section class="bi-panel bi-setting-panel">
        <header class="bi-panel-head">
          <div>
            <h3>查询设置</h3>
            <p>筛选、排序与结果行数</p>
          </div>
          <button class="bi-btn small ghost" type="button" @click="addFilter">+ 筛选条件</button>
        </header>

        <div class="bi-filter-list">
          <div v-if="!query.filters.length" class="bi-muted bi-filter-empty">
            未设置筛选条件，将扫描数据集全部明细。
          </div>
          <div v-for="(filter, index) in query.filters" :key="index" class="bi-filter-row">
            <select
              :value="filter.field"
              aria-label="筛选字段"
              @change="updateFilter(index, 'field', $event.target.value)"
            >
              <option v-for="item in fields" :key="item.key" :value="item.key">{{ item.label }}</option>
            </select>
            <select
              :value="filter.operator"
              aria-label="筛选操作符"
              @change="updateFilter(index, 'operator', $event.target.value)"
            >
              <option v-for="item in OPERATORS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
            <input
              :value="filter.value"
              type="text"
              placeholder="筛选值"
              aria-label="筛选值"
              @input="updateFilter(index, 'value', $event.target.value)"
            />
            <button class="bi-icon-btn" type="button" title="删除条件" aria-label="删除条件" @click="removeFilter(index)">×</button>
          </div>
        </div>

        <div class="bi-sort-row">
          <label class="bi-field">
            <span>排序字段</span>
            <select :value="sortField" @change="updateSort($event.target.value)">
              <option value="">不排序</option>
              <option v-for="item in fields.filter(field => query.dimensions.includes(field.key) || query.measures.includes(field.key))" :key="item.key" :value="item.key">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label class="bi-field">
            <span>方向</span>
            <select :value="sortDirection" :disabled="!sortField" @change="updateDirection($event.target.value)">
              <option value="desc">降序</option>
              <option value="asc">升序</option>
            </select>
          </label>
          <label class="bi-field">
            <span>返回行数</span>
            <input :value="query.limit" type="number" min="1" max="500" @input="updateLimit" />
          </label>
        </div>

        <div class="bi-query-actions">
          <button class="bi-btn primary" type="button" :disabled="!canRun" @click="emit('run')">
            {{ running ? '查询中…' : '运行查询' }}
          </button>
          <button class="bi-btn ghost" type="button" :disabled="running" @click="resetQuery">重置条件</button>
          <span v-if="!query.measures.length" class="bi-warn-text">请至少选择一个度量</span>
        </div>
      </section>
    </div>
  </div>
</template>
