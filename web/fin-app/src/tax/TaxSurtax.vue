<script setup>
import { onMounted, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { rateText } from './constants'

const props = defineProps({
  client: { type: Object, required: true }
})

const periods = ref([])
const period = ref('')
const data = ref(null)
const loading = ref(true)
const error = ref('')

async function load(selected = period.value) {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.taxSurtax({ period: selected })
    period.value = data.value?.period || selected
  } catch (e) {
    data.value = null
    error.value = e.message || '附加税加载失败'
  } finally {
    loading.value = false
  }
}

async function loadPeriods() {
  try {
    const result = await props.client.taxPeriods()
    periods.value = result?.items || []
    period.value = periods.value[periods.value.length - 1]?.id || ''
  } catch {
    periods.value = []
  }
  await load(period.value)
}

onMounted(loadPeriods)
</script>

<template>
  <div class="fin-party-list">
    <section class="fin-card fin-toolbar">
      <div class="fin-filter-grid fin-voucher-filter">
        <label class="fin-field">
          <span>所属期</span>
          <select :value="period" aria-label="选择附加税所属期" @change="load($event.target.value)">
            <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || item.id }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn" type="button" @click="load(period)">刷新</button>
        </div>
      </div>
    </section>

    <StatusState v-if="loading" state="loading" title="正在计算附加税费…" />
    <StatusState v-else-if="error" state="error" title="附加税加载失败" :description="error" @retry="load(period)" />
    <StatusState v-else-if="!data" state="empty" title="暂无附加税数据" description="该期间没有应纳增值税，无需计征附加税费。" />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>计征依据（应纳增值税）</span>
          <b class="fin-num">{{ money(data.vatPayable) }}</b>
          <em>{{ data.period }}</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>附加税费合计</span>
          <b class="fin-num">{{ money(data.total) }}</b>
          <em>城建税 + 教育费附加 + 地方教育附加</em>
        </div>
        <div class="fin-kpi">
          <span>综合附加率</span>
          <b class="fin-num">{{ data.vatPayable > 0 ? rateText(data.total / data.vatPayable) : '0%' }}</b>
          <em>按市区 7% + 3% + 2% 计算</em>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>附加税费明细</h3>
            <p class="fin-muted">以当期实际应纳增值税为计征依据，随增值税一同申报缴纳。</p>
          </div>
          <span class="fin-muted">{{ data.period }}</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>税种</th>
                <th class="right">计征依据</th>
                <th class="right">税率</th>
                <th class="right">应纳金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in data.items" :key="item.key">
                <td>{{ item.name }}</td>
                <td class="right fin-num">{{ money(item.base) }}</td>
                <td class="right fin-num">{{ rateText(item.rate) }}</td>
                <td class="right fin-num">{{ money(item.amount) }}</td>
              </tr>
            </tbody>
            <tfoot>
              <tr>
                <td colspan="3" class="fin-total-label">合计</td>
                <td class="right fin-num">{{ money(data.total) }}</td>
              </tr>
            </tfoot>
          </table>
        </div>
        <p v-if="data.note" class="fin-perm-hint">{{ data.note }}</p>
      </section>
    </template>
  </div>
</template>
