<script setup>
import { computed, onMounted, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { COST_ELEMENTS } from '../../constants'
import { decimal, money, percentPoint, today } from '../../format'
import { useCostOptions } from './useCostOptions'

const { client, showToast, options, loadOptions } = useCostOptions()

const filters = reactive({ orderId: '', period: today().slice(0, 7), quantity: '' })
const state = reactive({ loading: false, error: '', data: null })

const selectedOrder = computed(() =>
  options.orders.find(item => item.id === filters.orderId) || null)

const levels = computed(() => {
  const rows = state.data?.lines || []
  const grouped = new Map()
  rows.forEach(line => {
    if (!grouped.has(line.level)) {
      grouped.set(line.level, [])
    }
    grouped.get(line.level).push(line)
  })
  return [...grouped.entries()].sort((left, right) => left[0] - right[0])
    .map(([level, items]) => ({
      level,
      items: items.slice().sort((left, right) =>
        `${left.element}${left.materialCode}`.localeCompare(`${right.element}${right.materialCode}`)),
      amount: items.reduce((total, item) => total + Number(item.amount || 0), 0)
    }))
})

const summary = computed(() => {
  const data = state.data
  if (!data) {
    return { total: 0, material: 0, labor: 0, overhead: 0, unit: 0, qty: 0, levels: 0 }
  }
  return {
    total: data.totalCost,
    material: data.materialCost,
    labor: data.laborCost,
    overhead: data.overheadCost,
    unit: data.unitCost,
    qty: data.quantity,
    levels: levels.value.length
  }
})

function elementLabel(element) {
  return COST_ELEMENTS.find(item => item.value === element)?.label || element
}

async function load() {
  if (!filters.orderId) {
    state.data = null
    return
  }
  state.loading = true
  state.error = ''
  try {
    state.data = await client.value.costRestoration(
      filters.orderId,
      filters.period,
      filters.quantity === '' ? undefined : filters.quantity
    )
  } catch (error) {
    state.error = error.message || '成本还原失败'
    state.data = null
    showToast(error.message || '成本还原失败')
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
          <select v-model="filters.orderId" aria-label="成本还原工单" @change="load">
            <option value="">请选择工单</option>
            <option v-for="item in options.orders" :key="item.id" :value="item.id">
              {{ item.orderNo }} · {{ item.materialCode }}
            </option>
          </select>
        </label>
        <label class="mom-field">
          <span>期间</span>
          <input v-model="filters.period" type="month" aria-label="还原期间" @change="load" />
        </label>
        <label class="mom-field">
          <span>还原数量</span>
          <input
            v-model="filters.quantity"
            type="number"
            min="0"
            step="0.01"
            placeholder="默认订单数量"
            aria-label="还原数量"
            @change="load"
          />
        </label>
        <span v-if="selectedOrder" class="mom-muted" style="font-size: 11.5px;">
          {{ selectedOrder.materialName }} · {{ selectedOrder.status }}
        </span>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="load">重新还原</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>还原总成本</span>
        <strong>{{ money(summary.total) }}</strong>
        <em>{{ decimal(summary.qty, 4) }} {{ selectedOrder?.unit || '件' }} · 单件 {{ money(summary.unit) }}</em>
      </div>
      <div class="mom-metric">
        <span>材料成本</span>
        <strong>{{ money(summary.material) }}</strong>
        <em>{{ percentPoint(summary.total ? summary.material / summary.total * 100 : 0) }} 占比</em>
      </div>
      <div class="mom-metric">
        <span>人工成本</span>
        <strong>{{ money(summary.labor) }}</strong>
        <em>{{ percentPoint(summary.total ? summary.labor / summary.total * 100 : 0) }} 占比</em>
      </div>
      <div class="mom-metric">
        <span>制造费用</span>
        <strong>{{ money(summary.overhead) }}</strong>
        <em>{{ percentPoint(summary.total ? summary.overhead / summary.total * 100 : 0) }} 占比</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在按标准成本逐层还原…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="成本还原失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.data"
      state="empty"
      title="请选择工单"
      description="成本还原以工单物料在当期的已发布标准成本为基准，逐层展开组件与工序成本。"
    />

    <template v-else>
      <div class="mom-panel">
        <div class="mom-panel-head">
          <h3>成本还原层级</h3>
          <span class="mom-muted">
            {{ state.data.orderNo }} · {{ state.data.materialCode }} · {{ state.data.period }} ·
            {{ summary.levels }} 层
          </span>
        </div>
        <div class="mom-table-wrap">
          <table class="mom-table">
            <thead>
              <tr>
                <th>层级</th>
                <th>要素</th>
                <th>组件 / 成本对象</th>
                <th class="mom-num">还原数量</th>
                <th class="mom-num">单位成本</th>
                <th class="mom-num">还原金额</th>
                <th class="mom-hide-sm">说明</th>
              </tr>
            </thead>
            <tbody>
              <template v-for="group in levels" :key="group.level">
                <tr class="mom-restoration-level">
                  <td colspan="7">
                    <span class="mom-cost-level">
                      第 {{ group.level + 1 }} 层
                      <span class="mom-muted">· {{ group.items.length }} 项 · {{ money(group.amount) }}</span>
                    </span>
                  </td>
                </tr>
                <tr v-for="(line, index) in group.items" :key="`${group.level}-${index}-${line.materialCode}-${line.element}`">
                  <td class="mom-num">{{ line.level + 1 }}</td>
                  <td><StatusBadge kind="costElement" :value="line.element" /></td>
                  <td>
                    <div class="mom-cell-title" :style="`padding-left: ${line.level * 16}px`">
                      <code class="mom-cell-no">{{ line.materialCode }}</code>
                      <span class="mom-cell-sub">{{ line.materialName }}</span>
                    </div>
                  </td>
                  <td class="mom-num">{{ decimal(line.quantity, 4) }}</td>
                  <td class="mom-num">{{ decimal(line.unitCost, 4) }}</td>
                  <td class="mom-num">{{ money(line.amount) }}</td>
                  <td class="mom-hide-sm mom-cell-sub">{{ line.remark || elementLabel(line.element) }}</td>
                </tr>
              </template>
            </tbody>
          </table>
        </div>
        <div class="mom-table-foot">
          <span>还原口径：组件存在已发布标准成本时继续向下展开，否则保留在当前层</span>
          <span class="mom-muted">标准 {{ state.data.standardId || '—' }}</span>
        </div>
      </div>
    </template>
  </section>
</template>
