<script setup>
import { computed, onMounted, ref } from 'vue'
import { api, USING_MOCK } from '../api'
import { session } from '../store'
import AppShell from '../components/AppShell.vue'
import StatusState from '../components/StatusState.vue'
import { formatAmount } from '../format'

const STATUS_LABELS = {
  TRIAL: '试用中',
  ACTIVE: '生效中',
  PAST_DUE: '已逾期',
  SUSPENDED: '已停用',
  CANCELLED: '已取消',
  EXPIRED: '已过期',
  DRAFT: '草稿',
  ISSUED: '已出账',
  PARTIALLY_PAID: '部分收款',
  PAID: '已结清',
  OVERDUE: '已逾期',
  VOID: '已作废',
  APPLIED: '已申请',
  SENT: '已发送'
}

const STATUS_TONES = {
  TRIAL: 'warn',
  ACTIVE: 'ok',
  PAST_DUE: 'warn',
  SUSPENDED: 'danger',
  EXPIRED: 'danger',
  CANCELLED: 'gray',
  DRAFT: 'gray',
  ISSUED: 'info',
  PARTIALLY_PAID: 'warn',
  PAID: 'ok',
  OVERDUE: 'danger',
  VOID: 'gray',
  APPLIED: 'warn',
  SENT: 'ok'
}

const PLAN_NAMES = {
  BASIC: '基础版',
  PRO: '专业版',
  ULTIMATE: '旗舰版',
  INTERNAL: '平台内部版',
  STANDARD: '标准版'
}

const CYCLE_LABELS = { MONTH: '按月', YEAR: '按年' }
const INVOICE_TYPE_LABELS = {
  VAT_SPECIAL: '增值税专用发票',
  VAT_NORMAL: '增值税普通发票',
  ELECTRONIC: '电子发票'
}

const INVOICE_STATUS_LABELS = {
  APPLIED: '已申请',
  ISSUED: '已开具',
  SENT: '已发送',
  VOID: '已作废'
}

const INVOICE_STATUS_TONES = {
  APPLIED: 'warn',
  ISSUED: 'info',
  SENT: 'ok',
  VOID: 'gray'
}

const BILLING_DATE = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit'
})

const BILLING_DATE_TIME = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false
})

function formatBillingDate(iso) {
  if (!iso) {
    return '—'
  }
  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? '—' : BILLING_DATE.format(date).replace(/\//g, '-')
}

function formatBillingDateTime(iso) {
  if (!iso) {
    return '—'
  }
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) {
    return '—'
  }
  return BILLING_DATE_TIME.format(date).replace(/\//g, '-').replace(',', '')
}

const loading = ref(true)
const error = ref('')
const subscription = ref(null)
const entitlements = ref(null)
const bills = ref([])
const invoices = ref([])
const activeTab = ref('overview')
const notice = ref('')

const status = computed(() => subscription.value?.status || entitlements.value?.subscriptionStatus || '')
const tone = computed(() => STATUS_TONES[status.value] || 'gray')
const planCode = computed(() => subscription.value?.planCode || entitlements.value?.planCode)
const planLabel = computed(() => {
  return PLAN_NAMES[planCode.value] || planCode.value || '—'
})
const seatUsed = computed(() => Number(entitlements.value?.seatUsed || 0))
const seatQuota = computed(() => Number(entitlements.value?.seatQuota || subscription.value?.seats || 0))
const seatPercent = computed(() => {
  if (!seatQuota.value) {
    return 0
  }
  return Math.max(0, Math.min(100, Math.round((seatUsed.value / seatQuota.value) * 100)))
})
const unitCount = computed(() => entitlements.value?.units?.length || subscription.value?.units?.length || 0)
const outstanding = computed(() =>
  bills.value
    .filter(bill => ['ISSUED', 'PARTIALLY_PAID', 'OVERDUE'].includes(bill.status))
    .reduce((sum, bill) => sum + Number(bill.totalAmount) - Number(bill.paidAmount), 0)
)
const trialDays = computed(() => {
  if (!subscription.value?.trialEndAt) {
    return 0
  }
  return Math.max(0, Math.ceil((new Date(subscription.value.trialEndAt) - Date.now()) / (24 * 60 * 60 * 1000)))
})
const bannerText = computed(() => {
  if (!subscription.value) {
    return ''
  }
  if (status.value === 'TRIAL') {
    return `试用期剩余 ${trialDays.value} 天（到期 ${formatBillingDate(subscription.value.trialEndAt)}），试用期不生成账单，到期后转正式或停用。`
  }
  if (status.value === 'PAST_DUE') {
    return '续费失败进入 7 天宽限期，请尽快完成付款；逾期将停用业务入口。'
  }
  if (status.value === 'SUSPENDED') {
    return '订阅已停用：业务只读、仅管理员可登录；补缴后可恢复。'
  }
  if (status.value === 'CANCELLED') {
    return `已登记取消，服务保留至 ${formatBillingDate(subscription.value.currentPeriodEnd)}，到期后订阅过期。`
  }
  if (status.value === 'EXPIRED') {
    return '订阅已过期，数据保留 90 天，请联系管理员处理。'
  }
  return `订阅正常，当前账期至 ${formatBillingDate(subscription.value.currentPeriodEnd)}。`
})

function statusLabel(value) {
  return STATUS_LABELS[value] || value || '—'
}

function statusTone(value) {
  return STATUS_TONES[value] || 'gray'
}

function invoiceStatusLabel(value) {
  return INVOICE_STATUS_LABELS[value] || value || '—'
}

function invoiceStatusTone(value) {
  return INVOICE_STATUS_TONES[value] || 'gray'
}

async function load() {
  loading.value = true
  error.value = ''
  const failures = []
  const [subResult, entResult, billResult, invoiceResult] = await Promise.all([
    api.billingSubscription(session.token).catch(e => {
      failures.push(`订阅：${e.message}`)
      return null
    }),
    api.entitlements(session.token).catch(e => {
      failures.push(`权益：${e.message}`)
      return null
    }),
    api.billingBills(session.token, { size: 20 }).catch(e => {
      failures.push(`账单：${e.message}`)
      return null
    }),
    api.billingInvoices(session.token, { size: 20 }).catch(e => {
      failures.push(`发票：${e.message}`)
      return null
    })
  ])
  subscription.value = subResult
  entitlements.value = entResult
  bills.value = billResult?.items || billResult || []
  invoices.value = invoiceResult?.items || invoiceResult || []
  if (failures.length) {
    error.value = failures.join('；')
  }
  loading.value = false
}

function downloadInvoice(invoice) {
  notice.value = ''
  if (!invoice.fileRef) {
    notice.value = '电子发票文件尚未生成，请联系财务或等待发票发送。'
    return
  }
  if (/^https?:\/\//i.test(invoice.fileRef) || invoice.fileRef.startsWith('data:')) {
    window.open(invoice.fileRef, '_blank', 'noopener')
    return
  }
  if (invoice.fileRef.startsWith('mock://') || USING_MOCK) {
    const html = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><title>${invoice.invoiceNo}</title>
<style>body{font-family:"PingFang SC","Microsoft YaHei",sans-serif;padding:40px;color:#1c2b36}h1{font-size:20px}table{border-collapse:collapse;margin-top:20px;width:100%}td,th{border:1px solid #dbe3ea;padding:10px;font-size:13px;text-align:left}th{background:#f4f7fa;width:180px}.muted{color:#6b7c8c;font-size:12px}</style></head>
<body><h1>丰麟云枢 · 订阅费电子发票</h1><p class="muted">本文件由演示环境生成，仅用于界面联调，不具备税务效力。</p>
<table><tr><th>发票号</th><td>${invoice.invoiceNo}</td></tr><tr><th>发票类型</th><td>${INVOICE_TYPE_LABELS[invoice.invoiceType] || invoice.invoiceType}</td></tr>
<tr><th>抬头</th><td>${invoice.title}</td></tr><tr><th>税号</th><td>${invoice.taxNo}</td></tr>
<tr><th>金额</th><td>${formatAmount(invoice.amount, 'CNY')}</td></tr><tr><th>税额</th><td>${formatAmount(invoice.taxAmount, 'CNY')}</td></tr>
<tr><th>价税合计</th><td>${formatAmount(invoice.totalAmount, 'CNY')}</td></tr><tr><th>开具时间</th><td>${invoice.issuedAt || '—'}</td></tr>
<tr><th>关联账单</th><td>${invoice.billNo || invoice.billId || '—'}</td></tr></table></body></html>`
    const blob = new Blob([html], { type: 'text/html;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `${invoice.invoiceNo || 'invoice'}.html`
    link.click()
    URL.revokeObjectURL(url)
    return
  }
  window.open(invoice.fileRef, '_blank', 'noopener')
}

onMounted(load)
</script>

<template>
  <AppShell
    active="billing"
    title="订阅与用量"
    :subtitle="`${session.tenantName} · 当前套餐、席位用量、账单与发票自助查询；只读接口 /api/billing/**`"
  >
    <template #actions>
      <button class="btn" type="button" :disabled="loading" @click="load">
        {{ loading ? '加载中…' : '刷新' }}
      </button>
    </template>

    <StatusState v-if="loading" state="loading" title="正在加载订阅与账单…" />

    <template v-else>
      <div v-if="error" class="notice-bar">
        <span class="notice-tag">提示</span>
        <span>{{ error }}。可重试刷新；联调环境可使用 <code>?mock=1</code> 预览完整数据。</span>
        <button class="btn small" type="button" @click="load">重试</button>
      </div>

      <section v-if="subscription" class="billing-hero" :data-status="status">
        <div class="billing-hero-main">
          <span class="tag" :class="`tone-${tone}`">{{ statusLabel(status) }}</span>
          <h2>{{ planCode }} · {{ planLabel }}</h2>
          <p>{{ bannerText }}</p>
        </div>
        <div class="billing-hero-side">
          <div class="hero-metric">
            <span>席位</span>
            <strong>{{ seatUsed }} / {{ seatQuota }}</strong>
            <div class="seat-meter"><i :style="{ width: `${seatPercent}%` }" /></div>
          </div>
          <div class="hero-metric">
            <span>待收金额</span>
            <strong>{{ formatAmount(outstanding, 'CNY') }}</strong>
          </div>
          <div class="hero-metric">
            <span>订阅到期</span>
            <strong>{{ formatBillingDate(entitlements?.expireAt || subscription.currentPeriodEnd) }}</strong>
          </div>
        </div>
      </section>

      <section v-else class="card">
        <h2>当前租户暂无有效订阅</h2>
        <p class="muted">请联系平台管理员开通试用或正式订阅；开通后此处展示套餐、席位与账期信息。</p>
      </section>

      <div class="tabs" role="tablist">
        <button
          class="tab"
          :class="{ active: activeTab === 'overview' }"
          role="tab"
          :aria-selected="activeTab === 'overview'"
          @click="activeTab = 'overview'"
        >
          订阅概览
        </button>
        <button
          class="tab"
          :class="{ active: activeTab === 'bills' }"
          role="tab"
          :aria-selected="activeTab === 'bills'"
          @click="activeTab = 'bills'"
        >
          账单 <span class="tab-count">{{ bills.length }}</span>
        </button>
        <button
          class="tab"
          :class="{ active: activeTab === 'invoices' }"
          role="tab"
          :aria-selected="activeTab === 'invoices'"
          @click="activeTab = 'invoices'"
        >
          发票 <span class="tab-count">{{ invoices.length }}</span>
        </button>
      </div>

      <template v-if="activeTab === 'overview'">
        <div class="billing-grid">
          <section class="card">
            <div class="section-head">
              <h2>套餐与账期</h2>
              <span class="muted">订阅事实以 billing 为准</span>
            </div>
            <dl class="billing-kv">
              <div><dt>套餐</dt><dd>{{ planCode }} · {{ planLabel }}</dd></div>
              <div><dt>套餐版本</dt><dd>v{{ subscription?.planVersion || '—' }}</dd></div>
              <div><dt>计费周期</dt><dd>{{ CYCLE_LABELS[subscription?.billingCycle] || subscription?.billingCycle || '—' }}</dd></div>
              <div><dt>购买席位</dt><dd>{{ subscription?.seats || '—' }}</dd></div>
              <div><dt>当前账期</dt><dd>{{ formatBillingDate(subscription?.currentPeriodStart) }} 至 {{ formatBillingDate(subscription?.currentPeriodEnd) }}</dd></div>
              <div><dt>试用到期</dt><dd>{{ subscription?.trialEndAt ? formatBillingDate(subscription.trialEndAt) : '—' }}</dd></div>
              <div><dt>自动续费</dt><dd>{{ subscription?.autoRenew ? '开启' : '关闭' }}</dd></div>
              <div><dt>期末取消</dt><dd>{{ subscription?.cancelAtPeriodEnd ? '是' : '否' }}</dd></div>
            </dl>
          </section>

          <section class="card">
            <div class="section-head">
              <h2>席位与单元</h2>
              <span class="tag" :class="`tone-${seatPercent >= 90 ? 'danger' : 'ok'}`">{{ seatPercent }}% 已使用</span>
            </div>
            <div class="seat-block">
              <div class="seat-row">
                <span>活跃席位</span>
                <strong>{{ seatUsed }} / {{ seatQuota }}</strong>
              </div>
              <div class="seat-meter large"><i :style="{ width: `${seatPercent}%` }" /></div>
              <p class="muted">
                席位统计 ACTIVE 账号且有租户 membership；平台三员与服务账号不计入；同一用户多租户各占 1 席。
              </p>
            </div>
            <div class="unit-summary">
              <span>已订阅单元 <b>{{ unitCount }}</b> 个</span>
              <details>
                <summary>查看单元清单</summary>
                <div class="billing-units">
                  <span v-for="unit in entitlements?.units || subscription?.units || []" :key="unit">{{ unit }}</span>
                </div>
              </details>
            </div>
          </section>
        </div>

        <section class="card">
          <div class="section-head">
            <h2>用量说明</h2>
            <span class="muted">席位与单元硬限制；API/存储/事件推送本期只展示不阻断</span>
          </div>
          <div class="usage-strip">
            <div><span>席位配额</span><strong>{{ seatQuota }}</strong></div>
            <div><span>已用席位</span><strong>{{ seatUsed }}</strong></div>
            <div><span>单元数</span><strong>{{ unitCount }}</strong></div>
            <div><span>超额计量</span><strong>按 0 计价</strong></div>
          </div>
          <p class="muted" style="font-size: 12px; margin-top: 10px;">
            套餐变更、加购或席位调整请联系平台管理员；变更事件生效后本页数据自动刷新。
          </p>
        </section>
      </template>

      <section v-else-if="activeTab === 'bills'" class="card">
        <div class="section-head">
          <h2>账单</h2>
          <span class="muted">金额为字符串金额，按 CNY 展示</span>
        </div>
        <table class="billing-table">
          <thead>
            <tr><th>账单号</th><th>账期</th><th>总额</th><th>已收</th><th>状态</th><th>到期日</th></tr>
          </thead>
          <tbody>
            <tr v-for="bill in bills" :key="bill.billId">
              <td>{{ bill.billNo }}</td>
              <td>{{ formatBillingDate(bill.periodStart) }} 至 {{ formatBillingDate(bill.periodEnd) }}</td>
              <td>{{ formatAmount(bill.totalAmount, bill.currency) }}</td>
              <td>{{ formatAmount(bill.paidAmount, bill.currency) }}</td>
              <td><span class="tag" :class="`tone-${statusTone(bill.status)}`">{{ statusLabel(bill.status) }}</span></td>
              <td>{{ bill.dueDate || '—' }}</td>
            </tr>
            <tr v-if="!bills.length">
              <td colspan="6" class="muted" style="text-align: center; padding: 22px;">暂无账单</td>
            </tr>
          </tbody>
        </table>
      </section>

      <section v-else class="card">
        <div class="section-head">
          <h2>发票</h2>
          <span class="muted">电子发票文件可下载；作废发票不提供下载</span>
        </div>
        <table class="billing-table">
          <thead>
            <tr><th>发票号</th><th>类型</th><th>抬头</th><th>价税合计</th><th>状态</th><th>开具时间</th><th>下载</th></tr>
          </thead>
          <tbody>
            <tr v-for="invoice in invoices" :key="invoice.invoiceId">
              <td>{{ invoice.invoiceNo || '—' }}</td>
              <td>{{ INVOICE_TYPE_LABELS[invoice.invoiceType] || invoice.invoiceType }}</td>
              <td>{{ invoice.title }}</td>
              <td>{{ formatAmount(invoice.totalAmount, 'CNY') }}</td>
              <td><span class="tag" :class="`tone-${invoiceStatusTone(invoice.status)}`">{{ invoiceStatusLabel(invoice.status) }}</span></td>
              <td>{{ invoice.issuedAt ? formatBillingDateTime(invoice.issuedAt) : '—' }}</td>
              <td>
                <button
                  class="btn small"
                  type="button"
                  :disabled="invoice.status === 'APPLIED' || invoice.status === 'VOID'"
                  @click="downloadInvoice(invoice)"
                >
                  下载
                </button>
              </td>
            </tr>
            <tr v-if="!invoices.length">
              <td colspan="7" class="muted" style="text-align: center; padding: 22px;">暂无发票</td>
            </tr>
          </tbody>
        </table>
        <p v-if="notice" class="muted" style="font-size: 12px; margin-top: 10px;">{{ notice }}</p>
      </section>

      <p class="muted footnote">
        订阅状态与权益由计费服务发布事件后由租户权益快照重算；本页只读，不直接修改订阅事实。
      </p>
    </template>
  </AppShell>
</template>

<style scoped>
.billing-hero {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  background: linear-gradient(120deg, #0d2b45, #17456b);
  color: #fff;
  border-radius: 16px;
  padding: 22px 26px;
  margin-bottom: 18px;
}
.billing-hero[data-status='TRIAL'],
.billing-hero[data-status='PAST_DUE'] { background: linear-gradient(120deg, #6b3d09, #a05f10); }
.billing-hero[data-status='SUSPENDED'],
.billing-hero[data-status='EXPIRED'] { background: linear-gradient(120deg, #5c1f19, #8f2f26); }
.billing-hero[data-status='CANCELLED'] { background: linear-gradient(120deg, #37424d, #55636f); }
.billing-hero-main h2 { font-size: 22px; margin: 10px 0 8px; color: #fff; }
.billing-hero-main h2 em { font-style: normal; font-size: 14px; color: #b9d3e6; font-weight: 400; }
.billing-hero-main p { margin: 0; font-size: 13px; color: #d5e5f1; line-height: 1.6; max-width: 680px; }
.billing-hero-side { display: flex; gap: 22px; flex-wrap: wrap; }
.hero-metric { min-width: 130px; }
.hero-metric span { display: block; font-size: 11px; color: #a9c3d6; margin-bottom: 4px; }
.hero-metric strong { font-size: 15px; color: #fff; }
.seat-meter { height: 5px; background: rgba(255, 255, 255, 0.22); border-radius: 999px; overflow: hidden; margin-top: 7px; }
.seat-meter i { display: block; height: 100%; background: #39d3bc; border-radius: 999px; }
.billing-grid { display: grid; grid-template-columns: 1.2fr 1fr; gap: 18px; }
.billing-kv { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px 20px; margin: 0; }
.billing-kv div { border-bottom: 1px dashed var(--line); padding-bottom: 8px; }
.billing-kv dt { font-size: 11px; color: var(--muted); margin-bottom: 3px; }
.billing-kv dd { margin: 0; font-size: 13px; }
.seat-row { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 8px; }
.seat-meter.large { background: #e9f0f5; height: 10px; }
.seat-meter.large i { background: var(--teal); }
.seat-block p { font-size: 12px; line-height: 1.6; margin: 10px 0 16px; }
.unit-summary { font-size: 13px; }
.unit-summary details { margin-top: 8px; }
.unit-summary summary { cursor: pointer; color: var(--teal); font-size: 12px; }
.billing-units { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 8px; }
.billing-units span {
  background: #eefaf7;
  border: 1px solid #bfe3dc;
  color: #0a7164;
  border-radius: 5px;
  padding: 2px 6px;
  font-size: 11px;
}
.usage-strip { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.usage-strip div { background: #f7fafc; border: 1px solid var(--line); border-radius: 10px; padding: 12px; }
.usage-strip span { display: block; font-size: 11px; color: var(--muted); margin-bottom: 4px; }
.usage-strip strong { font-size: 17px; }
.billing-table { width: 100%; border-collapse: collapse; font-size: 13px; }
.billing-table th, .billing-table td { text-align: left; padding: 9px 10px; border-bottom: 1px solid var(--line); }
.billing-table th { background: #f8fafc; color: var(--muted); font-weight: 500; }
@media (max-width: 900px) {
  .billing-hero { flex-direction: column; }
  .billing-grid { grid-template-columns: 1fr; }
  .usage-strip { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 620px) {
  .billing-hero { padding: 18px; }
  .billing-hero-side { gap: 14px; }
  .billing-kv { grid-template-columns: 1fr; }
  .usage-strip { grid-template-columns: 1fr; }
  .billing-table { font-size: 12px; }
}
</style>
