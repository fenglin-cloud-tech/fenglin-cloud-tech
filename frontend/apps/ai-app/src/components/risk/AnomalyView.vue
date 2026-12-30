<script setup>
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import AnomalyChart from './AnomalyChart.vue'
import StatusState from '../StatusState.vue'
import { ANOMALY_LEVELS, ANOMALY_STATUSES, RISK_LEVEL_MAP } from '../../constants'
import { formatDateTime, formatNumber } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 }
})

const { client } = inject('ai')

const overview = ref(null)
const loading = ref(false)
const error = ref('')
const level = ref('ALL')
const status = ref('ALL')
const keyword = ref('')

const selectedId = ref('')
const detail = ref(null)
const detailLoading = ref(false)
const detailError = ref('')

let searchTimer = null

const items = computed(() => overview.value?.items || [])
const summary = computed(() => overview.value?.summary || {})

const severity = {
  P1: { label: 'P1 紧急', tone: 'danger' },
  P2: { label: 'P2 重要', tone: 'warn' },
  P3: { label: 'P3 关注', tone: 'info' }
}

const statusMeta = {
  OPEN: { label: '待确认', tone: 'warn' },
  CONFIRMED: { label: '已确认', tone: 'danger' },
  IGNORED: { label: '已忽略', tone: 'soft' }
}

function levelMeta(value) {
  return severity[value] || severity.P3
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await client.value.anomalies({
      level: level.value,
      status: status.value,
      keyword: keyword.value.trim()
    })
    const exists = items.value.some(item => item.id === selectedId.value)
    if (!exists) {
      const first = items.value[0]
      if (first) {
        openDetail(first.id)
      } else {
        selectedId.value = ''
        detail.value = null
      }
    }
  } catch (e) {
    error.value = e.message || '异常检测列表加载失败'
  } finally {
    loading.value = false
  }
}

async function openDetail(id) {
  selectedId.value = id
  detail.value = null
  detailError.value = ''
  detailLoading.value = true
  try {
    detail.value = await client.value.anomaly(id)
  } catch (e) {
    detailError.value = e.message || '异常详情加载失败'
  } finally {
    detailLoading.value = false
  }
}

function changeLevel(event) {
  level.value = event.target.value
  load()
}

function changeStatus(event) {
  status.value = event.target.value
  load()
}

function onKeywordInput(event) {
  keyword.value = event.target.value
  clearTimeout(searchTimer)
  searchTimer = setTimeout(load, 280)
}

function refresh() {
  load()
}

watch(() => props.refreshToken, refresh)
onMounted(load)
onBeforeUnmount(() => clearTimeout(searchTimer))
</script>

<template>
  <div class="ai-anomaly">
    <section class="ai-toolbar ai-panel">
      <div class="ai-toolbar-stats">
        <span><b>{{ summary.open }}</b> 待确认</span>
        <span><b>{{ summary.p1 }}</b> P1 紧急</span>
        <span><b>{{ summary.confirmed }}</b> 已确认</span>
        <span class="ai-muted">共 {{ summary.total }} 个检测事件</span>
      </div>
      <label class="ai-field">
        <span>级别</span>
        <select :value="level" aria-label="按异常级别筛选" @change="changeLevel">
          <option v-for="item in ANOMALY_LEVELS" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </label>
      <label class="ai-field">
        <span>状态</span>
        <select :value="status" aria-label="按异常状态筛选" @change="changeStatus">
          <option v-for="item in ANOMALY_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </label>
      <label class="ai-search">
        <input
          :value="keyword"
          type="search"
          placeholder="搜索异常、指标或组织"
          aria-label="搜索异常"
          @input="onKeywordInput"
        />
      </label>
    </section>

    <StatusState
      v-if="loading && !overview"
      state="loading"
      title="正在扫描经营指标异常…"
    />
    <StatusState
      v-else-if="error && !overview"
      state="error"
      title="异常检测加载失败"
      :description="error"
      @retry="refresh"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的异常事件"
      description="调整级别、状态或关键词后重试；检测结果按小时滚动更新。"
      @retry="refresh"
    />
    <template v-else>
      <div v-if="error" class="ai-inline-error" role="alert">
        <span>{{ error }}</span>
        <button class="ai-btn small" type="button" @click="refresh">重试</button>
      </div>

      <section class="ai-anomaly-grid">
        <aside class="ai-panel ai-anomaly-list">
          <header class="ai-panel-head">
            <div>
              <h2>检测事件</h2>
              <p class="ai-muted">{{ items.length }} 个事件，按检测时间排序</p>
            </div>
          </header>
          <button
            v-for="item in items"
            :key="item.id"
            class="ai-anomaly-item"
            :class="{ active: selectedId === item.id }"
            type="button"
            @click="openDetail(item.id)"
          >
            <span class="ai-anomaly-item-head">
              <span class="ai-tag" :class="`tone-${levelMeta(item.level).tone}`">{{ levelMeta(item.level).label }}</span>
              <span class="ai-tag" :class="`tone-${statusMeta[item.status]?.tone || 'soft'}`">
                {{ statusMeta[item.status]?.label || item.status }}
              </span>
            </span>
            <strong>{{ item.title }}</strong>
            <span class="ai-anomaly-meta">
              {{ item.entity }} · {{ item.window }}
            </span>
            <span class="ai-anomaly-meta">
              偏离基线
              <b :class="item.deviation >= 0 ? 'is-up' : 'is-down'">{{ item.deviation > 0 ? '+' : '' }}{{ item.deviation }}%</b>
              · 检测于 {{ formatDateTime(item.detectedAt) }}
            </span>
          </button>
        </aside>

        <article class="ai-panel ai-anomaly-detail">
          <StatusState v-if="detailLoading" state="loading" title="正在加载序列对比…" />
          <StatusState
            v-else-if="detailError"
            state="error"
            title="异常详情加载失败"
            :description="detailError"
            @retry="openDetail(selectedId)"
          />
          <template v-else-if="detail">
            <header class="ai-panel-head">
              <div>
                <span class="ai-kicker">{{ detail.metric }} · {{ detail.entity }}</span>
                <h2>{{ detail.title }}</h2>
                <p class="ai-muted">{{ detail.window }}<template v-if="detail.owner"> · 归属 {{ detail.owner }}</template></p>
              </div>
              <div class="ai-anomaly-badges">
                <span class="ai-tag" :class="`tone-${levelMeta(detail.level).tone}`">{{ levelMeta(detail.level).label }}</span>
                <span class="ai-tag" :class="`tone-${statusMeta[detail.status]?.tone || 'soft'}`">
                  {{ statusMeta[detail.status]?.label || detail.status }}
                </span>
              </div>
            </header>

            <div class="ai-anomaly-summary">
              <div>
                <span>偏离基线</span>
                <strong :class="detail.deviation >= 0 ? 'is-up' : 'is-down'">
                  {{ detail.deviation > 0 ? '+' : '' }}{{ detail.deviation }}%
                </strong>
              </div>
              <div>
                <span>检测窗口</span>
                <strong>{{ detail.window }}</strong>
              </div>
              <div>
                <span>影响评估</span>
                <strong class="ai-anomaly-impact">{{ detail.impact }}</strong>
              </div>
              <div>
                <span>检测时间</span>
                <strong>{{ formatDateTime(detail.detectedAt) }}</strong>
              </div>
            </div>

            <AnomalyChart v-if="detail.points.length > 1" :points="detail.points" :height="280" />
            <div v-else class="ai-anomaly-summary">
              <div>
                <span>实际值</span>
                <strong>{{ detail.actual === null ? '—' : formatNumber(detail.actual, 2) }}</strong>
              </div>
              <div>
                <span>滚动窗口期望</span>
                <strong>{{ detail.expected === null ? '—' : formatNumber(detail.expected, 2) }}</strong>
              </div>
              <div>
                <span>Z 分数</span>
                <strong>{{ detail.zscore === null ? '—' : detail.zscore }}</strong>
              </div>
              <div>
                <span>检测方法</span>
                <strong>{{ detail.method }}</strong>
              </div>
            </div>

            <div class="ai-anomaly-notes">
              <section>
                <h3>归因分析</h3>
                <p>{{ detail.cause }}</p>
              </section>
              <section v-if="detail.suggestion">
                <h3>建议动作</h3>
                <p>{{ detail.suggestion }}</p>
              </section>
            </div>

            <section v-if="detail.relatedCustomers?.length" class="ai-detail-block">
              <h3>关联客户</h3>
              <div class="ai-related-list">
                <span v-for="customer in detail.relatedCustomers" :key="customer.id" class="ai-related">
                  {{ customer.name }}
                  <span class="ai-tag" :class="`tone-${RISK_LEVEL_MAP[customer.level]?.tone || 'soft'}`">
                    {{ RISK_LEVEL_MAP[customer.level]?.label || customer.level }}
                  </span>
                  <b class="ai-num">{{ customer.churnScore }}</b>
                </span>
              </div>
            </section>

            <table v-if="detail.points.length" class="ai-table ai-anomaly-table">
              <thead>
                <tr><th>周期</th><th>实际</th><th>预期基线</th><th>正常区间</th><th>偏离</th></tr>
              </thead>
              <tbody>
                <tr v-for="point in detail.points" :key="point.period">
                  <td class="ai-num">{{ point.period }}</td>
                  <td class="ai-num">{{ formatNumber(point.actual, 1) }}</td>
                  <td class="ai-num">{{ formatNumber(point.expected, 1) }}</td>
                  <td class="ai-num ai-muted">{{ formatNumber(point.lower, 1) }} ~ {{ formatNumber(point.upper, 1) }}</td>
                  <td class="ai-num" :class="point.actual >= point.expected ? 'is-up' : 'is-down'">
                    {{ formatNumber((point.actual - point.expected) / point.expected * 100, 1) }}%
                  </td>
                </tr>
              </tbody>
            </table>
          </template>
        </article>
      </section>
    </template>
  </div>
</template>
