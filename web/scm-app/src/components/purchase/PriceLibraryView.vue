<script setup>
import { computed, reactive } from 'vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import { currency, dateText, percent } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 20 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  history: { type: Object, default: () => ({ materialId: '', items: [] }) },
  historyLoading: { type: Boolean, default: false }
})

const emit = defineEmits(['search', 'page-change', 'select-history', 'retry'])

const form = reactive({ keyword: '' })

const selectedMaterial = computed(() =>
  props.items.find(item => item.materialId === props.history.materialId) || null)

const historyRows = computed(() => {
  const rows = props.history.items || []
  return rows.map((item, index) => {
    const previous = rows[index + 1]
    const change = previous && Number(previous.price)
      ? (Number(item.price) - Number(previous.price)) / Number(previous.price)
      : 0
    return { ...item, change }
  })
})

const maxPrice = computed(() =>
  Math.max(...historyRows.value.map(item => Number(item.price) || 0), 1))

function search() {
  emit('search', { ...form })
}
</script>

<template>
  <section>
    <div class="scm-section-head">
      <div>
        <h2>采购价格库与历史价</h2>
        <p class="scm-muted">按物料与供应商沉淀协议价、询价定标价与历史成交价，下单时可追溯价格来源。</p>
      </div>
      <span class="scm-muted" style="font-size: 11px;">价格库读取需 scm:purchase:read</span>
    </div>

    <div class="scm-toolbar">
      <div class="scm-filters">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <input v-model="form.keyword" class="scm-input" type="search" placeholder="物料编码 / 名称 / 供应商" @keyup.enter="search" />
        </label>
        <button class="scm-btn primary" type="button" @click="search">查询</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载价格库…" />
    <StatusState v-else-if="error" state="error" title="价格库加载失败" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="暂无价格记录" description="调整关键词，或通过询价定标与采购订单沉淀价格。" />

    <div v-else class="scm-price-layout">
      <div>
        <div class="scm-table-wrap">
          <table class="scm-table">
            <thead>
              <tr>
                <th>物料</th>
                <th>供应商</th>
                <th class="scm-cell-amount">协议 / 成交价</th>
                <th>价格来源</th>
                <th>有效期</th>
                <th>更新</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in items"
                :key="item.id"
                class="is-clickable"
                :class="{ 'is-selected': item.materialId === history.materialId }"
                @click="emit('select-history', item.materialId)"
              >
                <td>
                  <div class="scm-cell-main">
                    <strong>{{ item.materialName }}</strong>
                    <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                  </div>
                </td>
                <td>{{ item.supplierName }}</td>
                <td class="scm-cell-amount scm-num">{{ currency(item.price) }}</td>
                <td class="scm-muted">{{ item.source }}</td>
                <td class="scm-cell-date">{{ dateText(item.effectiveFrom) }} ~ {{ dateText(item.effectiveTo) }}</td>
                <td class="scm-cell-date">{{ dateText(item.updatedAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager :total="total" :page="page" :size="size" :sizes="[20, 50]" @change="page => emit('page-change', page)" />
      </div>

      <aside class="scm-price-history">
        <div class="scm-card">
          <div class="scm-card-head">
            <h3>历史价走势</h3>
            <span class="scm-head-note">{{ selectedMaterial?.materialName || '点击左侧物料查看' }}</span>
          </div>
          <div class="scm-card-body">
            <StatusState v-if="historyLoading" state="loading" title="正在加载历史价…" />
            <div v-else-if="!historyRows.length" class="scm-empty-inline">
              暂无历史价记录，选择左侧物料查看。
            </div>
            <div v-else class="scm-history-list">
              <div v-for="item in historyRows" :key="`${item.date}-${item.price}`" class="scm-history-row">
                <span class="scm-history-date">{{ dateText(item.date) }}</span>
                <div class="scm-history-track">
                  <i :style="{ width: `${Math.max(6, (Number(item.price) / maxPrice) * 100)}%` }"></i>
                </div>
                <strong class="scm-num">{{ currency(item.price) }}</strong>
                <span
                  class="scm-history-change"
                  :class="item.change > 0 ? 'is-up' : item.change < 0 ? 'is-down' : ''"
                >
                  {{ item.change ? percent(Math.abs(item.change), 1) : '—' }}
                </span>
                <span class="scm-history-source">{{ item.supplierName }} · {{ item.source }}</span>
              </div>
            </div>
          </div>
        </div>
        <p class="scm-list-foot scm-muted">
          历史价按成交日期倒序展示；下单价格需与价格库或询价定标价一致，差异需审批说明。
        </p>
      </aside>
    </div>
  </section>
</template>
