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
const filters = ref({ period: '2026-12', standard: 'CAS' })
const activeKey = ref('balance-sheet')
const periods = ref(['2026-10', '2026-11', '2026-12'])

const statements = computed(() => data.value?.statements || [])
const active = computed(() =>
  statements.value.find(item => item.key === activeKey.value) || statements.value[0] || null)

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.consolidatedStatements(filters.value)
    if (!statements.value.some(item => item.key === activeKey.value)) {
      activeKey.value = statements.value[0]?.key || 'balance-sheet'
    }
  } catch (e) {
    error.value = e.message || '合并报表加载失败'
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
          <span>合并期间</span>
          <select v-model="filters.period" aria-label="合并报表期间">
            <option v-for="item in periods" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="fin-field">
          <span>编制口径</span>
          <select v-model="filters.standard" aria-label="合并报表口径">
            <option v-for="item in CONSOLIDATION_STANDARDS" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn primary" type="button" @click="load">生成合并报表</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          口径 {{ consolidationStandardLabel(filters.standard) }} · 期间 {{ filters.period }} · 合并前金额 − 抵消金额 = 合并数
        </div>
        <span class="fin-badge tone-info">单位：元</span>
      </div>
    </section>

    <StatusState v-if="loading" state="loading" title="正在生成合并报表…" />
    <StatusState v-else-if="error" state="error" title="合并报表加载失败" :description="error" @retry="load" />
    <StatusState v-else-if="!statements.length" state="empty" title="暂无合并报表" description="请先完成内部交易对账与抵消分录过账。" />

    <template v-else>
      <nav class="fin-subnav" aria-label="合并三表切换">
        <button
          v-for="item in statements"
          :key="item.key"
          class="fin-subnav-item"
          :class="{ active: activeKey === item.key }"
          type="button"
          @click="activeKey = item.key"
        >
          {{ item.label }}
        </button>
      </nav>

      <section v-if="active" class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>{{ active.label }}</h3>
            <p class="fin-muted">{{ data.period }} · {{ consolidationStandardLabel(data.standard) }} · 截至 {{ data.asOfDate }}</p>
          </div>
          <span class="fin-badge" :class="active.check?.balanced ? 'tone-ok' : 'tone-danger'">
            {{ active.check?.balanced ? '勾稽平衡' : `差额 ${money(active.check?.difference)}` }}
          </span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table fin-statement-table">
            <thead>
              <tr>
                <th>项目</th>
                <th class="right">合并前金额</th>
                <th class="right">抵消金额</th>
                <th class="right">合并数</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="(row, index) in active.rows"
                :key="`${row.label}-${index}`"
                :class="{ 'fin-statement-total': row.total, 'fin-statement-group': row.group }"
              >
                <td :style="{ paddingLeft: `${12 + (row.level || 0) * 18}px` }">{{ row.label }}</td>
                <td class="right fin-num">{{ row.group ? '' : money(row.amount) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': row.elimination > 0 }">{{ row.group ? '' : money(row.elimination) }}</td>
                <td class="right fin-num">{{ row.group ? '' : money(row.net) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p class="fin-muted" style="margin-top: 10px;">
          勾稽检查：{{ active.check?.balanced ? '合并数与负债和所有者权益一致' : `存在差额 ${money(active.check?.difference)}，请检查抵消分录` }}；抵消金额取自已过账抵消分录。
        </p>
      </section>
    </template>
  </div>
</template>
