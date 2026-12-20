<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { ACCOUNT_LEVELS, ACCOUNT_STATUSES, INDUSTRIES } from '../../constants'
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
  canWrite: { type: Boolean, default: false },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'view', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL',
  level: props.filters.level || 'ALL',
  industry: props.filters.industry || 'ALL',
  owner: props.filters.owner || 'ALL'
})

const owners = computed(() => [...new Set(props.items.map(item => item.owner).filter(Boolean))])

function industryLabel(value) {
  return INDUSTRIES.find(item => item.value === value)?.label || '—'
}

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  form.level = 'ALL'
  form.industry = 'ALL'
  form.owner = 'ALL'
  emit('reset')
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">客户总数</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>合作中 {{ summary.active }}</span><span class="crm-ok-text">A 类 {{ summary.highValue }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">潜在客户</span>
        <strong class="crm-stat-value">{{ summary.potential }}</strong>
        <div class="crm-stat-foot"><span>待转化</span><span class="crm-warn-text">已流失 {{ summary.churned }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">在谈管道金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.pipelineAmount) }}</strong>
        <div class="crm-stat-foot"><span>未结束商机</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">合同总额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.contractAmount) }}</strong>
        <div class="crm-stat-foot"><span>全部合同</span><span class="crm-muted">含税</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">应收账款余额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.unpaidAmount) }}</strong>
        <div class="crm-stat-foot"><span>发票未收</span><span class="crm-danger-text">需跟进</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="客户写操作已按权限收起"
      description="当前角色可查看客户 360，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="客户名称 / 编码 / 负责人 / 联系人"
            aria-label="搜索客户"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">状态</span>
          <select v-model="form.status" class="crm-select" aria-label="客户状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in ACCOUNT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">客户等级</span>
          <select v-model="form.level" class="crm-select" aria-label="客户等级">
            <option value="ALL">全部等级</option>
            <option v-for="item in ACCOUNT_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="crm-field">
          <span class="crm-field-label">行业</span>
          <select v-model="form.industry" class="crm-select" aria-label="所属行业">
            <option value="ALL">全部行业</option>
            <option v-for="item in INDUSTRIES" :key="item.value" :value="item.value">{{ item.label }}</option>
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
      <button
        v-if="canWrite"
        class="crm-btn copper"
        type="button"
        @click="emit('create')"
      >
        + 新建客户
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无新建权限 · 仅可查看</span>
    </div>

    <StatusState
      v-if="loading"
      state="loading"
      title="正在加载客户档案…"
    />
    <StatusState
      v-else-if="error"
      state="error"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的客户"
      description="调整筛选条件，或新建客户档案后开始维护联系人与商机。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>客户</th>
              <th>等级 / 状态</th>
              <th>负责人</th>
              <th class="is-right">在谈管道</th>
              <th class="is-right">合同总额</th>
              <th class="is-right">未收金额</th>
              <th>最近活动</th>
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
                  <span class="crm-cell-no">{{ item.no }}</span> · {{ item.region || '—' }} ·
                  联系人 {{ item.contactCount }}（{{ item.primaryContact || '—' }}）
                </span>
              </td>
              <td>
                <div style="display: flex; gap: 5px; flex-wrap: wrap;">
                  <StatusBadge kind="level" :value="item.level" />
                  <StatusBadge kind="account" :value="item.status" />
                </div>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.owner || '—' }}</span>
                <span class="crm-cell-sub">健康度 {{ item.healthScore }} / 100</span>
              </td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.pipelineAmount) }}</span>
                <span class="crm-cell-sub">{{ item.openOpportunityCount }} 个在谈商机</span>
              </td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.contractAmount) }}</span>
                <span class="crm-cell-sub">{{ item.contractCount }} 份合同</span>
              </td>
              <td class="is-right">
                <span class="crm-num" :class="{ 'crm-danger-text': item.unpaidAmount > 0 }">{{ currency(item.unpaidAmount) }}</span>
                <span class="crm-cell-sub">开票 {{ currency(item.invoiceAmount) }}</span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.lastActivityAt) }}</span>
                <span class="crm-cell-sub">{{ industryLabel(item.industry) }}</span>
              </td>
              <td class="is-right">
                <div class="crm-actions">
                  <button class="crm-link-btn" type="button" @click="emit('view', item)">360 视图</button>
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
