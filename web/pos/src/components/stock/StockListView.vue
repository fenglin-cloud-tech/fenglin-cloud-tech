<script setup>
import { computed, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import { currency, quantity as formatQuantity, timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  actions: { type: Object, default: () => ({}) },
  storeName: { type: String, default: '' }
})

const emit = defineEmits(['adjust', 'retry'])

const filters = reactive({ keyword: '', onlyAvailable: false })

const filtered = computed(() => props.items.filter(item => {
  const keyword = filters.keyword.trim().toLowerCase()
  const matched = !keyword || `${item.skuCode}${item.skuName}`.toLowerCase().includes(keyword)
  return matched && (!filters.onlyAvailable || Number(item.availableQuantity) > 0)
}))

const summary = computed(() => ({
  skuCount: props.items.length,
  onHand: props.items.reduce((sum, item) => sum + Number(item.onHandQuantity || 0), 0),
  reserved: props.items.reduce((sum, item) => sum + Number(item.reservedQuantity || 0), 0),
  available: props.items.reduce((sum, item) => sum + Number(item.availableQuantity || 0), 0),
  outOfStock: props.items.filter(item => Number(item.availableQuantity) <= 0).length
}))
</script>

<template>
  <section>
    <div class="pos-stat-grid">
      <div class="pos-stat">
        <span class="pos-stat-label">在库 SKU</span>
        <strong class="pos-stat-value">{{ summary.skuCount }}</strong>
        <div class="pos-stat-foot"><span>缺货 SKU</span><span class="pos-danger-text">{{ summary.outOfStock }}</span></div>
      </div>
      <div class="pos-stat">
        <span class="pos-stat-label">在手数量</span>
        <strong class="pos-stat-value">{{ formatQuantity(summary.onHand) }}</strong>
        <div class="pos-stat-foot"><span>门店库存</span><span class="pos-muted">{{ storeName }}</span></div>
      </div>
      <div class="pos-stat">
        <span class="pos-stat-label">预留数量</span>
        <strong class="pos-stat-value">{{ formatQuantity(summary.reserved) }}</strong>
        <div class="pos-stat-foot"><span>全渠道锁库</span><span class="pos-muted">未发货</span></div>
      </div>
      <div class="pos-stat is-accent">
        <span class="pos-stat-label">可用数量</span>
        <strong class="pos-stat-value">{{ formatQuantity(summary.available) }}</strong>
        <div class="pos-stat-foot"><span>可用 = 在手 − 预留</span><span class="pos-muted">防超卖</span></div>
      </div>
    </div>

    <div class="pos-toolbar">
      <div class="pos-filter-row">
        <label class="pos-field is-wide">
          <span class="pos-field-label">SKU / 商品名称</span>
          <input v-model="filters.keyword" class="pos-input" type="search" placeholder="搜索 SKU 或商品" />
        </label>
        <label class="pos-check" style="padding-bottom: 9px;">
          <input v-model="filters.onlyAvailable" type="checkbox" />
          仅看有可用库存
        </label>
      </div>
      <div class="pos-actions">
        <button class="pos-btn small" type="button" @click="emit('retry')">刷新</button>
        <button
          v-if="actions.adjust?.visible"
          class="pos-btn primary"
          type="button"
          @click="emit('adjust', null)"
        >初始化 / 调整库存</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载门店库存…" />
    <StatusState v-else-if="error" state="error" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!filtered.length" state="empty" title="没有符合条件的库存记录" description="可初始化 SKU 库存或调整筛选条件。" />
    <div v-else class="pos-table-wrap">
      <table class="pos-table" style="min-width: 980px;">
        <thead>
          <tr>
            <th>SKU / 商品</th>
            <th class="is-right">在手</th>
            <th class="is-right">预留</th>
            <th class="is-right">可用</th>
            <th class="is-right">累计销量</th>
            <th class="is-right">单位成本</th>
            <th>更新时间</th>
            <th class="is-right">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="item.id">
            <td>
              <span class="pos-cell-main">{{ item.skuName }}</span>
              <span class="pos-cell-sub">{{ item.skuCode }}</span>
            </td>
            <td class="is-right pos-num">{{ formatQuantity(item.onHandQuantity) }}</td>
            <td class="is-right pos-num">{{ formatQuantity(item.reservedQuantity) }}</td>
            <td class="is-right pos-num">
              <span :class="Number(item.availableQuantity) > 0 ? 'pos-ok-text' : 'pos-danger-text'">
                {{ formatQuantity(item.availableQuantity) }}
              </span>
            </td>
            <td class="is-right pos-num">{{ formatQuantity(item.soldQuantity) }}</td>
            <td class="is-right pos-num">{{ currency(item.unitCost) }}</td>
            <td>{{ timeText(item.updatedAt) }}</td>
            <td class="is-right">
              <button
                v-if="actions.adjust?.visible"
                class="pos-link-btn"
                type="button"
                @click="emit('adjust', item)"
              >调整</button>
              <span v-else class="pos-muted" style="font-size: 11px;">只读</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
