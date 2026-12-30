<script setup>
import { onMounted, ref } from 'vue'
import StatusBadge from '../components/StatusBadge.vue'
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
    data.value = await props.client.taxCit({ period: selected })
    period.value = data.value?.period || selected
  } catch (e) {
    data.value = null
    error.value = e.message || '企业所得税预缴加载失败'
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
          <select :value="period" aria-label="选择企业所得税所属期" @change="load($event.target.value)">
            <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || item.id }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button class="fin-btn" type="button" @click="load(period)">刷新</button>
        </div>
      </div>
      <p class="fin-perm-hint">季度预缴按累计利润总额与适用税率计算，已预缴税额可抵减本期应缴。</p>
    </section>

    <StatusState v-if="loading" state="loading" title="正在计算企业所得税预缴…" />
    <StatusState v-else-if="error" state="error" title="企业所得税预缴加载失败" :description="error" @retry="load(period)" />
    <StatusState v-else-if="!data" state="empty" title="暂无企业所得税数据" description="该期间没有预缴记录。" />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>营业收入</span>
          <b class="fin-num">{{ money(data.revenue) }}</b>
          <em>{{ data.quarter }} 累计口径</em>
        </div>
        <div class="fin-kpi">
          <span>利润总额</span>
          <b class="fin-num">{{ money(data.profit) }}</b>
          <em>营业成本 {{ money(data.cost) }}</em>
        </div>
        <div class="fin-kpi">
          <span>适用税率</span>
          <b class="fin-num">{{ rateText(data.taxRate) }}</b>
          <em>应纳所得税额 {{ money(data.taxPayable) }}</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>已预缴</span>
          <b class="fin-num">{{ money(data.prepaid) }}</b>
          <em>季度内已缴税额</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>本期应补（退）</span>
          <b class="fin-num">{{ money(data.due) }}</b>
          <em>{{ data.status === 'PAID' ? '已完成预缴' : '待申报预缴' }}</em>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>季度预缴记录</h3>
            <p class="fin-muted">按季度累计利润计算应纳所得税额，记录已预缴与申报凭证。</p>
          </div>
          <span class="fin-muted">{{ data.history.length }} 个季度</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>季度</th>
                <th class="right">营业收入</th>
                <th class="right">利润总额</th>
                <th class="right">税率</th>
                <th class="right">应纳税额</th>
                <th class="right">已预缴</th>
                <th class="right">应补（退）</th>
                <th>状态</th>
                <th>凭证</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in data.history" :key="item.quarter">
                <td>{{ item.quarter }}</td>
                <td class="right fin-num">{{ money(item.revenue) }}</td>
                <td class="right fin-num">{{ money(item.profit) }}</td>
                <td class="right fin-num">{{ rateText(item.taxRate) }}</td>
                <td class="right fin-num">{{ money(item.taxPayable) }}</td>
                <td class="right fin-num">{{ money(item.prepaid) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': item.due > 0 }">{{ money(item.due) }}</td>
                <td>
                  <StatusBadge :label="item.status === 'PAID' ? '已预缴' : '待预缴'" :tone="item.status === 'PAID' ? 'ok' : 'warn'" />
                </td>
                <td>
                  <span class="fin-cell-main">{{ item.voucherNo || '—' }}</span>
                  <span class="fin-cell-sub fin-muted">{{ item.paidAt || '待申报' }}</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
