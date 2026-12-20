<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import { REPORT_TABS, directionLabel } from '../constants'
import { amountCell, downloadCsv, money, periodLabel } from '../format'

const props = defineProps({
  periods: { type: Array, default: () => [] },
  accounts: { type: Array, default: () => [] },
  defaultPeriod: { type: String, default: '' },
  fetchers: { type: Object, required: true },
  canRead: { type: Boolean, default: true }
})

const active = ref('balance-sheet')
const period = ref(props.defaultPeriod || props.periods.find(item => item.status === 'OPEN')?.id || props.periods[0]?.id || '')
// 界面内的期间是 ID，报表标题按期间编码展示
const periodText = computed(() => {
  const matched = props.periods.find(item => item.id === period.value)
  return matched?.periodNo || matched?.name || periodLabel(period.value)
})
const journalAccount = ref('')
const loading = ref(false)
const error = ref('')
const data = ref(null)

watch(
  () => props.accounts,
  list => {
    if (!journalAccount.value && list?.length) {
      journalAccount.value = list.find(item => item.code === '100201')?.id || list[0].id
    }
  },
  { immediate: true, deep: true }
)

watch(
  () => props.defaultPeriod,
  value => {
    if (value && !period.value) {
      period.value = value
    }
  }
)

async function load() {
  if (!props.canRead) {
    return
  }
  if (active.value === 'journal' && !journalAccount.value) {
    data.value = null
    return
  }
  loading.value = true
  error.value = ''
  data.value = null
  try {
    if (active.value === 'balance-sheet') {
      data.value = await props.fetchers.balanceSheet(period.value)
    } else if (active.value === 'profit-loss') {
      data.value = await props.fetchers.profitLoss(period.value)
    } else if (active.value === 'cash-flow') {
      data.value = await props.fetchers.cashFlow(period.value)
    } else if (active.value === 'ledger') {
      data.value = await props.fetchers.ledger({ period: period.value })
    } else {
      data.value = await props.fetchers.journal({ period: period.value, accountId: journalAccount.value })
    }
  } catch (e) {
    error.value = e.message || '报表加载失败'
  } finally {
    loading.value = false
  }
}

watch([active, period, journalAccount], load)

onMounted(load)

function switchReport(key) {
  active.value = key
}

const fileName = computed(() => {
  const label = REPORT_TABS.find(item => item.key === active.value)?.label || '报表'
  return `${label}-${period.value || '全部期间'}.csv`
})

function exportCsv() {
  if (!data.value) {
    return
  }
  let rows = []
  if (active.value === 'balance-sheet') {
    rows = [['项目', '期末余额', '年初余额']]
    ;['assets', 'liabilities', 'equity'].forEach(section => {
      ;(data.value[section] || []).forEach(row => {
        rows.push([row.name, row.closing ?? '', row.opening ?? ''])
      })
    })
  } else if (active.value === 'profit-loss' || active.value === 'cash-flow') {
    rows = [['项目', '本期金额', '本年累计']]
    ;(data.value.rows || []).forEach(row => {
      rows.push([row.name, row.current ?? '', row.year ?? ''])
    })
  } else if (active.value === 'ledger') {
    rows = [['科目编码', '科目名称', '方向', '期初借方', '期初贷方', '本期借方', '本期贷方', '期末借方', '期末贷方']]
    ;(data.value.rows || []).forEach(row => {
      rows.push([
        row.accountCode,
        row.accountName,
        directionLabel(row.direction),
        row.openingDebit,
        row.openingCredit,
        row.periodDebit,
        row.periodCredit,
        row.closingDebit,
        row.closingCredit
      ])
    })
    rows.push(['合计', '', '', data.value.totals.openingDebit, data.value.totals.openingCredit, data.value.totals.periodDebit, data.value.totals.periodCredit, data.value.totals.closingDebit, data.value.totals.closingCredit])
  } else {
    rows = [['日期', '凭证号', '摘要', '借方金额', '贷方金额', '余额']]
    ;(data.value.rows || []).forEach(row => {
      rows.push([row.date, row.voucherNo, row.summary, row.debit, row.credit, row.balance])
    })
    rows.push(['合计', '', '', data.value.totals.debit, data.value.totals.credit, data.value.totals.balance])
  }
  downloadCsv(fileName.value, rows)
}

function rowClass(row) {
  if (row.kind === 'total') {
    return 'is-total'
  }
  if (row.kind === 'subtotal') {
    return 'is-subtotal'
  }
  if (row.kind === 'heading') {
    return 'is-heading'
  }
  return ''
}
</script>

<template>
  <section class="fin-reports">
    <div class="fin-card">
      <div class="fin-report-head">
        <nav class="fin-report-tabs" aria-label="财务报表切换">
          <button
            v-for="tab in REPORT_TABS"
            :key="tab.key"
            class="fin-report-tab"
            :class="{ active: active === tab.key }"
            type="button"
            @click="switchReport(tab.key)"
          >
            {{ tab.label }}
          </button>
        </nav>
        <div class="fin-report-actions">
          <label class="fin-field fin-period-pick">
            <span>会计期间</span>
            <select v-model="period" aria-label="报表期间">
              <option v-for="item in periods" :key="item.id" :value="item.id">{{ item.name || periodLabel(item.id) }}</option>
            </select>
          </label>
          <label v-if="active === 'journal'" class="fin-field fin-period-pick">
            <span>会计科目</span>
            <select v-model="journalAccount" aria-label="明细账科目">
              <option v-for="item in accounts" :key="item.id" :value="item.id">{{ item.code }} {{ item.name }}</option>
            </select>
          </label>
          <button class="fin-btn small" type="button" :disabled="!data || loading" @click="exportCsv">
            导出 CSV
          </button>
        </div>
      </div>

      <StatusState v-if="!canRead" state="empty" title="无报表查看权限" description="当前账号缺少 fin:report:read 权限，请联系租户管理员授权。" />
      <StatusState v-else-if="loading" state="loading" title="正在生成报表…" />
      <StatusState
        v-else-if="error"
        state="error"
        title="报表加载失败"
        :description="error"
        @retry="load"
      />

      <template v-else-if="data">
        <div v-if="active === 'balance-sheet'" class="fin-bs-layout">
          <div class="fin-report-block">
            <div class="fin-report-block-head">
              <h4>资产</h4>
              <span class="fin-muted">期末 / 年初</span>
            </div>
            <table class="fin-table fin-report-table">
              <thead>
                <tr><th>项目</th><th class="right">期末余额</th><th class="right">年初余额</th></tr>
              </thead>
              <tbody>
                <tr v-for="(row, index) in data.assets" :key="`asset_${index}`" :class="rowClass(row)">
                  <td :class="{ 'fin-indent': row.indent }">{{ row.name }}</td>
                  <td class="right fin-num">{{ amountCell(row.closing) }}</td>
                  <td class="right fin-num">{{ amountCell(row.opening) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="fin-report-block">
            <div class="fin-report-block-head">
              <h4>负债和所有者权益</h4>
              <span class="fin-muted">期末 / 年初</span>
            </div>
            <table class="fin-table fin-report-table">
              <thead>
                <tr><th>项目</th><th class="right">期末余额</th><th class="right">年初余额</th></tr>
              </thead>
              <tbody>
                <tr v-for="(row, index) in data.liabilities" :key="`liability_${index}`" :class="rowClass(row)">
                  <td :class="{ 'fin-indent': row.indent }">{{ row.name }}</td>
                  <td class="right fin-num">{{ amountCell(row.closing) }}</td>
                  <td class="right fin-num">{{ amountCell(row.opening) }}</td>
                </tr>
                <tr v-for="(row, index) in data.equity" :key="`equity_${index}`" :class="rowClass(row)">
                  <td :class="{ 'fin-indent': row.indent }">{{ row.name }}</td>
                  <td class="right fin-num">{{ amountCell(row.closing) }}</td>
                  <td class="right fin-num">{{ amountCell(row.opening) }}</td>
                </tr>
                <tr class="is-total">
                  <td>负债和所有者权益总计</td>
                  <td class="right fin-num">{{ money(data.totals.liabilitiesAndEquity.closing) }}</td>
                  <td class="right fin-num">{{ money(data.totals.liabilitiesAndEquity.opening) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="fin-report-foot">
            <span class="fin-muted">资产总计</span>
            <b class="fin-num">{{ money(data.totals.assets.closing) }}</b>
            <span class="fin-muted">负债和所有者权益总计</span>
            <b class="fin-num">{{ money(data.totals.liabilitiesAndEquity.closing) }}</b>
            <StatusBadge :label="data.balanced ? '报表平衡' : '报表不平衡'" :tone="data.balanced ? 'ok' : 'danger'" />
          </div>
        </div>

        <div v-else-if="active === 'profit-loss' || active === 'cash-flow'" class="fin-report-block">
          <div class="fin-report-block-head">
            <h4>{{ active === 'profit-loss' ? '利润表' : '现金流量表' }} · {{ periodText }}</h4>
            <span class="fin-muted">金额单位：人民币元</span>
          </div>
          <table class="fin-table fin-report-table">
            <thead>
              <tr><th>项目</th><th class="right">本期金额</th><th class="right">本年累计</th></tr>
            </thead>
            <tbody>
              <tr v-for="(row, index) in data.rows" :key="`row_${index}`" :class="rowClass(row)">
                <td :class="{ 'fin-indent': row.indent }">{{ row.name }}</td>
                <td class="right fin-num">{{ amountCell(row.current) }}</td>
                <td class="right fin-num">{{ amountCell(row.year) }}</td>
              </tr>
            </tbody>
          </table>
          <div class="fin-report-foot">
            <span class="fin-muted">{{ active === 'profit-loss' ? '本期净利润' : '期末现金余额' }}</span>
            <b class="fin-num">{{ money(data.totals.current ?? data.totals.closing) }}</b>
          </div>
        </div>

        <div v-else-if="active === 'ledger'" class="fin-report-block">
          <div class="fin-report-block-head">
            <h4>科目余额表 · {{ periodText }}</h4>
            <StatusBadge :label="data.balanced ? '借贷平衡' : '借贷不平衡'" :tone="data.balanced ? 'ok' : 'danger'" outline />
          </div>
          <div class="fin-table-wrap">
            <table class="fin-table fin-report-table fin-ledger-table">
              <thead>
                <tr>
                  <th>科目编码</th>
                  <th>科目名称</th>
                  <th class="center">方向</th>
                  <th class="right">期初借方</th>
                  <th class="right">期初贷方</th>
                  <th class="right">本期借方</th>
                  <th class="right">本期贷方</th>
                  <th class="right">期末借方</th>
                  <th class="right">期末贷方</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in data.rows" :key="row.accountCode">
                  <td><span class="fin-code">{{ row.accountCode }}</span></td>
                  <td>{{ row.accountName }}</td>
                  <td class="center">{{ directionLabel(row.direction) }}</td>
                  <td class="right fin-num">{{ amountCell(row.openingDebit) }}</td>
                  <td class="right fin-num">{{ amountCell(row.openingCredit) }}</td>
                  <td class="right fin-num">{{ amountCell(row.periodDebit) }}</td>
                  <td class="right fin-num">{{ amountCell(row.periodCredit) }}</td>
                  <td class="right fin-num">{{ amountCell(row.closingDebit) }}</td>
                  <td class="right fin-num">{{ amountCell(row.closingCredit) }}</td>
                </tr>
              </tbody>
              <tfoot>
                <tr>
                  <td colspan="3" class="right fin-total-label">合计</td>
                  <td class="right fin-num">{{ money(data.totals.openingDebit) }}</td>
                  <td class="right fin-num">{{ money(data.totals.openingCredit) }}</td>
                  <td class="right fin-num">{{ money(data.totals.periodDebit) }}</td>
                  <td class="right fin-num">{{ money(data.totals.periodCredit) }}</td>
                  <td class="right fin-num">{{ money(data.totals.closingDebit) }}</td>
                  <td class="right fin-num">{{ money(data.totals.closingCredit) }}</td>
                </tr>
              </tfoot>
            </table>
          </div>
        </div>

        <div v-else class="fin-report-block">
          <div class="fin-report-block-head">
            <h4>明细账 · {{ data.account?.code }} {{ data.account?.name }} · {{ periodText }}</h4>
            <span class="fin-muted">仅含已记账凭证 · 余额方向 {{ directionLabel(data.account?.direction) }}</span>
          </div>
          <div class="fin-journal-opening">
            <span class="fin-muted">期初余额</span>
            <b class="fin-num">{{ money(data.opening) }}</b>
          </div>
          <div v-if="!data.rows?.length" class="fin-empty-line fin-muted">该科目本期无记账凭证发生额</div>
          <div v-else class="fin-table-wrap">
            <table class="fin-table fin-report-table fin-journal-table">
              <thead>
                <tr>
                  <th>日期</th>
                  <th>凭证号</th>
                  <th>摘要</th>
                  <th class="right">借方金额</th>
                  <th class="right">贷方金额</th>
                  <th class="right">余额</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, index) in data.rows" :key="`${row.voucherNo}_${index}`">
                  <td>{{ row.date }}</td>
                  <td><span class="fin-code">{{ row.voucherNo }}</span></td>
                  <td>{{ row.summary }}</td>
                  <td class="right fin-num">{{ amountCell(row.debit) }}</td>
                  <td class="right fin-num">{{ amountCell(row.credit) }}</td>
                  <td class="right fin-num">{{ money(row.balance) }}</td>
                </tr>
              </tbody>
              <tfoot>
                <tr>
                  <td colspan="3" class="right fin-total-label">本期合计</td>
                  <td class="right fin-num">{{ money(data.totals.debit) }}</td>
                  <td class="right fin-num">{{ money(data.totals.credit) }}</td>
                  <td class="right fin-num">{{ money(data.totals.balance) }}</td>
                </tr>
              </tfoot>
            </table>
          </div>
        </div>
      </template>
    </div>
  </section>
</template>
