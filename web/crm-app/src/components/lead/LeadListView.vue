<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { LEAD_SOURCES, LEAD_STATUSES } from '../../constants'
import { compactCurrency, currency, dateText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  filters: { type: Object, default: () => ({}) },
  summary: { type: Object, default: null },
  actions: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits([
  'search', 'reset', 'page-change', 'size-change', 'view', 'create', 'convert', 'close-lead', 'retry'
])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL',
  source: props.filters.source || 'ALL',
  owner: props.filters.owner || 'ALL'
})

const owners = computed(() => [...new Set(props.items.map(item => item.owner).filter(Boolean))])

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.source = 'ALL'
  form.owner = 'ALL'
  emit('reset')
}

function leadActions(item) {
  return props.actions.forLead ? props.actions.forLead(item) : {}
}

function sourceLabel(value) {
  return LEAD_SOURCES.find(item => item.value === value)?.label || value || '—'
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">线索总数</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>新线索 {{ summary.newCount }}</span><span class="crm-muted">全部来源</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已确认线索</span>
        <strong class="crm-stat-value">{{ summary.qualified }}</strong>
        <div class="crm-stat-foot"><span>待转客户</span><span class="crm-ok-text">优先跟进</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已转客户</span>
        <strong class="crm-stat-value">{{ summary.converted }}</strong>
        <div class="crm-stat-foot"><span>转化完成</span><span class="crm-muted">已建立客户档案</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已失效</span>
        <strong class="crm-stat-value">{{ summary.lost }}</strong>
        <div class="crm-stat-foot"><span>预算/时机原因</span><span class="crm-danger-text">需复盘</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">线索预估金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.estimatedAmount) }}</strong>
        <div class="crm-stat-foot"><span>未结束线索</span><span class="crm-muted">CNY</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="线索操作已按权限收起"
      description="当前角色可查看线索池，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="线索名称 / 公司 / 联系人 / 电话"
            aria-label="搜索线索"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">状态</span>
          <select v-model="form.status" class="crm-select" aria-label="线索状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in LEAD_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">来源</span>
          <select v-model="form.source" class="crm-select" aria-label="线索来源">
            <option value="ALL">全部来源</option>
            <option v-for="item in LEAD_SOURCES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">负责人</span>
          <select v-model="form.owner" class="crm-select" aria-label="负责人">
            <option value="ALL">全部负责人</option>
            <option v-for="item in owners" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="actions.create?.visible" class="crm-btn copper" type="button" @click="emit('create')">
        + 新建线索
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无新建权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载线索池…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的线索"
      description="调整筛选条件，或新建线索并完成首次触达。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>线索</th>
              <th>状态</th>
              <th>来源 / 负责人</th>
              <th class="is-right">预估金额</th>
              <th class="is-right">评分</th>
              <th>最近更新</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.name }}</span>
                </button>
                <span class="crm-cell-sub">
                  <span class="crm-cell-no">{{ item.no }}</span> ·
                  {{ item.contactName }} {{ item.title ? `（${item.title}）` : '' }} · {{ item.phone || '—' }}
                </span>
              </td>
              <td>
                <StatusBadge kind="lead" :value="item.status" />
                <span v-if="item.accountName" class="crm-cell-sub">{{ item.accountName }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ sourceLabel(item.source) }}</span>
                <span class="crm-cell-sub">{{ item.owner || '—' }} · {{ item.region || '—' }}</span>
              </td>
              <td class="is-right"><span class="crm-num">{{ currency(item.estimatedAmount) }}</span></td>
              <td class="is-right">
                <span class="crm-num" :class="item.score >= 80 ? 'crm-ok-text' : item.score >= 60 ? 'crm-warn-text' : 'crm-danger-text'">
                  {{ item.score }}
                </span>
              </td>
              <td><span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.updatedAt) }}</span></td>
              <td class="is-right">
                <div class="crm-actions">
                  <button class="crm-link-btn" type="button" @click="emit('view', item)">详情</button>
                  <button
                    v-if="leadActions(item).convert?.visible"
                    class="crm-link-btn"
                    type="button"
                    :disabled="!leadActions(item).convert.allowed"
                    :title="leadActions(item).convert.reason"
                    @click="emit('convert', item)"
                  >
                    转客户
                  </button>
                  <button
                    v-if="leadActions(item).close?.visible"
                    class="crm-link-btn"
                    type="button"
                    :disabled="!leadActions(item).close.allowed"
                    :title="leadActions(item).close.reason"
                    @click="emit('close-lead', item)"
                  >
                    失效
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <Pager
        :total="total"
        :page="page"
        :size="size"
        @change="value => emit('page-change', value)"
        @size-change="value => emit('size-change', value)"
      />
    </template>
  </section>
</template>
