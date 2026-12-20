<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { PAYMENT_TERMS, RFQ_STATUSES } from '../../constants'
import { currency, dateText, timeText } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  selected: { type: Object, default: null },
  selectedLoading: { type: Boolean, default: false },
  selectedError: { type: String, default: '' },
  suppliers: { type: Array, default: () => [] },
  requisitions: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] },
  busy: { type: Boolean, default: false }
})

const emit = defineEmits([
  'search', 'reset', 'page-change', 'select', 'create', 'add-quote', 'compare', 'award', 'retry', 'retry-detail'
])

const filters = reactive({ keyword: '', status: 'ALL' })
const createOpen = ref(false)
const quoteOpen = ref(false)
const awardOpen = ref(false)
const awardQuoteId = ref('')
const error = ref('')

const createForm = reactive({ requisitionId: '', title: '', materialSummary: '', deadline: '', remark: '' })
const quoteForm = reactive({
  supplierId: '',
  unitPrice: 0,
  totalPrice: 0,
  leadTimeDays: 15,
  paymentTerm: 'NET_30',
  taxRate: 0.13,
  validUntil: '',
  score: 80,
  remark: ''
})
const awardReason = ref('')

const sortedQuotes = computed(() =>
  [...(props.selected?.quotes || [])].sort((a, b) => Number(b.score) - Number(a.score)))

const canWrite = computed(() => props.permissionSet?.has('scm:purchase:write'))
const canApprove = computed(() => props.permissionSet?.has('scm:purchase:approve'))

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.status = 'ALL'
  emit('reset')
}

function openCreate() {
  error.value = ''
  createForm.requisitionId = props.requisitions[0]?.id || ''
  createForm.title = ''
  createForm.materialSummary = ''
  createForm.deadline = ''
  createForm.remark = ''
  createOpen.value = true
}

function submitCreate() {
  error.value = ''
  if (!createForm.requisitionId) {
    error.value = '请选择已审批请购单'
    return
  }
  if (!createForm.title.trim()) {
    error.value = '请填写询价主题'
    return
  }
  emit('create', { ...createForm })
}

function openQuote() {
  error.value = ''
  quoteForm.supplierId = props.suppliers.find(item => item.status === 'ACTIVE')?.id || ''
  quoteForm.unitPrice = 0
  quoteForm.totalPrice = 0
  quoteForm.leadTimeDays = 15
  quoteForm.paymentTerm = 'NET_30'
  quoteForm.taxRate = 0.13
  quoteForm.validUntil = ''
  quoteForm.score = 80
  quoteForm.remark = ''
  quoteOpen.value = true
}

function submitQuote() {
  error.value = ''
  if (!quoteForm.supplierId) {
    error.value = '请选择报价供应商'
    return
  }
  if (!(Number(quoteForm.unitPrice) > 0)) {
    error.value = '请填写有效报价单价'
    return
  }
  const supplier = props.suppliers.find(item => item.id === quoteForm.supplierId)
  emit('add-quote', props.selected?.id, {
    ...quoteForm,
    supplierName: supplier?.name || '',
    totalPrice: Number(quoteForm.totalPrice) || Number(quoteForm.unitPrice)
  })
}

function openAward(quote) {
  error.value = ''
  awardQuoteId.value = quote.id
  awardReason.value = `综合评分 ${quote.score} 分，报价 ${currency(quote.totalPrice)}，交付 ${quote.leadTimeDays} 天。`
  awardOpen.value = true
}

function submitAward() {
  error.value = ''
  if (awardReason.value.trim().length < 6) {
    error.value = '请填写不少于 6 个字的定标理由'
    return
  }
  emit('award', props.selected?.id, { quoteId: awardQuoteId.value, reason: awardReason.value.trim() })
}

defineExpose({ submitCreate, submitQuote, submitAward })
</script>

<template>
  <section>
    <PermissionNote
      :notes="permissionNotes"
      title="询比价写操作已按权限收起"
      description="当前角色可查看询价与报价，以下入口已隐藏或禁用："
    />

    <div class="scm-toolbar scm-toolbar-stack">
      <div class="scm-filter-row scm-filter-grid">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <span class="scm-search">
            <input v-model="filters.keyword" class="scm-input" type="search" placeholder="询价单号 / 主题 / 物料" @keyup.enter="search" />
          </span>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">状态</span>
          <select v-model="filters.status" class="scm-select">
            <option value="ALL">全部状态</option>
            <option v-for="item in RFQ_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <div class="scm-filter-actions">
          <button class="scm-btn primary" type="button" @click="search">查询</button>
          <button class="scm-btn" type="button" @click="reset">重置</button>
        </div>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少权限 scm:purchase:write，无法新建询价'"
          @click="openCreate"
        >
          新建询价
        </button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载询价单…" />
    <StatusState v-else-if="error" state="error" title="询价单加载失败" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="暂无询价单" description="新建询价并邀请合格供应商报价。">
      <template #action><button class="scm-btn" type="button" @click="reset">重置筛选</button></template>
    </StatusState>

    <div v-else class="scm-rfq-layout">
      <div class="scm-rfq-list">
        <button
          v-for="item in items"
          :key="item.id"
          class="scm-rfq-card"
          :class="{ 'is-active': selected?.id === item.id }"
          type="button"
          @click="emit('select', item.id)"
        >
          <div class="scm-rfq-card-head">
            <strong class="scm-cell-no">{{ item.no }}</strong>
            <StatusBadge kind="rfq" :value="item.status" />
          </div>
          <p class="scm-rfq-title">{{ item.title }}</p>
          <div class="scm-rfq-meta">
            <span>{{ item.quoteCount }} 家报价</span>
            <span>截止 {{ dateText(item.deadline) }}</span>
            <span>{{ item.buyer }}</span>
          </div>
          <div v-if="item.bestQuote" class="scm-rfq-best">
            最优报价 {{ item.bestQuote.supplierName }} · {{ currency(item.bestQuote.totalPrice) }} · {{ item.bestQuote.score }} 分
          </div>
        </button>
        <Pager :total="total" :page="page" :size="size" :sizes="[10, 20]" @change="page => emit('page-change', page)" />
      </div>

      <div class="scm-rfq-detail">
        <StatusState v-if="selectedLoading" state="loading" title="正在加载询价比价明细…" />
        <StatusState
          v-else-if="selectedError"
          state="error"
          title="询价明细加载失败"
          :description="selectedError"
          @retry="emit('retry-detail')"
        />
        <StatusState v-else-if="!selected" state="empty" title="请选择左侧询价单" description="查看报价对比并完成定标。" />
        <template v-else>
          <div class="scm-rfq-hero">
            <div>
              <h3>{{ selected.title }}</h3>
              <p class="scm-muted">{{ selected.materialSummary || '—' }} · 截止 {{ dateText(selected.deadline) }} · 采购员 {{ selected.buyer }}</p>
            </div>
            <StatusBadge kind="rfq" :value="selected.status" />
          </div>

          <div class="scm-rfq-actions">
            <button
              class="scm-btn small"
              type="button"
              :disabled="!canWrite || selected.status === 'AWARDED'"
              :title="!canWrite ? '缺少权限 scm:purchase:write' : selected.status === 'AWARDED' ? '已定标，不可新增报价' : ''"
              @click="openQuote"
            >
              登记报价
            </button>
            <button
              class="scm-btn small"
              type="button"
              :disabled="!canWrite || !['OPEN', 'DRAFT'].includes(selected.status)"
              title="将询价单状态推进到比价中"
              @click="emit('compare', selected)"
            >
              发起比价
            </button>
            <span v-if="selected.status === 'AWARDED'" class="scm-award-banner">
              已定标：{{ selected.quotes.find(item => item.selected)?.supplierName || '—' }}
               · {{ selected.awardReason }}
            </span>
          </div>

          <div v-if="!sortedQuotes.length" class="scm-empty-inline">暂无供应商报价，点击「登记报价」录入。</div>
          <div v-else class="scm-table-wrap">
            <table class="scm-table scm-quote-table">
              <thead>
                <tr>
                  <th>排名</th>
                  <th>供应商</th>
                  <th class="scm-cell-amount">单价</th>
                  <th class="scm-cell-amount">总价</th>
                  <th class="scm-cell-amount">交期</th>
                  <th>付款条件</th>
                  <th>有效期</th>
                  <th class="scm-cell-amount">综合评分</th>
                  <th class="scm-actions-cell">定标</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(quote, index) in sortedQuotes" :key="quote.id" :class="{ 'is-selected': quote.selected }">
                  <td><span class="scm-rank" :class="`rank-${index + 1}`">{{ index + 1 }}</span></td>
                  <td>
                    <div class="scm-cell-main">
                      <strong>{{ quote.supplierName }}</strong>
                      <span class="scm-cell-sub">{{ quote.remark || '—' }}</span>
                    </div>
                  </td>
                  <td class="scm-cell-amount scm-num">{{ currency(quote.unitPrice) }}</td>
                  <td class="scm-cell-amount scm-num">{{ currency(quote.totalPrice) }}</td>
                  <td class="scm-cell-amount">{{ quote.leadTimeDays }} 天</td>
                  <td>{{ PAYMENT_TERMS.find(item => item.value === quote.paymentTerm)?.label || quote.paymentTerm }}</td>
                  <td class="scm-cell-date">{{ dateText(quote.validUntil) }}</td>
                  <td class="scm-cell-amount"><strong class="scm-num">{{ quote.score }}</strong></td>
                  <td class="scm-actions-cell">
                    <span v-if="quote.selected" class="scm-badge ok">已中标</span>
                    <button
                      v-else
                      class="scm-btn small primary"
                      type="button"
                      :disabled="!canApprove || selected.status === 'AWARDED'"
                      :title="!canApprove ? '缺少权限 scm:purchase:approve' : selected.status === 'AWARDED' ? '该询价已定标' : ''"
                      @click="openAward(quote)"
                    >
                      定标
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <p v-if="sortedQuotes.length" class="scm-list-foot scm-muted">
            比价口径：综合评分含质量、交付、价格与服务；最低价不一定中标，需说明定标理由。
          </p>
        </template>
      </div>
    </div>

    <div v-if="createOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建询价">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>新建询价比价</h2><p>登记询价主题与物料范围，邀请合格供应商报价。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <label class="scm-field" style="margin-bottom: 12px;">
            <span class="scm-field-label scm-required">关联已审批请购单</span>
            <select v-model="createForm.requisitionId" class="scm-select">
              <option value="">选择请购单</option>
              <option v-for="item in requisitions" :key="item.id" :value="item.id">
                {{ item.no }} · {{ item.department }} · {{ item.purpose }}
              </option>
            </select>
          </label>
          <label class="scm-field" style="margin-bottom: 12px;">
            <span class="scm-field-label scm-required">询价主题</span>
            <input v-model="createForm.title" class="scm-input" placeholder="如 伺服电机 40 台年度框架询价" />
          </label>
          <label class="scm-field" style="margin-bottom: 12px;">
            <span class="scm-field-label">物料范围</span>
            <input v-model="createForm.materialSummary" class="scm-input" placeholder="物料名称与数量摘要" />
          </label>
          <label class="scm-field" style="margin-bottom: 12px;">
            <span class="scm-field-label">报价截止</span>
            <input v-model="createForm.deadline" class="scm-input" type="date" />
          </label>
          <label class="scm-field">
            <span class="scm-field-label">说明</span>
            <textarea v-model="createForm.remark" class="scm-textarea" placeholder="交付、质保与付款要求" />
          </label>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">创建后状态为草稿，可登记报价。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="createOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="busy" @click="submitCreate">{{ busy ? '创建中…' : '创建询价' }}</button>
          </div>
        </footer>
      </div>
    </div>

    <div v-if="quoteOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="登记报价">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>登记供应商报价</h2><p>仅合格在册供应商可参与报价，报价将进入比价排序。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="quoteOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-form-grid">
            <label class="scm-field span-2">
              <span class="scm-field-label scm-required">供应商</span>
              <select v-model="quoteForm.supplierId" class="scm-select">
                <option value="">选择供应商</option>
                <option v-for="item in suppliers" :key="item.id" :value="item.id" :disabled="item.status !== 'ACTIVE'">
                  {{ item.name }}（{{ item.status === 'ACTIVE' ? '合格在册' : item.status }}）
                </option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label scm-required">报价单价</span>
              <input v-model.number="quoteForm.unitPrice" class="scm-input" type="number" min="0" step="0.01" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">报价总价</span>
              <input v-model.number="quoteForm.totalPrice" class="scm-input" type="number" min="0" step="0.01" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">交付周期（天）</span>
              <input v-model.number="quoteForm.leadTimeDays" class="scm-input" type="number" min="0" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">付款条件</span>
              <select v-model="quoteForm.paymentTerm" class="scm-select">
                <option v-for="item in PAYMENT_TERMS" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label">报价有效期至</span>
              <input v-model="quoteForm.validUntil" class="scm-input" type="date" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">综合评分</span>
              <input v-model.number="quoteForm.score" class="scm-input" type="number" min="0" max="100" />
            </label>
            <label class="scm-field span-2">
              <span class="scm-field-label">备注</span>
              <input v-model="quoteForm.remark" class="scm-input" placeholder="质保、运费或附加条件" />
            </label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">报价时间 {{ timeText(new Date().toISOString()) }}</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="quoteOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="busy" @click="submitQuote">{{ busy ? '提交中…' : '登记报价' }}</button>
          </div>
        </footer>
      </div>
    </div>

    <div v-if="awardOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="询价定标">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>确认询价定标</h2><p>定标后生成采购订单依据，其他报价保留用于历史价对比。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="awardOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-confirm-box">
            询价单：<strong>{{ selected?.no }}</strong><br />
            定标供应商：<strong>{{ sortedQuotes.find(item => item.id === awardQuoteId)?.supplierName }}</strong><br />
            报价总价：<strong>{{ currency(sortedQuotes.find(item => item.id === awardQuoteId)?.totalPrice) }}</strong>
          </div>
          <label class="scm-field" style="margin-top: 14px;">
            <span class="scm-field-label scm-required">定标理由</span>
            <textarea v-model="awardReason" class="scm-textarea" placeholder="说明价格、交付、质量与份额分配考虑" />
          </label>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">定标需采购审批权限 scm:purchase:approve。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="awardOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="busy" @click="submitAward">{{ busy ? '提交中…' : '确认定标' }}</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
