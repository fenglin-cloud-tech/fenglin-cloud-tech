<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { consolidationMethodMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const data = ref(null)
const loading = ref(true)
const error = ref('')

const group = computed(() => data.value?.group || {})
const entities = computed(() => data.value?.entities || [])
const summary = computed(() => data.value?.summary || {})

function percent(value) {
  return `${(Number(value) * 100).toFixed(0)}%`
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.consolidationStructure()
  } catch (e) {
    error.value = e.message || '合并架构加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="fin-party-list">
    <StatusState v-if="loading" state="loading" title="正在加载合并架构…" />
    <StatusState v-else-if="error" state="error" title="合并架构加载失败" :description="error" @retry="load" />
    <StatusState v-else-if="!data" state="empty" title="暂无合并架构" description="当前租户还没有配置集团合并范围。" />

    <template v-else>
      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>{{ group.name || '集团合并范围' }}</h3>
            <p class="fin-muted">
              {{ group.code }} · 合并层级 {{ group.consolidationLevel }} 级 · 报告币种 {{ group.reportingCurrency }} · 审计机构 {{ group.auditor || '—' }}
            </p>
          </div>
          <span class="fin-badge tone-info">合并期间 {{ group.period || data.period }}</span>
        </div>
        <section class="fin-kpi-row">
          <div class="fin-kpi">
            <span>纳入合并主体</span>
            <b class="fin-num">{{ summary.total || 0 }}</b>
            <em>含母公司及各级子公司</em>
          </div>
          <div class="fin-kpi is-ok">
            <span>全资 / 控制合并</span>
            <b class="fin-num">{{ summary.consolidated || 0 }}</b>
            <em>持股比例 ≥ 50%</em>
          </div>
          <div class="fin-kpi is-warn">
            <span>权益法核算</span>
            <b class="fin-num">{{ summary.equityMethod || 0 }}</b>
            <em>重大影响但不控制</em>
          </div>
          <div class="fin-kpi">
            <span>成本法核算</span>
            <b class="fin-num">{{ summary.costMethod || 0 }}</b>
            <em>无重大影响</em>
          </div>
          <div class="fin-kpi">
            <span>注册资本合计</span>
            <b class="fin-num">{{ money(summary.registeredCapital) }}</b>
            <em>截至 {{ data.asOfDate }}</em>
          </div>
        </section>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>合并架构与持股</h3>
            <p class="fin-muted">按层级缩进展示集团持股关系，直接持股与最终受益比例分别列示。</p>
          </div>
          <span class="fin-muted">{{ entities.length }} 个主体</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>主体名称</th>
                <th>层级 / 编码</th>
                <th class="right">直接持股</th>
                <th class="right">最终受益</th>
                <th>合并方法</th>
                <th>记账本位币</th>
                <th class="right">注册资本</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in entities" :key="item.id">
                <td>
                  <span class="fin-cell-main" :style="{ paddingLeft: `${item.level * 18}px` }">
                    {{ item.level > 0 ? '└ ' : '' }}{{ item.name }}
                  </span>
                  <span class="fin-cell-sub fin-muted">{{ item.shortName }}</span>
                </td>
                <td>
                  <span class="fin-cell-main">L{{ item.level }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.code }}</span>
                </td>
                <td class="right fin-num">{{ percent(item.directHolding) }}</td>
                <td class="right fin-num">{{ percent(item.ownership) }}</td>
                <td>
                  <StatusBadge
                    :label="consolidationMethodMeta(item.method).label"
                    :tone="consolidationMethodMeta(item.method).tone"
                  />
                  <span v-if="item.minority" class="fin-cell-sub fin-muted">少数股东 {{ percent(item.minority) }}</span>
                </td>
                <td>{{ item.currency }}</td>
                <td class="right fin-num">{{ money(item.registeredCapital) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
