<script setup>
import { computed, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { DEALER_LEVELS, REBATE_STATUSES, metaOf } from '../../constants'
import { compactCurrency, currency, dateText, percent } from '../../format'

const props = defineProps({
  statements: { type: Array, default: () => [] },
  rules: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  settleAction: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['settle', 'retry'])

const filters = reactive({ keyword: '', status: 'ALL' })
const selected = reactive({ ids: [] })

const filtered = computed(() => props.statements.filter(item => {
  const text = filters.keyword.trim().toLowerCase()
  const matched = !text || [item.no, item.dealerName, item.period, item.ruleName]
    .some(value => String(value || '').toLowerCase().includes(text))
  return matched && (filters.status === 'ALL' || item.status === filters.status)
}))

const pendingRows = computed(() => filtered.value.filter(item => item.status === 'PENDING'))
const selectedRows = computed(() => pendingRows.value.filter(item => selected.ids.includes(item.id)))
const selectedAmount = computed(() => selectedRows.value
  .reduce((total, item) => total + Number(item.rebateAmount || 0), 0))

function toggle(item) {
  const index = selected.ids.indexOf(item.id)
  if (index >= 0) {
    selected.ids.splice(index, 1)
  } else {
    selected.ids.push(item.id)
  }
}

function toggleAll(event) {
  selected.ids = event.target.checked ? pendingRows.value.map(item => item.id) : []
}

function settle() {
  if (!selected.ids.length) {
    return
  }
  emit('settle', { statementIds: [...selected.ids], paidAmount: selectedAmount.value })
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid">
      <div class="crm-stat">
        <span class="crm-stat-label">结算单</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>待结算</span><span class="crm-warn-text">{{ summary.pendingCount }} 单</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待结金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.pendingAmount) }}</strong>
        <div class="crm-stat-foot"><span>季度返利</span><span class="crm-warn-text">待确认</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">已结算</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.settledAmount) }}</strong>
        <div class="crm-stat-foot"><span>含已支付</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">已支付</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.paidAmount) }}</strong>
        <div class="crm-stat-foot"><span>财务打款</span><span class="crm-ok-text">完成</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="返利结算已按权限收起"
      description="当前角色可查看返利规则与结算单，以下动作已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input v-model="filters.keyword" class="crm-input" type="search" placeholder="结算单号 / 经销商 / 期间 / 规则" aria-label="搜索返利结算单" />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">结算状态</span>
          <select v-model="filters.status" class="crm-select" aria-label="结算状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in REBATE_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="crm-actions">
        <span class="crm-muted" style="font-size: 11px;">
          已选 {{ selectedRows.length }} 单 · {{ currency(selectedAmount) }}
        </span>
        <button
          v-if="settleAction.visible"
          class="crm-btn primary small"
          type="button"
          :disabled="!settleAction.allowed || !selectedRows.length"
          :title="settleAction.reason || (selectedRows.length ? '' : '请选择待结算的结算单')"
          @click="settle"
        >
          确认结算
        </button>
        <span v-else class="crm-muted" style="font-size: 11px;">无结算权限 · 仅可查看</span>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载返利规则与结算单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <template v-else>
      <div class="crm-card" style="margin-bottom: 18px;">
        <div class="crm-card-head">
          <div class="crm-card-title">结算单 <em>{{ filtered.length }} 单</em></div>
          <span class="crm-muted" style="font-size: 11px;">季度返利按销售额 / 回款额计算</span>
        </div>
        <div class="crm-card-body">
          <div v-if="filtered.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 900px;">
              <thead>
                <tr>
                  <th style="width: 36px;">
                    <input
                      type="checkbox"
                      aria-label="全选待结算"
                      :checked="pendingRows.length > 0 && selectedRows.length === pendingRows.length"
                      :disabled="!pendingRows.length"
                      @change="toggleAll"
                    />
                  </th>
                  <th>结算单</th>
                  <th style="min-width: 190px;">经销商</th>
                  <th>期间 / 规则</th>
                  <th class="is-right">销售金额</th>
                  <th class="is-right">返利比例</th>
                  <th class="is-right">返利金额</th>
                  <th class="is-right">已支付</th>
                  <th>状态</th>
                  <th>生成时间</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in filtered" :key="item.id">
                  <td>
                    <input
                      v-if="item.status === 'PENDING'"
                      type="checkbox"
                      :aria-label="`选择 ${item.no}`"
                      :checked="selected.ids.includes(item.id)"
                      @change="toggle(item)"
                    />
                  </td>
                  <td class="crm-cell-no">{{ item.no }}</td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ item.dealerName }}</span>
                    <span class="crm-cell-sub">{{ metaOf(DEALER_LEVELS, item.level).label }}</span>
                  </td>
                  <td>
                    <span class="crm-cell-main" style="font-weight: 500;">{{ item.period }}</span>
                    <span class="crm-cell-sub">{{ item.ruleName }}</span>
                  </td>
                  <td class="is-right crm-num">{{ currency(item.salesAmount) }}</td>
                  <td class="is-right crm-num">{{ percent(item.rebateRate, 1) }}</td>
                  <td class="is-right crm-num"><strong>{{ currency(item.rebateAmount) }}</strong></td>
                  <td class="is-right crm-num">{{ currency(item.paidAmount) }}</td>
                  <td>
                    <span class="crm-badge" :class="{
                      ok: ['SETTLED', 'PAID'].includes(item.status),
                      warn: item.status === 'PENDING',
                      gray: item.status === 'DRAFT'
                    }">{{ REBATE_STATUSES.find(state => state.value === item.status)?.label || item.status }}</span>
                  </td>
                  <td>{{ dateText(item.generatedAt) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <StatusState v-else state="empty" title="没有符合条件的返利结算单" description="调整关键词或结算状态筛选。" />
        </div>
      </div>

      <div class="crm-card">
        <div class="crm-card-head">
          <div class="crm-card-title">返利规则 <em>{{ rules.length }} 条</em></div>
          <span class="crm-muted" style="font-size: 11px;">规则由渠道政策统一维护</span>
        </div>
        <div class="crm-card-body">
          <div v-if="rules.length" class="crm-table-wrap" style="box-shadow: none;">
            <table class="crm-table" style="min-width: 720px;">
              <thead>
                <tr>
                  <th>规则</th>
                  <th>等级</th>
                  <th>口径</th>
                  <th class="is-right">比例</th>
                  <th class="is-right">起算 / 封顶</th>
                  <th>周期</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in rules" :key="item.id">
                  <td class="crm-cell-main">{{ item.name }}</td>
                  <td>
                    <span class="crm-badge" :class="metaOf(DEALER_LEVELS, item.level).tone">{{ metaOf(DEALER_LEVELS, item.level).label }}</span>
                  </td>
                  <td>{{ item.basis === 'SALES' ? '销售额' : item.basis === 'PAYMENT' ? '回款额' : '同比增长' }}</td>
                  <td class="is-right crm-num">{{ percent(item.rate, 1) }}</td>
                  <td class="is-right crm-num">{{ currency(item.threshold) }} / {{ currency(item.cap) }}</td>
                  <td>{{ item.period === 'YEARLY' ? '年度' : '季度' }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="crm-muted" style="margin: 0; font-size: 11.5px;">暂无返利规则。</p>
        </div>
      </div>
    </template>
  </section>
</template>
