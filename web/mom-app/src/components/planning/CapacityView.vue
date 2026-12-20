<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import { hours, integer, percent } from '../../format'

const { client } = inject('mom')

const state = reactive({ loading: true, error: '', data: null })

const summary = computed(() => state.data?.summary || {})
const weeks = computed(() => state.data?.weeks || [])
const rows = computed(() => state.data?.rows || [])

async function load() {
  state.loading = true
  state.error = ''
  try {
    state.data = await client.value.capacity()
  } catch (error) {
    state.error = error.message || '产能负荷加载失败'
    state.data = null
  } finally {
    state.loading = false
  }
}

function barHeight(cell) {
  return `${Math.min(100, Math.max(4, cell.utilization * 100))}%`
}

function cellLabel(cell) {
  return `${cell.loadHours}h / ${cell.capacityHours}h`
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <div class="mom-toolbar mom-card">
      <div class="mom-legend">
        <span><i class="mom-dot is-idle"></i>富余 &lt; 85%</span>
        <span><i class="mom-dot is-saturated"></i>饱和 85%–100%</span>
        <span><i class="mom-dot is-over"></i>超载 &gt; 100%</span>
      </div>
      <button class="mom-btn small" type="button" @click="load">刷新</button>
    </div>

    <div class="mom-metric-grid">
      <div class="mom-metric">
        <span>平均负荷率</span>
        <strong>{{ percent(summary.avgUtilization) }}</strong>
        <em>{{ weeks.length }} 周滚动窗口</em>
      </div>
      <div class="mom-metric">
        <span>超载工作中心 · 周</span>
        <strong :class="{ 'is-danger': summary.overloadCount > 0 }">{{ integer(summary.overloadCount) }}</strong>
        <em>负荷超过可用产能</em>
      </div>
      <div class="mom-metric">
        <span>总负荷 / 总产能</span>
        <strong>{{ hours(summary.totalLoad) }} / {{ hours(summary.totalCapacity) }}</strong>
        <em>按工作中心周产能汇总</em>
      </div>
      <div class="mom-metric">
        <span>瓶颈工作中心</span>
        <strong>{{ summary.bottleneck || '—' }}</strong>
        <em>优先安排加班或外协</em>
      </div>
    </div>

    <StatusState v-if="state.loading" title="正在计算产能负荷…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="产能负荷加载失败"
      :description="state.error"
      @retry="load"
    />
    <StatusState
      v-else-if="!rows.length"
      state="empty"
      title="暂无产能负荷数据"
      description="确认工作中心产能与已下达工单后重新计算。"
    />

    <div v-else class="mom-card mom-cap-card">
      <div class="mom-panel-head">
        <h3>工作中心产能负荷</h3>
        <span class="mom-muted">柱高为负荷率，红色为超载；数字为负荷工时 / 可用产能</span>
      </div>
      <div class="mom-cap-scroll">
        <div
          class="mom-cap-grid"
          :style="{ gridTemplateColumns: `170px repeat(${weeks.length}, minmax(92px, 1fr))` }"
        >
          <div class="mom-cap-corner">工作中心</div>
          <div v-for="week in weeks" :key="week.key" class="mom-cap-week">
            <strong>{{ week.label }}</strong>
            <span>{{ week.range }}</span>
          </div>

          <template v-for="row in rows" :key="row.workCenterCode">
            <div class="mom-cap-label">
              <strong>{{ row.workCenterName }}</strong>
              <code>{{ row.workCenterCode }}</code>
              <span
                class="mom-cap-total"
                :class="{ 'is-over': row.utilization > 1, 'is-warn': row.utilization > 0.85 && row.utilization <= 1 }"
              >
                综合 {{ percent(row.utilization) }}
              </span>
            </div>
            <div
              v-for="cell in row.cells"
              :key="`${row.workCenterCode}-${cell.week}`"
              class="mom-cap-cell"
              :class="`is-${cell.state.toLowerCase()}`"
              :title="`${row.workCenterName} ${cell.label}：${cellLabel(cell)}`"
            >
              <span class="mom-cap-value">{{ percent(cell.utilization) }}</span>
              <div class="mom-cap-track">
                <div class="mom-cap-bar" :style="{ height: barHeight(cell) }"></div>
                <span v-if="cell.state === 'OVER'" class="mom-cap-over-mark">超载</span>
              </div>
              <em>{{ cell.loadHours }}h / {{ cell.capacityHours }}h</em>
            </div>
          </template>
        </div>
      </div>
      <div class="mom-table-foot">
        <span>超载周次建议调整 APS 排程、增加班次或外协；负荷率 ≥ 85% 视为饱和</span>
        <span class="mom-muted">数据随 APS 排程结果刷新</span>
      </div>
    </div>
  </section>
</template>
