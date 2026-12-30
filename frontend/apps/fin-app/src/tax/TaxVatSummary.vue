<script setup>
import { computed, onMounted, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { money } from '../format'
import { rateText } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false },
  canFile: { type: Boolean, default: false }
})

const periods = ref([])
const period = ref('')
const data = ref(null)
const loading = ref(true)
const error = ref('')
const busy = ref('')
const toast = ref('')
let toastTimer = null

const byRate = computed(() => data.value?.byRate || [])
const realMode = computed(() => props.client?.mock === false)
const statusMeta = computed(() => {
  const map = {
    CALCULATED: { label: '已计算待申报', tone: 'warn' },
    FILED: { label: '已申报', tone: 'info' },
    PARTIALLY_PAID: { label: '部分缴纳', tone: 'warn' },
    PAID: { label: '已缴清', tone: 'ok' }
  }
  return map[data.value?.status] || { label: data.value?.status || '未生成汇总', tone: 'gray' }
})
const canGenerate = computed(() => realMode.value && props.canWrite && !data.value?.id)
const canFile = computed(() => realMode.value && props.canFile && data.value?.status === 'CALCULATED')

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

async function load(selected = period.value) {
  loading.value = true
  error.value = ''
  try {
    data.value = await props.client.taxVatSummary({ period: selected })
    period.value = data.value?.period || selected
  } catch (e) {
    data.value = null
    error.value = e.message || '增值税汇总加载失败'
  } finally {
    loading.value = false
  }
}

async function generate() {
  busy.value = 'generate'
  try {
    await props.client.generateTaxSummary({ periodNo: period.value })
    showToast(`${period.value} 增值税汇总已生成`)
    await load(period.value)
  } catch (e) {
    showToast(e.message || '汇总生成失败')
  } finally {
    busy.value = ''
  }
}

async function file() {
  if (!data.value?.id) {
    showToast('请先生成本期汇总')
    return
  }
  busy.value = 'file'
  try {
    const result = await props.client.fileTaxSummary(data.value.id)
    showToast(`已申报${result?.voucherNo ? `，计提凭证 ${result.voucherNo}` : ''}`)
    await load(period.value)
  } catch (e) {
    showToast(e.message || '申报失败')
  } finally {
    busy.value = ''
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
          <select :value="period" aria-label="选择增值税所属期" @change="load($event.target.value)">
            <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || item.id }}</option>
          </select>
        </label>
        <div class="fin-filter-actions">
          <button v-if="canGenerate" class="fin-btn" type="button" :disabled="busy === 'generate'" @click="generate">
            {{ busy === 'generate' ? '生成中…' : '生成汇总' }}
          </button>
          <button v-if="realMode" class="fin-btn primary" type="button" :disabled="!canFile || busy === 'file'" :title="canFile ? '' : '仅已计算汇总可申报（需 fin:tax:file）'" @click="file">
            {{ busy === 'file' ? '申报中…' : '纳税申报' }}
          </button>
          <button class="fin-btn" type="button" @click="load(period)">刷新</button>
        </div>
      </div>
      <div class="fin-toolbar-foot">
        <div class="fin-toolbar-note fin-muted">
          汇总状态 <b>{{ statusMeta.label }}</b>
          <span v-if="data?.voucherNo"> · 计提凭证 <b>{{ data.voucherNo }}</b></span>
          <span v-if="data?.filedAt"> · 申报时间 {{ data.filedAt }}</span>
        </div>
        <span class="fin-badge" :class="`tone-${statusMeta.tone}`">{{ statusMeta.label }}</span>
      </div>
      <p class="fin-perm-hint">应纳增值税 = 销项税额 − 进项税额 + 进项转出 − 上期留抵税额，仅统计已查验 / 已入账发票。</p>
    </section>

    <StatusState v-if="loading" state="loading" title="正在汇总增值税…" />
    <StatusState v-else-if="error" state="error" title="增值税汇总加载失败" :description="error" @retry="load(period)" />
    <StatusState v-else-if="!data" state="empty" title="暂无增值税数据" description="该期间没有已查验的销项或进项发票。" />

    <template v-else>
      <section class="fin-kpi-row">
        <div class="fin-kpi">
          <span>销项税额</span>
          <b class="fin-num">{{ money(data.outputTax) }}</b>
          <em>不含税销售额 {{ money(data.outputNet) }} · {{ data.outputCount }} 张</em>
        </div>
        <div class="fin-kpi is-ok">
          <span>进项税额</span>
          <b class="fin-num">{{ money(data.inputTax) }}</b>
          <em>不含税采购额 {{ money(data.inputNet) }} · {{ data.inputCount }} 张</em>
        </div>
        <div class="fin-kpi">
          <span>进项转出</span>
          <b class="fin-num">{{ money(data.inputTransferOut) }}</b>
          <em>不得抵扣项目转出</em>
        </div>
        <div class="fin-kpi">
          <span>上期留抵</span>
          <b class="fin-num">{{ money(data.previousCredit) }}</b>
          <em>结转本期抵扣</em>
        </div>
        <div class="fin-kpi is-warn">
          <span>本期应纳增值税</span>
          <b class="fin-num">{{ money(data.payable) }}</b>
          <em>{{ data.period }} · 待查验 {{ data.pendingCount }} 张 · 异常 {{ data.abnormalCount }} 张</em>
        </div>
      </section>

      <section class="fin-card">
        <div class="fin-card-head">
          <div>
            <h3>分税率汇总</h3>
            <p class="fin-muted">按税率归集销项与进项，便于核对申报表附列资料。</p>
          </div>
          <span class="fin-muted">{{ data.period }}</span>
        </div>
        <div class="fin-table-wrap">
          <table class="fin-table">
            <thead>
              <tr>
                <th>税率</th>
                <th class="right">销项不含税</th>
                <th class="right">销项税额</th>
                <th class="right">进项不含税</th>
                <th class="right">进项税额</th>
                <th class="right">税额差</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in byRate" :key="item.rate">
                <td class="fin-num">{{ rateText(item.rate) }}</td>
                <td class="right fin-num">{{ money(item.outputNet) }}</td>
                <td class="right fin-num">{{ money(item.outputTax) }}</td>
                <td class="right fin-num">{{ money(item.inputNet) }}</td>
                <td class="right fin-num">{{ money(item.inputTax) }}</td>
                <td class="right fin-num" :class="{ 'fin-danger-text': item.netTax < 0 }">{{ money(item.netTax) }}</td>
              </tr>
            </tbody>
            <tfoot>
              <tr>
                <td class="fin-total-label">合计</td>
                <td class="right fin-num">{{ money(data.outputNet) }}</td>
                <td class="right fin-num">{{ money(data.outputTax) }}</td>
                <td class="right fin-num">{{ money(data.inputNet) }}</td>
                <td class="right fin-num">{{ money(data.inputTax) }}</td>
                <td class="right fin-num">{{ money(data.outputTax - data.inputTax) }}</td>
              </tr>
            </tfoot>
          </table>
        </div>
      </section>
    </template>

    <div v-if="toast" class="fin-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
