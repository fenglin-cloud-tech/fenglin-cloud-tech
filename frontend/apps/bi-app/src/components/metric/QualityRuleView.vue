<script setup>
import { computed, inject, onMounted, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { QUALITY_STATUSES } from '../../constants'
import { formatDateTime, formatPercent } from '../../format'

const props = defineProps({
  refreshToken: { type: Number, default: 0 }
})

const { client, showToast } = inject('bi')

const items = ref([])
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const status = ref('ALL')
const checking = ref('')

const summary = computed(() => ({
  pass: items.value.filter(item => item.status === 'PASS').length,
  warn: items.value.filter(item => item.status === 'WARN').length,
  fail: items.value.filter(item => item.status === 'FAIL').length
}))

function statusTone(item) {
  return { PASS: 'is-ok', WARN: 'is-warn', FAIL: 'is-danger' }[item.status] || 'is-quiet'
}

function statusLabel(item) {
  return { PASS: '通过', WARN: '预警', FAIL: '失败' }[item.status] || item.status
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.qualityRules({
      keyword: keyword.value.trim(),
      status: status.value
    })
    items.value = data.items || []
  } catch (e) {
    error.value = e.message || '质量规则加载失败'
  } finally {
    loading.value = false
  }
}

function reset() {
  keyword.value = ''
  status.value = 'ALL'
  load()
}

/** 质量校验走真实接口 POST /api/bi/quality-rules/{id}/check */
async function check(item) {
  if (item.ruleStatus === 'DISABLED') {
    showToast('质量规则已停用，不能执行校验')
    return
  }
  checking.value = item.id
  try {
    const result = await client.value.checkQualityRule(item.id)
    showToast(`校验完成：${result.result === 'PASS' ? '通过' : '失败'}，失败行 ${result.failedRows}/${result.totalRows}`)
    await load()
  } catch (e) {
    showToast(e.message || '质量校验失败')
  } finally {
    checking.value = ''
  }
}

watch(() => props.refreshToken, load)
onMounted(load)
</script>

<template>
  <section class="bi-quality">
    <div class="bi-stat-row">
      <div class="bi-panel bi-stat">
        <span>规则总数</span>
        <strong class="bi-num">{{ items.length }}</strong>
        <em>覆盖完整性、唯一性、有效性、及时性与一致性</em>
      </div>
      <div class="bi-panel bi-stat is-ok">
        <span>通过</span>
        <strong class="bi-num">{{ summary.pass }}</strong>
        <em>通过率达到阈值的规则</em>
      </div>
      <div class="bi-panel bi-stat is-warn">
        <span>预警</span>
        <strong class="bi-num">{{ summary.warn }}</strong>
        <em>接近阈值，需持续观察</em>
      </div>
      <div class="bi-panel bi-stat is-danger">
        <span>失败</span>
        <strong class="bi-num">{{ summary.fail }}</strong>
        <em>低于阈值，需数据管家整改</em>
      </div>
    </div>

    <div class="bi-toolbar bi-panel">
      <div class="bi-search">
        <input
          v-model="keyword"
          type="search"
          placeholder="搜索规则名称、资产或规则表达式"
          aria-label="搜索质量规则"
          @keyup.enter="load"
        />
        <button class="bi-btn primary" type="button" @click="load">搜索</button>
      </div>
      <div class="bi-toolbar-filters">
        <label class="bi-field">
          <span>状态</span>
          <select v-model="status" @change="load">
            <option v-for="item in QUALITY_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <button class="bi-btn ghost" type="button" @click="reset">重置</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载质量规则…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="质量规则加载失败"
      :description="error"
      @retry="load"
    />
    <StatusState
      v-else-if="!items.length"
      state="empty"
      title="没有匹配的质量规则"
      description="尝试更换关键词或状态筛选。"
    />

    <div v-else class="bi-quality-grid">
      <article v-for="item in items" :key="item.id" class="bi-panel bi-quality-card">
        <header>
          <div>
            <h3>{{ item.name }}</h3>
            <span class="bi-num">{{ item.asset }}</span>
          </div>
          <span class="bi-badge" :class="statusTone(item)">{{ statusLabel(item) }}</span>
        </header>
        <code class="bi-rule">{{ item.rule }}</code>
        <div class="bi-quality-metrics">
          <div>
            <span>通过率</span>
            <strong class="bi-num">{{ formatPercent(item.passRate, 2) }}</strong>
          </div>
          <div>
            <span>阈值</span>
            <strong class="bi-num">{{ formatPercent(item.threshold) }}</strong>
          </div>
          <div>
            <span>质量维度</span>
            <strong>{{ item.dimension }}</strong>
          </div>
        </div>
        <div class="bi-quality-track" aria-hidden="true">
          <span
            :style="{
              width: `${Math.min(100, item.passRate)}%`,
              background: item.status === 'FAIL' ? '#f0709a' : item.status === 'WARN' ? '#f5b45c' : '#4ee1c1'
            }"
          ></span>
          <i :style="{ left: `${Math.min(100, item.threshold)}%` }"></i>
        </div>
        <footer>
          <span>数据管家 {{ item.owner }}</span>
          <span class="bi-muted">最近执行 {{ formatDateTime(item.lastRunAt) }}</span>
          <button
            class="bi-btn small"
            type="button"
            :disabled="checking === item.id || item.ruleStatus === 'DISABLED'"
            :title="item.ruleStatus === 'DISABLED' ? '规则已停用，不能执行校验' : '在关联分析快照上执行校验'"
            @click="check(item)"
          >
            {{ checking === item.id ? '校验中…' : '执行校验' }}
          </button>
        </footer>
      </article>
    </div>
  </section>
</template>
