<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { RISK_LEVELS } from '../../constants'
import { integer } from '../../format'

const { client } = inject('grc')

const list = reactive({ items: [], loading: true, error: '' })
const filters = reactive({ keyword: '', level: 'ALL', department: 'ALL' })
const cell = ref({ likelihood: 0, impact: 0 })

const base = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return list.items.filter(item => {
    if (filters.level !== 'ALL' && item.level !== filters.level) return false
    if (filters.department !== 'ALL' && item.department !== filters.department) return false
    if (!keyword) return true
    return `${item.code} ${item.name} ${item.process} ${item.department} ${item.owner}`
      .toLowerCase()
      .includes(keyword)
  })
})

const filtered = computed(() =>
  base.value.filter(item => {
    if (cell.value.likelihood && item.likelihood !== cell.value.likelihood) return false
    if (cell.value.impact && item.impact !== cell.value.impact) return false
    return true
  })
)

const departments = computed(() => [...new Set(list.items.map(item => item.department))])

const stats = computed(() => {
  const items = list.items
  return {
    total: items.length,
    high: items.filter(item => ['HIGH', 'CRITICAL'].includes(item.level)).length,
    controls: items.reduce((sum, item) => sum + item.controlCount, 0),
    residual: items.length
      ? Math.round(items.reduce((sum, item) => sum + item.residualScore, 0) / items.length)
      : 0
  }
})

const rows = computed(() =>
  [5, 4, 3, 2, 1].map(impact => ({
    impact,
    cells: [1, 2, 3, 4, 5].map(likelihood => {
      const items = base.value.filter(item => item.likelihood === likelihood && item.impact === impact)
      const score = likelihood * impact
      return {
        likelihood,
        impact,
        items,
        score,
        tone: score >= 20 ? 'critical' : score >= 12 ? 'high' : score >= 6 ? 'medium' : 'low'
      }
    })
  }))
)

function toggleCell(likelihood, impact) {
  cell.value =
    cell.value.likelihood === likelihood && cell.value.impact === impact
      ? { likelihood: 0, impact: 0 }
      : { likelihood, impact }
}

async function load() {
  list.loading = true
  list.error = ''
  try {
    list.items = await client.auditRisks()
  } catch (e) {
    list.error = e.message || '风险矩阵加载失败'
  } finally {
    list.loading = false
  }
}

function levelTone(level) {
  return level === 'CRITICAL' ? 'danger' : RISK_LEVELS.find(item => item.value === level)?.tone || 'gray'
}

onMounted(load)
</script>

<template>
  <div>
    <div class="grc-stat-grid">
      <div class="grc-stat"><span class="grc-stat-label">评估风险</span><div class="grc-stat-value">{{ integer(stats.total) }}</div><div class="grc-stat-foot"><span>覆盖核心流程</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">高及重大风险</span><div class="grc-stat-value">{{ integer(stats.high) }}</div><div class="grc-stat-foot"><span class="grc-danger-text">纳入年度审计计划</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">关联控制点</span><div class="grc-stat-value">{{ integer(stats.controls) }}</div><div class="grc-stat-foot"><span>预防性与检查性</span></div></div>
      <div class="grc-stat"><span class="grc-stat-label">平均剩余风险</span><div class="grc-stat-value">{{ stats.residual }}<span class="grc-muted" style="font-size: 12px;"> / 25</span></div><div class="grc-stat-foot"><span>控制运行后</span></div></div>
    </div>

    <section class="grc-toolbar">
      <div class="grc-inline-filters">
        <label class="grc-field grc-search">
          <span class="grc-field-label">关键词</span>
          <input v-model="filters.keyword" class="grc-input" type="search" placeholder="风险、流程、部门或责任人" aria-label="风险矩阵关键词" />
        </label>
        <label class="grc-field">
          <span class="grc-field-label">风险等级</span>
          <select v-model="filters.level" class="grc-select" aria-label="风险矩阵等级">
            <option value="ALL">全部等级</option>
            <option v-for="item in RISK_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="grc-field">
          <span class="grc-field-label">责任部门</span>
          <select v-model="filters.department" class="grc-select" aria-label="风险矩阵部门">
            <option value="ALL">全部部门</option>
            <option v-for="item in departments" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <button v-if="cell.likelihood" class="grc-btn" type="button" @click="cell = { likelihood: 0, impact: 0 }">
          清除矩阵筛选（{{ cell.likelihood }} × {{ cell.impact }}）
        </button>
        <span class="grc-toolbar-note">点击矩阵单元格筛选风险</span>
      </div>
    </section>

    <StatusState v-if="list.loading" state="loading" title="正在评估风险矩阵…" />
    <StatusState v-else-if="list.error" state="error" title="风险矩阵加载失败" :description="list.error" @retry="load" />
    <template v-else>
      <section class="grc-card" style="margin-bottom: 14px;">
        <header class="grc-card-head"><h2>五级风险矩阵</h2><span class="grc-head-note">影响（纵）× 可能性（横），分值 1-25</span></header>
        <div class="grc-card-body">
          <div class="grc-matrix-wrap">
            <div class="grc-risk-matrix" role="grid" aria-label="风险矩阵">
              <div class="grc-matrix-corner">影响 \ 可能性</div>
              <div v-for="likelihood in [1, 2, 3, 4, 5]" :key="`axis-${likelihood}`" class="grc-matrix-axis">
                可能性 {{ likelihood }}
              </div>
              <template v-for="row in rows" :key="`row-${row.impact}`">
                <div class="grc-matrix-axis">影响 {{ row.impact }}</div>
                <button
                  v-for="item in row.cells"
                  :key="`${item.likelihood}-${item.impact}`"
                  class="grc-matrix-cell"
                  :class="[`s-${item.tone}`, { 'is-active': cell.likelihood === item.likelihood && cell.impact === item.impact }]"
                  type="button"
                  :aria-label="`可能性 ${item.likelihood} 影响 ${item.impact}，${item.items.length} 项风险`"
                  @click="toggleCell(item.likelihood, item.impact)"
                >
                  <strong>{{ item.score }}</strong>
                  <span>{{ item.items.length ? `${item.items.length} 项风险` : '—' }}</span>
                  <code v-if="item.items.length">{{ item.items.map(risk => risk.code).join(' / ') }}</code>
                </button>
              </template>
            </div>
          </div>
        </div>
      </section>

      <StatusState v-if="!filtered.length" state="empty" title="该矩阵区间暂无风险" description="清除矩阵筛选或调整部门、等级后重试。" />
      <div v-else class="grc-table-wrap">
        <table class="grc-table is-wide" aria-label="风险矩阵明细">
          <thead>
            <tr>
              <th>风险事项</th>
              <th style="width: 116px;">流程</th>
              <th style="width: 116px;">责任部门</th>
              <th class="grc-cell-amount" style="width: 68px;">固有</th>
              <th class="grc-cell-amount" style="width: 68px;">剩余</th>
              <th style="width: 82px;">等级</th>
              <th class="grc-cell-amount" style="width: 72px;">控制点</th>
              <th style="width: 76px;">责任人</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in filtered" :key="item.code">
              <td>
                <div class="grc-cell-main">
                  <strong>{{ item.name }}</strong>
                  <span class="grc-cell-sub">{{ item.code }}</span>
                </div>
              </td>
              <td>{{ item.process }}</td>
              <td>{{ item.department }}</td>
              <td class="grc-cell-amount grc-num">{{ item.inherentScore }}</td>
              <td class="grc-cell-amount grc-num">{{ item.residualScore }}</td>
              <td><StatusBadge :label="item.levelLabel" :tone="levelTone(item.level)" /></td>
              <td class="grc-cell-amount grc-num">{{ item.controlCount }}</td>
              <td>{{ item.owner }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
  </div>
</template>
