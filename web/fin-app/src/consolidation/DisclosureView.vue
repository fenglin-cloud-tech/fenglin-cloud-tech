<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { CONSOLIDATION_STANDARDS, consolidationStandardLabel } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')
const filters = ref({ period: '2026-12', scope: 'CAS' })
const periods = ref(['2026-10', '2026-11', '2026-12'])

const items = computed(() => data.value?.items || [])
const segments = computed(() => data.value?.segments || [])
const summary = computed(() => data.value?.summary || {})

function scopeValue(item) {
  if (filters.value.scope === 'IFRS') {
    return item.ifrs
  }
  if (filters.value.scope === 'MGMT') {
    return item.mgmt
  }
  return item.cas
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.consolidationDisclosure(filters.value)
  } catch (e) {
    error.value = e.message || '披露数据加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>披露期间</span>
          <select v-model="filters.period" aria-label="披露期间">
            <option v-for="item in periods" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>披露口径</span>
          <select v-model="filters.scope" aria-label="披露口径">
            <option v-for="item in CONSOLIDATION_STANDARDS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="load">切换口径</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          当前口径 <b>{{ consolidationStandardLabel(filters.scope) }}</b> · 披露指标 <b>{{ items.length }}</b> 项 · 分部 <b>{{ segments.length }}</b> 个
        </div>
        <span class="fin-badge tone-info">准则差异与分部报告并列披露</span>
      </div>
    </section>

    <StatusState v-if="loading" state="loading" title="正在加载多口径披露…" />
    <StatusState v-else-if="error" state="error" title="披露数据加载失败" :description="error" @retry="load" />
    <StatusState v-else-if="!data" state="empty" title="暂无披露数据" description="请先完成合并报表编制。" />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>营业收入</span>
          <b class="fin-num">{{ money(summary.revenue) }}</b>
          <em>{{ filters.period }} 合并口径</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>净利润</span>
          <b class="fin-num">{{ money(summary.netProfit) }}</b>
          <em>归属于母公司及少数股东</em>
        </div>
        <div class="fin-kpi">
          <span>资产总额</span>
          <b class="fin-num">{{ money(summary.assets) }}</b>
          <em>截至 {{ data.asOfDate }}</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>披露口径</span>
          <b class="fin-num">{{ filters.scope }}</b>
          <em>{{ consolidationStandardLabel(filters.scope) }}</em>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>多口径关键指标对照</h3>
            <p class="fin-muted">同一指标按 CAS、IFRS 与集团管理口径并列列示，差异来源见备注。</p>
          </div>
          <span class="fin-muted">{{ data.period }}</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>指标</th>
                <th class="right">CAS 口径</th>
                <th class="right">IFRS 口径</th>
                <th class="right">管理口径</th>
                <th class="right">当前口径值</th>
                <th>差异说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in items" :key="item.id">
                <td><span class="fin-strong">{{ item.metric }}</span></td>
                <td class="right fin-num" :class="{ 'fin-statement-current': filters.scope === 'CAS' }">{{ money(item.cas) }}</td>
                <td class="right fin-num" :class="{ 'fin-statement-current': filters.scope === 'IFRS' }">{{ money(item.ifrs) }}</td>
                <td class="right fin-num" :class="{ 'fin-statement-current': filters.scope === 'MGMT' }">{{ money(item.mgmt) }}</td>
                <td class="right fin-num">{{ money(scopeValue(item)) }}</td>
                <td class="fin-muted">{{ item.note }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>分部报告</h3>
            <p class="fin-muted">按业务分部披露收入、利润、资产与占比，与合并数勾稽。</p>
          </div>
          <span class="fin-muted">{{ segments.length }} 个分部</span>
        </div>
        <ul class="fin-alert-list">
          <li v-for="item in segments" :key="item.id">
            <div class="fin-alert-head">
              <span class="fin-strong">{{ item.name }}</span>
              <span class="fin-num">{{ money(item.revenue) }}</span>
            </div>
            <div class="fin-bar-track">
              <span class="fin-bar-fill tone-info" :style="{ width: `${Math.min(100, Math.round(item.share * 100))}%` }"></span>
            </div>
            <div class="fin-aging-meta fin-muted">
              <span>收入占比 {{ (item.share * 100).toFixed(0) }}%</span>
              <span>利润 {{ money(item.profit) }} · 资产 {{ money(item.assets) }}</span>
            </div>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>
