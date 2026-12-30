<script setup>
import { reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { CONTRACT_STATUSES, PAYMENT_TERMS, metaOf } from '../../constants'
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
  canSign: { type: Boolean, default: false },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'size-change', 'view', 'sign', 'retry'])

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

function termsLabel(value) {
  return metaOf(PAYMENT_TERMS, value).label
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid cols-5">
      <div class="crm-stat">
        <span class="crm-stat-label">合同总数</span>
        <strong class="crm-stat-value">{{ summary.total }}</strong>
        <div class="crm-stat-foot"><span>全部状态</span><span class="crm-muted">份</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">待签署</span>
        <strong class="crm-stat-value">{{ summary.pendingSign }}</strong>
        <div class="crm-stat-foot"><span>需法务用印</span><span class="crm-warn-text">待办理</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">履约中 / 已签署</span>
        <strong class="crm-stat-value">{{ summary.active }}</strong>
        <div class="crm-stat-foot"><span>生效合同</span><span class="crm-ok-text">正常</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">合同总额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.totalAmount) }}</strong>
        <div class="crm-stat-foot"><span>含税金额</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">60 天内到期</span>
        <strong class="crm-stat-value">{{ summary.expiring }}</strong>
        <div class="crm-stat-foot"><span>续约提醒</span><span class="crm-warn-text">需跟进</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="合同操作已按权限收起"
      description="当前角色可查看销售合同，以下入口已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input
            v-model="form.keyword"
            class="crm-input"
            type="search"
            placeholder="合同编号 / 名称 / 客户 / 负责人"
            aria-label="搜索合同"
            @keyup.enter="search"
          />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">状态</span>
          <select v-model="form.status" class="crm-select" aria-label="合同状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in CONTRACT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="crm-actions">
          <button class="crm-btn small" type="button" @click="reset">重置</button>
          <button class="crm-btn primary small" type="button" @click="search">查询</button>
        </div>
      </div>
      <span class="crm-muted" style="font-size: 11px;">合同由已批准报价转入，签署后进入履约</span>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载销售合同…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有符合条件的销售合同"
      description="在报价清单中将已批准的报价转为销售合同后，可在此签署与跟踪回款。"
    />
    <template v-else>
      <div class="crm-table-wrap">
        <table class="crm-table">
          <thead>
            <tr>
              <th>合同</th>
              <th>客户</th>
              <th>状态</th>
              <th class="is-right">合同金额</th>
              <th class="is-right">开票 / 回款</th>
              <th>付款条件</th>
              <th>到期日</th>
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
                  <span class="crm-cell-no">{{ item.no }}</span> · {{ item.owner || '—' }}
                </span>
              </td>
              <td><span class="crm-cell-main" style="font-weight: 500;">{{ item.accountName }}</span></td>
              <td><StatusBadge kind="contract" :value="item.status" /></td>
              <td class="is-right"><span class="crm-num">{{ currency(item.amount) }}</span></td>
              <td class="is-right">
                <span class="crm-num">{{ currency(item.invoicedAmount) }}</span>
                <span class="crm-cell-sub">已收 {{ currency(item.paidAmount) }}</span>
              </td>
              <td><span class="crm-cell-main" style="font-weight: 500;">{{ termsLabel(item.paymentTerms) }}</span></td>
              <td>
                <span class="crm-cell-main" style="font-weight: 500;">{{ dateText(item.endDate) }}</span>
                <span class="crm-cell-sub" :class="{ 'crm-warn-text': item.daysToEnd >= 0 && item.daysToEnd <= 60 }">
                  {{ item.daysToEnd >= 0 ? `剩余 ${item.daysToEnd} 天` : `已到期 ${Math.abs(item.daysToEnd)} 天` }}
                </span>
              </td>
              <td class="is-right">
                <div class="crm-actions">
                  <button class="crm-link-btn" type="button" @click="emit('view', item)">详情</button>
                  <button
                    v-if="item.status === 'PENDING_SIGN'"
                    class="crm-link-btn"
                    type="button"
                    :disabled="!canSign"
                    :title="canSign ? '' : '缺少合同签署权限 crm:contract:sign'"
                    @click="canSign && emit('sign', item)"
                  >
                    签署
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
