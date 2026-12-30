<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { COST_ELEMENTS } from '../../constants'
import { decimal, money, percentPoint, today } from '../../format'
import { useCostOptions } from './useCostOptions'

const { client, options, loadOptions } = useCostOptions()

const filters = reactive({ orderId: '', period: today().slice(0, 7) })
const state = reactive({ loading: false, error: '', report: null })

const selectedOrder = computed(() =>
  options.orders.find(item => item.id === filters.orderId) || null)

const summary = computed(() => {
  const rows = state.report?.variances || []
  return {
    actual: state.report?.actualTotal || 0,
    standard: state.report?.standardTotal || 0,
    variance: state.report?.varianceTotal || 0,
    favorable: rows.filter(item => item.favorable).length,
    unfavorable: rows.filter(item => !item.favorable && Number(item.amount) !== 0).length,
    maxAbs: rows.reduce((max, item) => Math.max(max, Math.abs(Number(item.amount || 0))), 0)
  }
})

function barWidth(item) {
  if (!summary.value.maxAbs) {
    return '0%'
  }
  return `${Math.min(100, Math.abs(Number(item.amount || 0)) / summary.value.maxAbs * 100)}%`
}

function elementLabel(element) {
  return COST_ELEMENTS.find(item => item.value === element)?.label || element
}

async function load() {
  if (!filters.orderId) {
    state.report = null
    return
  }
  state.loading = true
  state.error = ''
  try {
    state.report = await client.value.costVariance(filters.orderId, filters.period)
  } catch (error) {
    state.error = error.message || '差异分析加载失败'
    state.report = null
  } finally {
    state.loading = false
  }
}

onMounted(async () => {
  await loadOptions()
  filters.orderId = await preferredOrderId()
  await load()
})

async function preferredOrderId() {
  try {
    const page = await client.value.costRuns({ period: filters.period })
    const run = page.items?.[0]
    if (run) {
      const detail = await client.value.costRun(run.id)
      const settlement = detail.settlements?.[0]
      if (settlement) {
        return settlement.orderId
      }
    }
  } catch {
    // 忽略：回退到工单列表首个
  }
  return options.orders[0]?.id || ''
}
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field">
          <span>工单</span>
          <select v-model="filters.orderId" aria-label="差异分析工单" @change="load">
            <option value="">请选择工单</option>
            <option v-for="item in options.orders" :key="item.id" :value="item.id">
              {{ item.orderNo }} · {{ item.materialCode }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>期间</span>
          <input v-model="filters.period" type="month" aria-label="差异期间" @change="load" />
        </label>
        <span v-if="selectedOrder" class="mom-muted" style="font-size: 11.5px;">
          {{ selectedOrder.materialName }} · 订单 {{ decimal(selectedOrder.quantity, 2) }} {{ selectedOrder.unit }}
        </span>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>实际成本</span>
        <strong>{{ money(summary.actual) }}</strong>
        <em>期初在制 + 本期归集</em>
      </div>
      <div class="mom-metric">
        <span>标准成本</span>
        <strong>{{ money(summary.standard) }}</strong>
        <em>已发布标准 × 完工数量</em>
      </div>
      <div class="mom-metric">
        <span>总差异</span>
        <strong :class="summary.variance <= 0 ? 'is-ok' : 'is-warn'">{{ money(summary.variance) }}</strong>
        <em>{{ summary.variance < 0 ? '有利差异（节约）' : summary.variance > 0 ? '不利差异（超支）' : '无差异' }}</em>
      </div>
      <div class="mom-metric">
        <span>差异项目</span>
        <strong>{{ summary.favorable }} / {{ summary.unfavorable }}</strong>
        <em>有利 / 不利</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在计算价差量差…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="差异分析加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.report || !state.report.variances.length"
      state="empty"
      title="暂无可分析的成本差异"
      description="差异在工单期末在制结清且存在已发布标准成本时生成；请先执行期间结算。"
    />

    <template v-else>
      <div class="mom-panel">
        <div class="mom-panel-head">
          <h3>价差 / 量差明细</h3>
          <span class="mom-muted">
            {{ state.report.orderNo }} · {{ state.report.period }} ·
            {{ percentPoint(state.report.actualTotal ? Math.abs(state.report.varianceTotal) / state.report.actualTotal * 100 : 0) }} 差异率
          </span>
        </div>
        <div class="mom-table-wrap">
          <table class="mom-table">
            <thead>
              <tr>
                <th>成本要素</th>
                <th>差异类型</th>
                <th class="mom-num">实际数量</th>
                <th class="mom-num">标准数量</th>
                <th class="mom-num">实际单价</th>
                <th class="mom-num">标准单价</th>
                <th style="min-width: 160px;">差异金额</th>
                <th>性质</th>
                <th class="mom-hide-sm">说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in state.report.variances" :key="item.id">
                <td>{{ elementLabel(item.element) }}</td>
                <td><StatusBadge kind="varianceType" :value="item.varianceType" /></td>
                <td class="mom-num">{{ decimal(item.actualQty, 4) }}</td>
                <td class="mom-num">{{ decimal(item.standardQty, 4) }}</td>
                <td class="mom-num">{{ decimal(item.actualRate, 4) }}</td>
                <td class="mom-num">{{ decimal(item.standardRate, 4) }}</td>
                <td>
                  <div class="mom-cost-bar" :class="{ 'is-favorable': item.favorable }">
                    <span :style="`width: ${barWidth(item)}`"></span>
                  </div>
                  <span
                    class="mom-num"
                    :class="item.favorable ? 'mom-ok-text' : 'mom-danger-text'"
                  >{{ money(item.amount) }}</span>
                </td>
                <td>
                  <span class="mom-badge" :class="item.favorable ? 'ok' : 'warn'">
                    {{ item.favorable ? '有利' : '不利' }}
                  </span>
                </td>
                <td class="mom-hide-sm mom-cell-sub">{{ item.remark || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="mom-table-foot">
          <span>差异口径：材料价差 = 实际金额 − 实际数量 × 标准单价；量差 = (实际数量 − 标准数量) × 标准单价</span>
          <span class="mom-muted">人工与制造费用按工资率 / 效率与耗费 / 产量拆分</span>
        </div>
      </div>
    </template>
  </section>
</template>
