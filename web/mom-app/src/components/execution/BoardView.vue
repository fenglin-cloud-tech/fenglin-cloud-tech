<script setup>
import { computed, inject, onMounted, reactive } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import { DEFECT_REASONS } from '../../constants'
import { integer, percent, timeText } from '../../format'

const { client } = inject('mom')

const state = reactive({ loading: true, error: '', data: null })

const summary = computed(() => state.data?.summary || {})
const hourly = computed(() => state.data?.hourly || [])
const workCenters = computed(() => state.data?.workCenters || [])
const defects = computed(() => (state.data?.defects || []).slice(0, 6))
const andons = computed(() => state.data?.andons || [])
const maxHourly = computed(() => Math.max(1, ...hourly.value.map(item => item.goodQty + item.defectQty)))
const maxDefect = computed(() => Math.max(1, ...defects.value.map(item => item.qty)))
const totalDefect = computed(() => defects.value.reduce((total, item) => total + item.qty, 0))

function defectLabel(code) {
  return (DEFECT_REASONS.find(item => item.value === code) || {}).label || code
}

async function load() {
  state.loading = true
  state.error = ''
  try {
    state.data = await client.value.executionDashboard()
  } catch (error) {
    state.error = error.message || '生产看板加载失败'
    state.data = null
  } finally {
    state.loading = false
  }
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <StatusState v-if="state.loading" title="正在汇总生产看板…" />
    <StatusState
      v-else-if="state.error"
      state="error"
      title="生产看板加载失败"
      :description="state.error"
      @retry="load"
    />
    <template v-else-if="state.data">
      <div class="mom-board-kpis">
        <div class="mom-board-kpi">
          <span>计划数量</span>
          <strong>{{ integer(summary.planQty) }}</strong>
          <em>当班派工合计</em>
        </div>
        <div class="mom-board-kpi">
          <span>良品产出</span>
          <strong class="is-ok">{{ integer(summary.goodQty) }}</strong>
          <em>完工率 {{ percent(summary.completionRate) }}</em>
        </div>
        <div class="mom-board-kpi">
          <span>直通率</span>
          <strong :class="summary.yieldRate >= 0.97 ? 'is-ok' : 'is-warn'">{{ percent(summary.yieldRate) }}</strong>
          <em>不良 {{ integer(summary.defectQty) }}</em>
        </div>
        <div class="mom-board-kpi">
          <span>在制工单</span>
          <strong>{{ integer(summary.activeOrders) }}</strong>
          <em>{{ integer(summary.operators) }} 名操作工在岗</em>
        </div>
        <div class="mom-board-kpi">
          <span>安灯未闭环</span>
          <strong :class="summary.highAndons ? 'is-danger' : 'is-warn'">{{ integer(summary.openAndons) }}</strong>
          <em>一级 {{ integer(summary.highAndons) }} 条</em>
        </div>
        <div class="mom-board-kpi">
          <span>看板刷新</span>
          <strong style="font-size: 15px;">{{ timeText(new Date().toISOString()) }}</strong>
          <em>演示数据 · 实时刷新</em>
        </div>
      </div>

      <div class="mom-board-layout">
        <div class="mom-card mom-board-chart">
          <div class="mom-panel-head">
            <h3>分时产出</h3>
            <div class="mom-legend">
              <span><i class="mom-dot is-done"></i>良品</span>
              <span><i class="mom-dot is-over"></i>不良</span>
            </div>
          </div>
          <div class="mom-bars">
            <div v-for="item in hourly" :key="item.hour" class="mom-bar-col">
              <div class="mom-bar-track">
                <span
                  class="mom-bar-good"
                  :style="{ height: `${Math.round((item.goodQty / maxHourly) * 100)}%` }"
                ></span>
                <span
                  class="mom-bar-defect"
                  :style="{ height: `${Math.max(2, Math.round((item.defectQty / maxHourly) * 100))}%` }"
                ></span>
              </div>
              <b>{{ item.hour }}</b>
              <em>{{ integer(item.goodQty) }}</em>
            </div>
          </div>
          <div class="mom-board-foot">
            <span>峰值 {{ integer(maxHourly) }} 件 / 小时</span>
            <span class="mom-muted">按报工时间聚合，含返工后合格数量</span>
          </div>
        </div>

        <div class="mom-card mom-board-side">
          <div class="mom-panel-head">
            <h3>安灯动态</h3>
            <span class="mom-muted" style="font-size: 10.5px;">未闭环异常</span>
          </div>
          <div v-if="!andons.length" class="mom-inline-empty">暂无未闭环异常</div>
          <div v-else class="mom-board-andon-list">
            <div v-for="item in andons" :key="item.id" class="mom-board-andon">
              <div class="mom-inline-meta">
                <StatusBadge kind="andonType" :value="item.type" />
                <StatusBadge kind="andonLevel" :value="item.level" />
              </div>
              <p>{{ item.description }}</p>
              <span class="mom-muted">{{ item.workCenterName }} · {{ timeText(item.raisedAt) }}</span>
            </div>
          </div>
        </div>
      </div>

      <div class="mom-board-layout">
        <div class="mom-card">
          <div class="mom-panel-head">
            <h3>工作中心进度</h3>
            <span class="mom-muted" style="font-size: 10.5px;">按派工计划与报工数量</span>
          </div>
          <div class="mom-center-list">
            <div v-for="row in workCenters" :key="row.workCenterCode" class="mom-center-row">
              <div class="mom-center-name">
                <strong>{{ row.workCenterName }}</strong>
                <code class="mom-cell-no">{{ row.workCenterCode }}</code>
              </div>
              <div class="mom-progress-cell">
                <div class="mom-progress">
                  <span :style="{ width: `${Math.min(100, Math.round(row.progress * 100))}%` }"></span>
                </div>
                <span class="mom-progress-text">{{ percent(row.progress) }}</span>
              </div>
              <span class="mom-num">{{ integer(row.goodQty) }} / {{ integer(row.planQty) }}</span>
            </div>
          </div>
        </div>

        <div class="mom-card">
          <div class="mom-panel-head">
            <h3>不良帕累托</h3>
            <span class="mom-muted" style="font-size: 10.5px;">累计 {{ integer(totalDefect) }} 件</span>
          </div>
          <div class="mom-pareto">
            <div v-for="item in defects" :key="item.reason" class="mom-pareto-row">
              <span class="mom-pareto-label">{{ defectLabel(item.reason) }}</span>
              <div class="mom-pareto-track">
                <span :style="{ width: `${Math.round((item.qty / maxDefect) * 100)}%` }"></span>
              </div>
              <b>{{ integer(item.qty) }}</b>
            </div>
          </div>
        </div>
      </div>
    </template>
  </section>
</template>
