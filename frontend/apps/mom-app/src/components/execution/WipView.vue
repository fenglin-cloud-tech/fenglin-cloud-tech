<script setup>
import { inject, onMounted, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { DISPATCH_STATUSES, WORK_CENTER_LABELS } from '../../constants'
import { dateText, integer, percent, today } from '../../format'

const { client } = inject('mom')

const state = reactive({ loading: true, error: '', items: [], total: 0 })
const summary = reactive({
  orders: 0, active: 0, inputQty: 0, goodQty: 0, defectQty: 0, avgProgress: 0, delayed: 0
})
const filters = reactive({ keyword: '', status: '', workCenter: '' })
const workCenters = Object.entries(WORK_CENTER_LABELS).map(([value, label]) => ({ value, label }))

async function load() {
  state.loading = true
  state.error = ''
  try {
    const data = await client.value.wipRows({
      keyword: filters.keyword.trim(),
      status: filters.status,
      workCenter: filters.workCenter
    })
    state.items = data.items || []
    state.total = data.total || 0
    Object.assign(summary, data.summary || {})
  } catch (error) {
    state.error = error.message || '在制进度加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

let searchTimer = null
function onKeywordInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function resetFilters() {
  filters.keyword = ''
  filters.status = ''
  filters.workCenter = ''
  load()
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-toolbar-group">
        <label class="mom-field mom-search">
          <span class="mom-sr-only">搜索在制工单</span>
          <input v-model="filters.keyword" type="search" placeholder="搜索工单、物料或工作中心" @input="onKeywordInput" />
        </label>
        <label class="mom-field">
          <span>状态</span>
          <select v-model="filters.status" aria-label="按在制状态筛选" @change="load">
            <option value="">全部状态</option>
            <option v-for="item in DISPATCH_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="mom-field">
          <span>工作中心</span>
          <select v-model="filters.workCenter" aria-label="按工作中心筛选" @change="load">
            <option value="">全部工作中心</option>
            <option v-for="item in workCenters" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="mom-toolbar-group">
        <button class="mom-btn small" type="button" @click="resetFilters">重置</button>
        <button class="mom-btn small" type="button" @click="load">刷新</button>
      </div>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>在制工单</span>
        <strong>{{ integer(summary.active) }}</strong>
        <em>共 {{ integer(summary.orders) }} 张，逾期 {{ integer(summary.delayed) }} 张</em>
      </div>
      <div class="mom-metric">
        <span>投入数量</span>
        <strong>{{ integer(summary.inputQty) }}</strong>
        <em>良品 {{ integer(summary.goodQty) }} · 不良 {{ integer(summary.defectQty) }}</em>
      </div>
      <div class="mom-metric">
        <span>平均进度</span>
        <strong :class="summary.avgProgress >= 0.7 ? 'is-ok' : 'is-warn'">{{ percent(summary.avgProgress) }}</strong>
        <em>按报工数量 / 计划数量</em>
      </div>
      <div class="mom-metric">
        <span>逾期在制</span>
        <strong :class="summary.delayed ? 'is-danger' : ''">{{ integer(summary.delayed) }}</strong>
        <em>计划结束早于 {{ today() }} 且未完工</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在加载在制进度…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="在制进度加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!state.items.length"
      state="empty"
      title="没有在制记录"
      description="调整筛选条件；工单派工并报工后会形成在制记录。"
    >
      <template #action>
        <button class="mom-btn" type="button" @click="resetFilters">清空筛选</button>
      </template>
    </StatusState>

    <div v-else class="mom-card">
      <div class="mom-table-wrap">
        <table class="mom-table">
          <thead>
            <tr>
              <th>工单 / 物料</th>
              <th>当前工序</th>
              <th>工作中心</th>
              <th>投入</th>
              <th>良品 / 不良</th>
              <th>进度</th>
              <th class="mom-hide-md">在制时长</th>
              <th class="mom-hide-md">计划结束</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in state.items" :key="row.id">
              <td>
                <div class="mom-cell-title">
                  <code class="mom-cell-no">{{ row.orderNo }}</code>
                  <span class="mom-cell-sub">{{ row.materialCode }} · {{ row.materialName }}</span>
                </div>
              </td>
              <td>{{ row.operationName }}</td>
              <td>{{ row.workCenterName }}</td>
              <td class="mom-num">{{ integer(row.inputQty) }}</td>
              <td class="mom-num">
                <span class="mom-strong">{{ integer(row.goodQty) }}</span>
                <span class="mom-muted"> / </span>
                <span :class="row.defectQty ? 'mom-danger-text' : 'mom-muted'">{{ integer(row.defectQty) }}</span>
              </td>
              <td>
                <div class="mom-progress-cell">
                  <div class="mom-progress">
                    <span
                      :style="{ width: `${Math.min(100, Math.round(row.progress * 100))}%` }"
                      :class="{ 'is-late': row.planEnd && row.planEnd < today() && row.progress < 1 }"
                    ></span>
                  </div>
                  <span class="mom-progress-text">{{ percent(row.progress) }}</span>
                </div>
              </td>
              <td class="mom-hide-md mom-num">{{ integer(row.wipAgeHours) }} h</td>
              <td class="mom-hide-md mom-num">{{ dateText(row.planEnd) }}</td>
              <td><StatusBadge kind="dispatch" :value="row.status" /></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="mom-table-foot">
        <span>在制进度按报工数量实时回写，进度条红色表示已逾期</span>
        <span class="mom-muted">数据口径与车间报工一致，可按工作中心下钻</span>
      </div>
    </div>
  </section>
</template>
