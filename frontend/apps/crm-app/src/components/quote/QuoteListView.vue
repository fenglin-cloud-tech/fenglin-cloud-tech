<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { QUOTE_STATUSES } from '../../constants'
import { compactCurrency, currency, dateText, percent } from '../../format'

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

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'view', 'create', 'retry'])

const form = reactive({
  keyword: props.filters.keyword || '',
  status: props.filters.status || 'ALL'
})

function search() {
  emit('search', { ...form })
}

function reset() {
  form.keyword = ''
  form.status = 'ALL'
  emit('reset')
}

const pendingAmount = computed(() => (props.items || [])
  .filter(item => item.status === 'PENDING_APPROVAL')
  .reduce((total, item) => total + Number(item.amount || 0), 0))
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid">
      <div class="crm-stat">
        <span class="crm-stat-label">报价单总数</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>含多版本报价</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待审批</span>
        <strong class="crm-stat-value">{{ summary.pendingApproval }}</strong>
        <div class="crm-stat-foot"><span>待审批金额</span><span class="crm-warn-text">{{ compactCurrency(pendingAmount) }}</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已批准</span>
        <strong class="crm-stat-value">{{ summary.approved }}</strong>
        <div class="crm-stat-foot"><span>可转销售合同</span><span class="crm-ok-text">待转化</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">报价总额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.totalAmount) }}</strong>
        <div class="crm-stat-foot"><span>已转合同 {{ summary.converted }}</span><span class="crm-muted">含税</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="报价操作已按权限收起"
      description="当前角色可查看报价单，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="报价单号 / 客户 / 商机 / 负责人"
            aria-label="搜索报价单"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">状态</span>
          <select v-model="form.status" class="crm-select" aria-label="报价状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in QUOTE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <button v-if="actions.create?.visible" class="crm-btn copper" type="button" @click="emit('create')">
        + 新建报价
      </button>
      <span v-else class="crm-muted" style="font-size: 11px;">无新建权限 · 仅可查看</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载报价单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的报价单"
      description="新建报价并提交审批后，可转为销售合同。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>报价单</th>
              <th>客户 / 关联商机</th>
              <th>状态</th>
              <th class="is-right">版本</th>
              <th class="is-right">含税金额</th>
              <th class="is-right">折扣</th>
              <th>有效期至</th>
              <th class="is-right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <button class="crm-link-btn" type="button" @click="emit('view', item)">
                  <span class="crm-cell-main">{{ item.no }}</span>
                </button>
                <span class="crm-cell-sub">
                  {{ item.lineCount }} 行项目 · {{ item.owner || '—' }} ·
                  <span class="crm-cell-no">{{ dateText(item.createdAt) }}</span>
                </span>
              </td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ item.accountName }}</span>
                <span class="crm-cell-sub">{{ item.opportunityName || '未关联商机' }}</span>
              </td>
              <td><StatusBadge kind="quote" :value="item.status" /></td>
              <td class="is-right">
                <span class="crm-badge copper">V{{ item.version }}</span>
                <span class="crm-cell-sub">{{ item.versionCount }} 个版本</span>
              </td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.amount) }}</span>
                <span class="crm-cell-sub">未税 {{ currency(item.net) }}</span>
              </td>
              <td class="is-right"><span class="crm-num">{{ percent(item.discountRate, 1) }}</span></td>
              <td><span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.validUntil) }}</span></td>
              <td class="is-right">
                <div class="crm-actions">
                  <button class="crm-link-btn" type="button" @click="emit('view', item)">详情</button>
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
