<script setup>
import { computed, reactive, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { ASSET_STATUSES } from '../constants'
import { integer, currency } from '../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  categories: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  locations: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'view', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  categoryId: props.filters.categoryId || '',
  departmentId: props.filters.departmentId || '',
  locationId: props.filters.locationId || '',
  status: props.filters.status || 'ALL'
})

watch(
  () => props.filters,
  value => {
    form.keyword = value.keyword || ''
    form.categoryId = value.categoryId || ''
    form.departmentId = value.departmentId || ''
    form.locationId = value.locationId || ''
    form.status = value.status || 'ALL'
  },
  { deep: true }
)

const pageCount = computed(() => Math.max(1, Math.ceil(props.total / Math.max(1, props.size))))

const pageNumbers = computed(() => {
  const count = pageCount.value
  const current = props.page
  const numbers = new Set([1, count, current - 1, current, current + 1])
  return [...numbers].filter(item => item >= 1 && item <= count).sort((a, b) => a - b)
})

const rangeText = computed(() => {
  if (!props.total) {
    return '共 0 项'
  }
  const start = (props.page - 1) * props.size + 1
  const end = Math.min(props.total, props.page * props.size)
  return `第 ${start}-${end} 项 / 共 ${props.total} 项`
})

function search() {
  emit('search', {
    keyword: form.keyword.trim(),
    categoryId: form.categoryId,
    departmentId: form.departmentId,
    locationId: form.locationId,
    status: form.status
  })
}

function reset() {
  form.keyword = ''
  form.categoryId = ''
  form.departmentId = ''
  form.locationId = ''
  form.status = 'ALL'
  emit('reset')
}
</script>

<template>
  <section class="eam-toolbar">
    <div class="eam-filters">
      <label class="eam-field eam-search">
        <span class="eam-field-label">关键词</span>
        <input
          v-model="form.keyword"
          class="eam-input"
          type="search"
          placeholder="资产编号、名称、规格、使用人"
          aria-label="资产关键词"
          @keyup.enter="search"
        />
      </label>
      <label class="eam-field">
        <span class="eam-field-label">分类</span>
        <select v-model="form.categoryId" class="eam-select" aria-label="资产分类" @change="search">
          <option value="">全部分类</option>
          <option v-for="item in categories" :key="item.id" :value="item.id">{{ item.name }}</option>
        </select>
      </label>
      <label class="eam-field">
        <span class="eam-field-label">部门</span>
        <select v-model="form.departmentId" class="eam-select" aria-label="使用部门" @change="search">
          <option value="">全部部门</option>
          <option v-for="item in departments" :key="item.id" :value="item.id">{{ item.name }}</option>
        </select>
      </label>
      <label class="eam-field">
        <span class="eam-field-label">地点</span>
        <select v-model="form.locationId" class="eam-select" aria-label="存放地点" @change="search">
          <option value="">全部地点</option>
          <option v-for="item in locations" :key="item.id" :value="item.id">{{ item.name }}</option>
        </select>
      </label>
      <label class="eam-field">
        <span class="eam-field-label">状态</span>
        <select v-model="form.status" class="eam-select" aria-label="资产状态" @change="search">
          <option value="ALL">全部状态</option>
          <option v-for="item in ASSET_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </label>
    </div>
    <div class="eam-toolbar-right">
      <button class="eam-btn small ghost" type="button" @click="reset">重置</button>
      <button class="eam-btn small" type="button" @click="search">查询</button>
      <button v-if="canWrite" class="eam-btn small primary" type="button" @click="emit('create')">
        购置登记
      </button>
    </div>
  </section>

  <div class="eam-summary-line">
    <span>筛选结果 <strong>{{ integer(total) }}</strong> 项</span>
    <span v-if="summary">原值 <strong class="eam-num">{{ currency(summary.originalValue) }}</strong></span>
    <span v-if="summary">净值 <strong class="eam-num">{{ currency(summary.netValue) }}</strong></span>
    <span class="eam-muted">台账按资产编号升序</span>
  </div>

  <StatusState v-if="error" state="error" title="资产台账加载失败" :description="error" @retry="emit('retry')" />
  <StatusState v-else-if="loading && !items.length" state="loading" title="正在加载资产台账…" />
  <StatusState
    v-else-if="!loading && !items.length"
    state="empty"
    title="没有匹配的资产"
    description="调整筛选条件后重试，或点击「购置登记」新增固定资产。"
  />

  <template v-else>
    <div class="eam-table-wrap" :style="loading ? 'opacity: 0.62;' : ''">
      <table class="eam-table" aria-label="固定资产台账">
        <thead>
          <tr>
            <th style="width: 132px;">资产编号</th>
            <th>资产名称 / 规格</th>
            <th style="width: 92px;">分类</th>
            <th style="width: 168px;">部门 / 地点</th>
            <th style="width: 100px;">使用人</th>
            <th style="width: 82px;">状态</th>
            <th class="eam-cell-amount" style="width: 122px;">原值</th>
            <th class="eam-cell-amount" style="width: 122px;">净值</th>
            <th style="width: 62px;"></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id" class="is-clickable" @click="emit('view', item.id)">
            <td><span class="eam-cell-no">{{ item.assetNo }}</span></td>
            <td>
              <div class="eam-cell-main">
                <strong>{{ item.name }}</strong>
                <span class="eam-cell-sub">{{ item.spec || '—' }}</span>
              </div>
            </td>
            <td>{{ item.categoryName || '—' }}</td>
            <td>
              <div class="eam-cell-main">
                <span>{{ item.departmentName || '—' }}</span>
                <span class="eam-cell-sub">{{ item.locationName || '—' }}</span>
              </div>
            </td>
            <td>{{ item.userName || '—' }}</td>
            <td><StatusBadge :value="item.status" /></td>
            <td class="eam-cell-amount eam-num">{{ currency(item.originalValue) }}</td>
            <td class="eam-cell-amount eam-num">{{ currency(item.netValue) }}</td>
            <td class="eam-actions-cell">
              <button class="eam-link" type="button" @click.stop="emit('view', item.id)">详情</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div style="padding: 8px 12px; font-size: 11px; color: #85948f; border-top: 1px solid #eef1ee;">
        金额单位：人民币元 · 折旧口径：年限平均法 · 数据范围受租户与角色权限约束
      </div>
    </div>

    <div class="eam-pager">
      <span>{{ rangeText }}</span>
      <div class="eam-pager-btns">
        <button class="eam-page-btn" type="button" :disabled="page <= 1" @click="emit('page-change', page - 1)">
          上一页
        </button>
        <template v-for="(value, index) in pageNumbers" :key="value">
          <span v-if="index > 0 && value - pageNumbers[index - 1] > 1" class="eam-muted">…</span>
          <button
            class="eam-page-btn"
            :class="{ active: value === page }"
            type="button"
            @click="emit('page-change', value)"
          >
            {{ value }}
          </button>
        </template>
        <button
          class="eam-page-btn"
          type="button"
          :disabled="page >= pageCount"
          @click="emit('page-change', page + 1)"
        >
          下一页
        </button>
      </div>
    </div>
  </template>
</template>
