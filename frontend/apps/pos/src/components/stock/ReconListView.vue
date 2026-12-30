<script setup>
import { computed, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { RECON_STATUSES } from '../../constants'
import { currency, dateText, quantity as formatQuantity, timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  storeName: { type: String, default: '' }
})

const emit = defineEmits(['create', 'open', 'confirm', 'retry'])

const filters = reactive({ keyword: '', status: 'ALL' })

const filtered = computed(() => props.items.filter(item => {
  const keyword = filters.keyword.trim().toLowerCase()
  const matched = !keyword || `${item.reconNo}${item.businessDate}`.toLowerCase().includes(keyword)
  return matched && (filters.status === 'ALL' || item.status === filters.status)
}))

const summary = computed(() => ({
  draft: props.items.filter(item => item.status === 'DRAFT').length,
  confirmed: props.items.filter(item => item.status === 'CONFIRMED').length,
  diffQuantity: props.items.reduce((sum, item) => sum + Number(item.diffQuantity || 0), 0),
  diffAmount: props.items.reduce((sum, item) => sum + Number(item.diffAmount || 0), 0)
}))
</script>

<template>
  <section>
    <div class="pos-stat-grid">
      <div class="pos-stat">
        <span class="pos-stat-label">对账单</span>
        <strong class="pos-stat-value">{{ items.length }}</strong>
        <div class="pos-stat-foot"><span>待确认</span><span class="pos-warn-text">{{ summary.draft }}</span></div>
      </div>
      <div class="pos-stat">
        <span class="pos-stat-label">已确认</span>
        <strong class="pos-stat-value">{{ summary.confirmed }}</strong>
        <div class="pos-stat-foot"><span>已回写库存</span><span class="pos-muted">{{ storeName }}</span></div>
      </div>
      <div class="pos-stat">
        <span class="pos-stat-label">累计差异数量</span>
        <strong class="pos-stat-value">{{ formatQuantity(summary.diffQuantity) }}</strong>
        <div class="pos-stat-foot"><span>渠道 − 系统</span><span class="pos-muted">件</span></div>
      </div>
      <div class="pos-stat is-accent">
        <span class="pos-stat-label">累计差异金额</span>
        <strong class="pos-stat-value is-currency">{{ currency(summary.diffAmount) }}</strong>
        <div class="pos-stat-foot"><span>按单位成本</span><span class="pos-muted">CNY</span></div>
      </div>
    </div>

    <div class="pos-toolbar">
      <div class="pos-filter-row">
        <label class="pos-field is-wide">
          <span class="pos-field-label">关键词</span>
          <input v-model="filters.keyword" class="pos-input" type="search" placeholder="对账单号 / 营业日" />
        </label>
        <label class="pos-field">
          <span class="pos-field-label">状态</span>
          <select v-model="filters.status" class="pos-select">
            <option value="ALL">全部状态</option>
            <option v-for="item in RECON_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="pos-actions">
        <button class="pos-btn small" type="button" @click="emit('retry')">刷新</button>
        <button
          v-if="actions.reconcile?.visible"
          class="pos-btn primary"
          type="button"
          @click="emit('create')"
        >创建渠道对账</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载对账单…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!filtered.length" state="empty" title="暂无对账单" description="点击「创建渠道对账」录入渠道盘点数量。" />
    <div v-else class="pos-table-wrap">
      <table class="pos-table" style="min-width: 980px;">
        <thead>
          <tr>
            <th>对账单号</th>
            <th>营业日</th>
            <th class="is-right">SKU</th>
            <th class="is-right">系统数量</th>
            <th class="is-right">渠道数量</th>
            <th class="is-right">差异数量</th>
            <th class="is-right">差异金额</th>
            <th>状态</th>
            <th>创建</th>
            <th class="is-right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td>
              <button class="pos-link-btn" type="button" @click="emit('open', item)">{{ item.reconNo }}</button>
              <span class="pos-cell-sub">{{ item.remark || '无备注' }}</span>
            </td>
            <td>{{ dateText(item.businessDate) }}</td>
            <td class="is-right pos-num">{{ item.lineCount }}</td>
            <td class="is-right pos-num">{{ formatQuantity(item.systemQuantity) }}</td>
            <td class="is-right pos-num">{{ formatQuantity(item.channelQuantity) }}</td>
            <td class="is-right pos-num" :class="Number(item.diffQuantity) === 0 ? 'pos-ok-text' : 'pos-danger-text'">
              {{ formatQuantity(item.diffQuantity) }}
            </td>
            <td class="is-right pos-num">{{ currency(item.diffAmount) }}</td>
            <td>
              <StatusBadge :status="item.status" :label="item.statusLabel" :dictionary="RECON_STATUSES" />
            </td>
            <td>
              <span class="pos-cell-sub">{{ timeText(item.createdAt) }}</span>
              <span class="pos-cell-sub">{{ item.createdBy || '—' }}</span>
            </td>
            <td class="is-right">
              <div class="pos-actions">
                <button class="pos-link-btn" type="button" @click="emit('open', item)">详情</button>
                <button
                  v-if="item.status === 'DRAFT' && actions.confirm?.visible"
                  class="pos-link-btn"
                  type="button"
                  @click="emit('confirm', item)"
                >确认回写</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
