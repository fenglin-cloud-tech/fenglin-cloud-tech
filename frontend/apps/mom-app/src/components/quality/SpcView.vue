<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import { decimal, integer, percent } from '../../format'

const { client } = inject('mom')

const state = reactive({ loading: true, error: '', items: [] })
const active = ref('')

const chart = computed(() => state.items.find(item => item.key === active.value) || state.items[0] || null)

const WIDTH = 840
const HEIGHT = 320
const PAD = { left: 54, right: 24, top: 22, bottom: 38 }

const scale = computed(() => {
  const data = chart.value
  if (!data) {
    return null
  }
  const values = data.points.map(item => item.value)
  const all = [...values, data.usl, data.lsl, data.ucl, data.lcl, data.cl].filter(value => Number.isFinite(value))
  let min = Math.min(...all)
  let max = Math.max(...all)
  if (min === max) {
    min -= 1
    max += 1
  }
  const pad = (max - min) * 0.12
  min -= pad
  max += pad
  const innerWidth = WIDTH - PAD.left - PAD.right
  const innerHeight = HEIGHT - PAD.top - PAD.bottom
  return {
    min,
    max,
    x: index => PAD.left + (data.points.length <= 1 ? innerWidth / 2 : (index / (data.points.length - 1)) * innerWidth),
    y: value => PAD.top + ((max - value) / (max - min)) * innerHeight
  }
})

const mean = computed(() => {
  const points = chart.value?.points || []
  if (!points.length) {
    return 0
  }
  return points.reduce((total, item) => total + item.value, 0) / points.length
})

const outCount = computed(() => (chart.value?.points || []).filter(item => item.outOfControl).length)

const guideLines = computed(() => {
  const data = chart.value
  if (!data) {
    return []
  }
  return [
    { key: 'usl', label: 'USL', value: data.usl, tone: 'danger' },
    { key: 'ucl', label: 'UCL', value: data.ucl, tone: 'warn' },
    { key: 'cl', label: 'CL', value: data.cl, tone: 'base' },
    { key: 'lcl', label: 'LCL', value: data.lcl, tone: 'warn' },
    { key: 'lsl', label: 'LSL', value: data.lsl, tone: 'danger' }
  ]
})

const polyline = computed(() => {
  const data = chart.value
  if (!data || !scale.value) {
    return ''
  }
  return data.points.map((item, index) => `${scale.value.x(index)},${scale.value.y(item.value)}`).join(' ')
})

async function load() {
  state.loading = true
  state.error = ''
  try {
    const result = await client.value.spcCharts()
    state.items = result.items || []
    if (!active.value && state.items.length) {
      active.value = state.items[0].key
    }
  } catch (error) {
    state.error = error.message || 'SPC 控制图加载失败'
    state.items = []
  } finally {
    state.loading = false
  }
}

onMounted(load)
</script>

<template>
  <section class="mom-stack">
    <StatusState v-if="state.loading" title="正在加载 SPC 控制图…" />
    <StatusState v-else-if="state.error" state="error" title="SPC 控制图加载失败" :description="state.error" @retry="load" />
    <StatusState v-else-if="!state.items.length" state="empty" title="暂无 SPC 控制图" description="请先在质量特性上配置抽样与监控规则。" />

    <template v-else>
      <div class="mom-tabs mom-card" style="padding: 8px 13px;">
        <button
          v-for="item in state.items"
          :key="item.key"
          class="mom-tab"
          :class="{ active: active === item.key }"
          type="button"
          @click="active = item.key"
        >
          {{ item.name }}
          <em>{{ item.chartType }}</em>
        </button>
        <span class="mom-tabs-note">X̄-R 控制图 · 子组 n={{ chart?.sampleSize || 5 }}</span>
      </div>

      <div v-if="chart" class="mom-board-layout">
        <div class="mom-card mom-spc-card">
          <div class="mom-panel-head">
            <div>
              <h3>{{ chart.name }}（{{ chart.unit }}）</h3>
              <p class="mom-muted" style="margin: 3px 0 0; font-size: 11px;">
                {{ chart.workCenter }} · {{ chart.equipment }} · 规格 {{ chart.lsl }} ~ {{ chart.usl }} {{ chart.unit }}
              </p>
            </div>
            <div class="mom-legend">
              <span><i class="mom-dot is-planned"></i>受控点</span>
              <span><i class="mom-dot is-over"></i>越限点</span>
              <span><i class="mom-line-key"></i>UCL / LCL</span>
            </div>
          </div>
          <div class="mom-spc-chart">
            <svg :viewBox="`0 0 ${WIDTH} ${HEIGHT}`" role="img" :aria-label="`${chart.name} 控制图`">
              <line
                v-for="line in guideLines"
                :key="line.key"
                :x1="PAD.left"
                :x2="WIDTH - PAD.right"
                :y1="scale.y(line.value)"
                :y2="scale.y(line.value)"
                :class="`mom-spc-line is-${line.tone}`"
              />
              <text
                v-for="line in guideLines"
                :key="`${line.key}-label`"
                :x="WIDTH - PAD.right + 4"
                :y="scale.y(line.value) + 3"
                class="mom-spc-line-label"
                :class="`is-${line.tone}`"
              >{{ line.label }}</text>

              <line
                v-for="tick in 5"
                :key="`grid-${tick}`"
                :x1="PAD.left"
                :x2="WIDTH - PAD.right"
                :y1="PAD.top + ((tick - 1) / 4) * (HEIGHT - PAD.top - PAD.bottom)"
                :y2="PAD.top + ((tick - 1) / 4) * (HEIGHT - PAD.top - PAD.bottom)"
                class="mom-spc-grid"
              />

              <polyline :points="polyline" class="mom-spc-polyline" />

              <g v-for="(item, index) in chart.points" :key="index">
                <circle
                  :cx="scale.x(index)"
                  :cy="scale.y(item.value)"
                  :r="item.outOfControl ? 4.6 : 3.2"
                  :class="item.outOfControl ? 'mom-spc-point is-out' : 'mom-spc-point'"
                />
                <text
                  v-if="item.outOfControl"
                  :x="scale.x(index)"
                  :y="scale.y(item.value) - 10"
                  class="mom-spc-point-label"
                >{{ item.value }}</text>
              </g>

              <text
                v-for="(item, index) in chart.points"
                :key="`x-${index}`"
                :x="scale.x(index)"
                :y="HEIGHT - 16"
                class="mom-spc-axis"
              >{{ index + 1 }}</text>
              <text :x="PAD.left - 8" :y="PAD.top + 4" class="mom-spc-axis" text-anchor="end">{{ scale.max.toFixed(2) }}</text>
              <text :x="PAD.left - 8" :y="HEIGHT - PAD.bottom" class="mom-spc-axis" text-anchor="end">{{ scale.min.toFixed(2) }}</text>
            </svg>
          </div>
          <div class="mom-spc-foot">
            <span>均值 {{ decimal(mean, 3) }} {{ chart.unit }} · σ {{ chart.sigma }}</span>
            <span :class="outCount ? 'mom-danger-text' : 'mom-muted'">
              越限点 {{ integer(outCount) }} 个，需触发异常处置与原因分析
            </span>
          </div>
        </div>

        <div class="mom-card mom-spc-side">
          <div class="mom-panel-head"><h3>过程能力</h3></div>
          <div class="mom-spc-kpis">
            <div><span>Cp</span><strong>{{ decimal(chart.cp, 2) }}</strong></div>
            <div><span>Cpk</span><strong :class="chart.cpk >= 1.33 ? 'is-ok' : 'is-warn'">{{ decimal(chart.cpk, 2) }}</strong></div>
            <div><span>受控率</span><strong>{{ percent((chart.points.length - outCount) / (chart.points.length || 1)) }}</strong></div>
            <div><span>子组大小</span><strong>{{ integer(chart.sampleSize) }}</strong></div>
          </div>
          <div class="mom-spc-rules">
            <h4>判异规则</h4>
            <p>1 点超出 UCL / LCL 即判异，需立即隔离在制品并通知工艺与质量。</p>
            <p>连续 7 点位于中心线同侧、连续 6 点递增或递减时提示过程漂移。</p>
            <p>2 / 3 点落在 2σ 区域外时触发趋势预警，建议复核设备参数与来料批次。</p>
          </div>
          <div class="mom-spc-tip">
            当前监控：{{ chart.workCenter }} · {{ chart.equipment }}。Cpk ≥ 1.33 视为过程能力充足，
            1.00 ~ 1.33 需持续改进。
          </div>
        </div>
      </div>
    </template>
  </section>
</template>
