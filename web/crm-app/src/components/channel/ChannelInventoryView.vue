<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { INVENTORY_REPORT_STATUSES } from '../../constants'
import { compactCurrency, currency, dateText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  summary: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['confirm', 'retry'])

const filters = reactive({ keyword: '', status: 'ALL' })
const expanded = ref([])

const filtered = computed(() => props.items.filter(item => {
  const text = filters.keyword.trim().toLowerCase()
  const matched = !text || [item.dealerName, item.period]
    .some(value => String(value || '').toLowerCase().includes(text))
  return matched && (filters.status === 'ALL' || item.status === filters.status)
}))

function toggle(id) {
  const index = expanded.value.indexOf(id)
  if (index >= 0) {
    expanded.value.splice(index, 1)
  } else {
    expanded.value.push(id)
  }
}

function changePercent(item, line) {
  if (!line.lastMonthQuantity) {
    return '—'
  }
  const delta = (Number(line.quantity) - Number(line.lastMonthQuantity)) / Number(line.lastMonthQuantity)
  return `${delta >= 0 ? '+' : ''}${(delta * 100).toFixed(0)}%`
}
</script>

<template>
  <section>
    <div v-if="summary" class="crm-stat-grid">
      <div class="crm-stat">
        <span class="crm-stat-label">上报记录</span>
        <strong class="crm-stat-value">{{ summary.reports }}</strong>
        <div class="crm-stat-foot"><span>逾期上报</span><span class="crm-danger-text">{{ summary.late }} 条</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">上报 SKU</span>
        <strong class="crm-stat-value">{{ summary.skuCount }}</strong>
        <div class="crm-stat-foot"><span>渠道合计</span><span class="crm-muted">项</span></div>
      </div>
      <div class="crm-stat is-accent">
        <span class="crm-stat-label">渠道库存金额</span>
        <strong class="crm-stat-value is-currency">{{ compactCurrency(summary.totalValue) }}</strong>
        <div class="crm-stat-foot"><span>按上报口径</span><span class="crm-muted">CNY</span></div>
      </div>
      <div class="crm-stat">
        <span class="crm-stat-label">平均周转天数</span>
        <strong class="crm-stat-value">{{ summary.avgTurnoverDays }}</strong>
        <div class="crm-stat-foot"><span>库存健康度</span><span class="crm-muted">天</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="库存上报操作已按权限收起"
      description="当前角色可查看渠道库存上报数据，以下动作已隐藏或禁用："
    />

    <div class="crm-toolbar">
      <div class="crm-filter-row">
        <label class="crm-field is-wide">
          <span class="crm-field-label">关键词</span>
          <input v-model="filters.keyword" class="crm-input" type="search" placeholder="经销商 / 上报期间" aria-label="搜索库存上报" />
        </label>
        <label class="crm-field">
          <span class="crm-field-label">上报状态</span>
          <select v-model="filters.status" class="crm-select" aria-label="上报状态">
            <option value="ALL">全部状态</option>
            <option v-for="item in INVENTORY_REPORT_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="crm-actions">
        <span class="crm-muted" style="font-size: 11px;">点击行展开 SKU 明细</span>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载渠道库存上报…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有符合条件的库存上报" description="调整关键词或上报状态筛选。" />
    <div v-else class="crm-card">
      <div class="crm-card-head">
        <div class="crm-card-title">库存上报视图 <em>{{ filtered.length }} 条</em></div>
        <span class="crm-muted" style="font-size: 11px;">渠道自主上报 · 总部确认口径</span>
      </div>
      <div class="crm-card-body">
        <div class="crm-table-wrap" style="box-shadow: none;">
          <table class="crm-table" style="min-width: 880px;">
            <thead>
              <tr>
                <th>经销商</th>
                <th>期间</th>
                <th>上报时间</th>
                <th class="is-right">SKU</th>
                <th class="is-right">库存数量</th>
                <th class="is-right">库存金额</th>
                <th class="is-right">周转天数</th>
                <th>状态</th>
                <th class="is-right">操作</th>
              </tr>
            </thead>
            <tbody>
              <template v-for="item in filtered" :key="item.id">
                <tr>
                  <td>
                    <button class="crm-link-btn" type="button" @click="toggle(item.id)">
                      <span class="crm-cell-main">{{ item.dealerName }}</span>
                    </button>
                    <span class="crm-cell-sub">{{ expanded.includes(item.id) ? '收起明细' : '展开明细' }}</span>
                  </td>
                  <td>{{ item.period }}</td>
                  <td>{{ dateText(item.reportedAt) }}</td>
                  <td class="is-right crm-num">{{ item.skuCount }}</td>
                  <td class="is-right crm-num">{{ item.totalQuantity }}</td>
                  <td class="is-right crm-num">{{ currency(item.totalValue) }}</td>
                  <td class="is-right crm-num">{{ item.turnoverDays }}</td>
                  <td>
                    <span class="crm-badge" :class="{
                      ok: item.status === 'CONFIRMED',
                      info: item.status === 'SUBMITTED',
                      danger: item.status === 'LATE'
                    }">{{ INVENTORY_REPORT_STATUSES.find(state => state.value === item.status)?.label || item.status }}</span>
                  </td>
                  <td class="is-right">
                    <button
                      v-if="['SUBMITTED', 'LATE'].includes(item.status) && actions.inventory?.visible"
                      class="crm-link-btn"
                      type="button"
                      @click="emit('confirm', item)"
                    >
                      确认上报
                    </button>
                    <span v-else class="crm-muted" style="font-size: 11px;">
                      {{ actions.inventory?.visible ? '已确认' : '无确认权限' }}
                    </span>
                  </td>
                </tr>
                <tr v-if="expanded.includes(item.id)">
                  <td colspan="9" style="background: rgba(148, 163, 184, 0.08);">
                    <table class="crm-lines" style="min-width: 620px;">
                      <thead>
                        <tr>
                          <th>SKU</th>
                          <th>产品</th>
                          <th class="is-right">本期数量</th>
                          <th class="is-right">上期数量</th>
                          <th class="is-right">环比</th>
                          <th class="is-right">库存金额</th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr v-for="line in item.items" :key="line.sku">
                          <td class="crm-num">{{ line.sku }}</td>
                          <td>{{ line.name }}</td>
                          <td class="is-right crm-num">{{ line.quantity }}</td>
                          <td class="is-right crm-num">{{ line.lastMonthQuantity }}</td>
                          <td class="is-right crm-num">{{ changePercent(item, line) }}</td>
                          <td class="is-right crm-num">{{ currency(line.value) }}</td>
                        </tr>
                      </tbody>
                    </table>
                  </td>
                </tr>
              </template>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </section>
</template>
