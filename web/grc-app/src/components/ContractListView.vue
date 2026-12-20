<script setup>
import { computed, reactive, watch } from 'vue'
import StatusState from './StatusState.vue'
import StatusBadge from './StatusBadge.vue'
import { CONTRACT_STATUSES, CONTRACT_TYPES } from '../constants'
import { currency, dateText, dayText, daysUntil, integer } from '../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  counterparties: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'view', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  type: props.filters.type || 'ALL',
  status: props.filters.status || 'ALL',
  counterpartyId: props.filters.counterpartyId || '',
  owner: props.filters.owner || '',
  expireFrom: props.filters.expireFrom || '',
  expireTo: props.filters.expireTo || ''
})

watch(
  () => props.filters,
  value => {
    form.keyword = value.keyword || ''
    form.type = value.type || 'ALL'
    form.status = value.status || 'ALL'
    form.counterpartyId = value.counterpartyId || ''
    form.owner = value.owner || ''
    form.expireFrom = value.expireFrom || ''
    form.expireTo = value.expireTo || ''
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
    return '共 0 份'
  }
  const start = (props.page - 1) * props.size + 1
  const end = Math.min(props.total, props.page * props.size)
  return `第 ${start}-${end} 项 / 共 ${props.total} 份`
})

function search() {
  emit('search', {
    keyword: form.keyword.trim(),
    type: form.type,
    status: form.status,
    counterpartyId: form.counterpartyId,
    owner: form.owner.trim(),
    expireFrom: form.expireFrom,
    expireTo: form.expireTo
  })
}

function reset() {
  form.keyword = ''
  form.type = 'ALL'
  form.status = 'ALL'
  form.counterpartyId = ''
  form.owner = ''
  form.expireFrom = ''
  form.expireTo = ''
  emit('reset')
}

function expiryTone(item) {
  if (item.status !== 'ACTIVE') {
    return ''
  }
  const days = daysUntil(item.expireDate)
  if (days === null) {
    return ''
  }
  if (days < 0) {
    return 'is-overdue'
  }
  return days <= 7 ? 'is-urgent' : days <= 30 ? 'is-soon' : ''
}
</script>

<template>
  <section class="grc-toolbar">
    <div class="grc-toolbar-stack">
      <div class="grc-filter-row grc-filter-grid">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="grc-input"
            type="search"
            placeholder="合同编号、名称、相对方、负责人"
            aria-label="合同关键词"
            @keyup.enter="search"
          />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">合同类型</span>
          <select v-model="form.type" class="grc-select" aria-label="合同类型" @change="search">
            <option value="ALL">全部类型</option>
            <option v-for="item in CONTRACT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">合同状态</span>
          <select v-model="form.status" class="grc-select" aria-label="合同状态" @change="search">
            <option value="ALL">全部状态</option>
            <option v-for="item in CONTRACT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">相对方</span>
          <select v-model="form.counterpartyId" class="grc-select" aria-label="相对方" @change="search">
            <option value="">全部相对方</option>
            <option v-for="item in counterparties" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <label class="grc-field grc-field-sm">
          <span class="grc-field-label">负责人</span>
          <input
            v-model="form.owner"
            class="grc-input"
            type="text"
            placeholder="姓名"
            aria-label="合同负责人"
            @keyup.enter="search"
          />
        </label>
      </div>
      <div class="grc-filter-row">
        <label class="grc-field">
          <span class="grc-field-label">到期日范围</span>
          <span class="grc-expire-range">
            <input v-model="form.expireFrom" class="grc-input" type="date" aria-label="到期日起" />
            <span class="grc-muted">—</span>
            <input v-model="form.expireTo" class="grc-input" type="date" aria-label="到期日止" />
          </span>
        </label>
        <div class="grc-toolbar-right">
          <button class="grc-btn small ghost" type="button" @click="reset">重置</button>
          <button class="grc-btn small" type="button" @click="search">查询</button>
          <button v-if="canWrite" class="grc-btn small primary" type="button" @click="emit('create')">
            起草合同
          </button>
        </div>
      </div>
    </div>
  </section>

  <div class="grc-summary-line">
    <span>筛选结果 <strong>{{ integer(total) }}</strong> 份</span>
    <span v-if="summary">合同金额 <strong class="grc-num">{{ currency(summary.amount) }}</strong></span>
    <span class="grc-muted">按最近更新时间倒序 · 到期日按合同有效期口径</span>
  </div>

  <StatusState v-if="error" state="error" title="合同列表加载失败" :description="error" @retry="emit('retry')" />
  <StatusState v-else-if="loading && !items.length" state="loading" title="正在加载合同列表…" />
  <StatusState
    v-else-if="!loading && !items.length"
    state="empty"
    title="没有匹配的合同"
    description="调整筛选条件后重试，或点击「起草合同」发起新的合同审批。"
  />
  <template v-else>
    <div class="grc-table-wrap" :style="loading ? 'opacity: 0.62;' : ''">
      <table class="grc-table" aria-label="合同列表">
        <thead>
          <tr>
            <th style="width: 148px;">合同编号</th>
            <th>合同名称</th>
            <th style="width: 96px;">类型</th>
            <th style="width: 92px;">状态</th>
            <th style="width: 190px;">相对方</th>
            <th style="width: 136px;">负责人 / 部门</th>
            <th class="grc-cell-amount" style="width: 132px;">合同金额</th>
            <th style="width: 126px;">到期日</th>
            <th style="width: 62px;"></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.id" class="is-clickable" @click="emit('view', item.id)">
            <td><span class="grc-cell-no">{{ item.contractNo }}</span></td>
            <td>
              <div class="grc-cell-main grc-cell-contract">
                <strong>{{ item.name }}</strong>
                <span class="grc-cell-sub">{{ item.templateName || '自拟合同' }}</span>
              </div>
            </td>
            <td>{{ item.typeLabel }}</td>
            <td><StatusBadge :value="item.status" /></td>
            <td :title="item.counterpartyName">{{ item.counterpartyName || '—' }}</td>
            <td class="grc-cell-owner">
              <div class="grc-cell-main">
                <span>{{ item.owner || '—' }}</span>
                <span class="grc-cell-sub">{{ item.department || '—' }}</span>
              </div>
            </td>
            <td class="grc-cell-amount grc-num">
              <span :class="item.amount ? 'grc-amount-strong' : 'grc-cell-amount-neg'">
                {{ item.amount ? currency(item.amount) : '—' }}
              </span>
            </td>
            <td class="grc-cell-date">
              <div class="grc-cell-main">
                <span>{{ dateText(item.expireDate) }}</span>
                <span v-if="item.status === 'ACTIVE'" class="grc-cell-sub" :class="expiryTone(item)">
                  {{ dayText(daysUntil(item.expireDate)) }}
                </span>
              </div>
            </td>
            <td class="grc-actions-cell">
              <button class="grc-link" type="button" @click.stop="emit('view', item.id)">详情</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div style="padding: 8px 12px; font-size: 11px; color: #82939b; border-top: 1px solid #eef1f2;">
        金额单位：人民币元 · 合同正文与附件为元数据占位 · 数据范围受租户与角色权限约束
      </div>
    </div>

    <div class="grc-pager">
      <span>{{ rangeText }}</span>
      <div class="grc-pager-btns">
        <button class="grc-page-btn" type="button" :disabled="page <= 1" @click="emit('page-change', page - 1)">
          上一页
        </button>
        <template v-for="(value, index) in pageNumbers" :key="value">
          <span v-if="index > 0 && value - pageNumbers[index - 1] > 1" class="grc-muted">…</span>
          <button
            class="grc-page-btn"
            :class="{ active: value === page }"
            type="button"
            @click="emit('page-change', value)"
          >
            {{ value }}
          </button>
        </template>
        <button
          class="grc-page-btn"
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
