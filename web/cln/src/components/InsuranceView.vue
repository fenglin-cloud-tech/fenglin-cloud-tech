<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusBadge from './StatusBadge.vue'
import {
  CLN_PERMISSIONS,
  claimActionState,
  reconDiffActionState,
  settlementActionState
} from '../permissions'
import {
  CATALOG_GRADES,
  CATALOG_TYPES,
  CLAIM_STATUSES,
  INSURANCE_CATEGORIES,
  RECON_DIFF_STATUSES,
  RECON_DIFF_TYPES,
  RECON_RESOLUTIONS,
  SETTLEMENT_STATUSES
} from '../constants'
import { currency, dateText, dateTimeText, percent, today } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, required: true },
  focus: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['navigate', 'notify'])

const canSettle = computed(() => props.can(CLN_PERMISSIONS.FIN_SETTLE))
const canClaim = computed(() => props.can(CLN_PERMISSIONS.FIN_CLAIM))
const canRecon = computed(() => props.can(CLN_PERMISSIONS.FIN_RECON))
const canCatalogWrite = computed(() => props.can(CLN_PERMISSIONS.FIN_CATALOG_WRITE))

const view = ref('desk')

const desk = reactive({
  chargeId: '',
  visitId: '',
  regionCode: '',
  policyVersion: '',
  preview: null,
  settlement: null,
  loading: false,
  previewing: false,
  submitting: false,
  error: ''
})

const settlements = reactive({
  items: [],
  loading: false,
  error: '',
  hint: '',
  lookupId: ''
})

const claims = reactive({
  items: [],
  loading: false,
  error: '',
  hint: '',
  lookupId: '',
  createOpen: false,
  periodStart: today(),
  periodEnd: today(),
  regionCode: '',
  settlementIds: [],
  submitting: false,
  createError: ''
})

const receipts = reactive({
  items: [],
  loading: false,
  error: '',
  claimId: '',
  amount: '',
  receivedDate: today(),
  bankReference: '',
  submitting: false
})

const diffs = reactive({
  items: [],
  loading: false,
  error: '',
  claimId: '',
  status: 'ALL',
  dialogOpen: false,
  target: null,
  resolution: 'ADJUST',
  reason: '',
  voucherRef: '',
  submitting: false,
  dialogError: ''
})

const catalogs = reactive({
  items: [],
  total: 0,
  page: 1,
  size: 10,
  loading: false,
  error: '',
  regionCode: '',
  policyVersion: '',
  catalogType: 'ALL',
  createOpen: false,
  submitting: false,
  form: {
    regionCode: '',
    policyVersion: '',
    catalogType: 'DRUG',
    insuranceCode: '',
    itemCode: '',
    reimburseGrade: 'B',
    selfPayRatio: 0.3,
    limitAmount: '',
    effectiveFrom: today(),
    effectiveTo: ''
  },
  mappingOpen: false,
  mappingForm: {
    itemId: '',
    regionCode: '',
    policyVersion: '',
    insuranceCode: '',
    grade: 'B'
  }
})

const drg = reactive({
  visitId: '',
  loading: false,
  error: '',
  result: null
})

const settlementState = computed(() => settlementActionState(desk.settlement || {}, { can: props.can }))
const confirmedSettlements = computed(() =>
  settlements.items.filter(item => item.status === 'CONFIRMED')
)

async function loadSettlement(settlementId) {
  if (!settlementId) {
    return
  }
  desk.loading = true
  desk.error = ''
  try {
    desk.settlement = await props.client.getSettlement(settlementId)
    desk.chargeId = desk.settlement.chargeId
    desk.visitId = desk.settlement.visitId
    desk.regionCode = desk.settlement.regionCode || desk.regionCode
  } catch (error) {
    desk.settlement = null
    desk.error = error.message || '结算单加载失败'
  } finally {
    desk.loading = false
  }
}

async function previewSettlement() {
  if (!desk.chargeId || !desk.visitId) {
    desk.error = '收费单与就诊标识必填，可从医疗收费带入'
    return
  }
  if (!desk.regionCode.trim()) {
    desk.error = '医保地区编码必填'
    return
  }
  desk.previewing = true
  desk.error = ''
  try {
    desk.preview = await props.client.previewSettlement({
      visitId: desk.visitId,
      chargeId: desk.chargeId,
      regionCode: desk.regionCode,
      policyVersion: desk.policyVersion
    })
    emit('notify', '医保预结算完成')
  } catch (error) {
    desk.preview = null
    desk.error = error.message || '预结算失败'
  } finally {
    desk.previewing = false
  }
}

async function createSettlement() {
  desk.submitting = true
  desk.error = ''
  try {
    desk.settlement = await props.client.createSettlement({
      chargeId: desk.chargeId,
      visitId: desk.visitId,
      regionCode: desk.regionCode,
      policyVersion: desk.policyVersion
    })
    emit('notify', `结算单已创建：${desk.settlement.settlementNo}`)
    await loadSettlements()
  } catch (error) {
    desk.error = error.message || '结算单创建失败'
  } finally {
    desk.submitting = false
  }
}

async function confirmSettlement() {
  desk.submitting = true
  desk.error = ''
  try {
    desk.settlement = await props.client.confirmSettlement(desk.settlement.settlementId)
    emit('notify', `正式结算完成，平台流水 ${desk.settlement.platformSerial}`)
    await loadSettlements()
  } catch (error) {
    desk.error = error.message || '正式结算失败'
  } finally {
    desk.submitting = false
  }
}

async function voidSettlement() {
  const reason = typeof window !== 'undefined' ? window.prompt('撤销原因', '结算信息需更正') : ''
  if (reason === null) {
    return
  }
  desk.submitting = true
  desk.error = ''
  try {
    desk.settlement = await props.client.voidSettlement(desk.settlement.settlementId, {
      reason: reason || '撤销'
    })
    emit('notify', '结算单已撤销')
    await loadSettlements()
  } catch (error) {
    desk.error = error.message || '撤销失败'
  } finally {
    desk.submitting = false
  }
}

async function loadSettlements() {
  settlements.loading = true
  settlements.error = ''
  settlements.hint = ''
  try {
    if (props.client.mock) {
      const page = await props.client.supplement.listSettlements({ size: 100 })
      settlements.items = page.items
    } else {
      settlements.items = []
      settlements.hint = '结算单列表不在 OpenAPI 契约内：真实模式请按结算单标识查询。'
    }
  } catch (error) {
    settlements.error = error.message || '结算单列表加载失败'
  } finally {
    settlements.loading = false
  }
}

async function lookupSettlement() {
  if (!settlements.lookupId.trim()) {
    return
  }
  try {
    const settlement = await props.client.getSettlement(settlements.lookupId.trim())
    settlements.items = [settlement]
    settlements.error = ''
  } catch (error) {
    settlements.error = error.message || '结算单查询失败'
  }
}

async function loadClaims() {
  claims.loading = true
  claims.error = ''
  claims.hint = ''
  try {
    if (props.client.mock) {
      const page = await props.client.supplement.listClaims({ size: 100 })
      claims.items = page.items
    } else {
      claims.items = []
      claims.hint = '申报批次列表不在 OpenAPI 契约内：真实模式请按批次标识查询。'
    }
  } catch (error) {
    claims.error = error.message || '申报批次加载失败'
  } finally {
    claims.loading = false
  }
}

function openClaimCreate() {
  claims.createOpen = true
  claims.periodStart = today()
  claims.periodEnd = today()
  claims.regionCode = desk.regionCode || ''
  claims.settlementIds = []
  claims.createError = ''
  if (!settlements.items.length) {
    loadSettlements()
  }
}

async function submitClaim() {
  claims.submitting = true
  claims.createError = ''
  try {
    const claim = await props.client.createClaim({
      periodStart: claims.periodStart,
      periodEnd: claims.periodEnd,
      regionCode: claims.regionCode,
      settlementIds: claims.settlementIds
    })
    claims.createOpen = false
    emit('notify', `申报批次已生成：${claim.claimNo}`)
    await loadClaims()
  } catch (error) {
    claims.createError = error.message || '申报批次生成失败'
  } finally {
    claims.submitting = false
  }
}

async function submitClaimBatch(claim) {
  try {
    await props.client.submitClaim(claim.claimId)
    emit('notify', `申报已提交：${claim.claimNo}`)
    await loadClaims()
    await loadSettlements()
  } catch (error) {
    emit('notify', error.message || '申报提交失败')
  }
}

async function lookupClaim() {
  if (!claims.lookupId.trim()) {
    return
  }
  try {
    const claim = await props.client.getClaim(claims.lookupId.trim())
    claims.items = [claim]
    claims.error = ''
  } catch (error) {
    claims.error = error.message || '申报批次查询失败'
  }
}

async function loadRecon() {
  diffs.loading = true
  diffs.error = ''
  try {
    const page = await props.client.listReconDiffs({
      claimId: diffs.claimId,
      status: diffs.status === 'ALL' ? '' : diffs.status,
      size: 100
    })
    diffs.items = page.items
    if (diffs.claimId) {
      await loadReceipts()
    }
  } catch (error) {
    diffs.error = error.message || '对账差异加载失败'
  } finally {
    diffs.loading = false
  }
}

async function loadReceipts() {
  receipts.error = ''
  if (!diffs.claimId) {
    receipts.items = []
    return
  }
  receipts.loading = true
  try {
    if (props.client.mock) {
      receipts.items = await props.client.supplement.listReceipts({ claimId: diffs.claimId })
    } else {
      receipts.items = []
    }
  } catch (error) {
    receipts.error = error.message || '回款记录加载失败'
  } finally {
    receipts.loading = false
  }
}

async function submitReceipt() {
  if (!diffs.claimId) {
    receipts.error = '请先选择申报批次'
    return
  }
  receipts.submitting = true
  receipts.error = ''
  try {
    await props.client.createInsuranceReceipt({
      claimId: diffs.claimId,
      amount: Number(receipts.amount),
      receivedDate: receipts.receivedDate,
      bankReference: receipts.bankReference
    })
    emit('notify', '医保回款已登记')
    receipts.amount = ''
    receipts.bankReference = ''
    await loadReceipts()
    await loadRecon()
    await loadClaims()
  } catch (error) {
    receipts.error = error.message || '回款登记失败'
  } finally {
    receipts.submitting = false
  }
}

function openResolve(diff) {
  diffs.dialogOpen = true
  diffs.target = diff
  diffs.resolution = 'ADJUST'
  diffs.reason = ''
  diffs.voucherRef = ''
  diffs.dialogError = ''
}

async function submitResolve() {
  if (!diffs.reason.trim()) {
    diffs.dialogError = '请填写处理原因'
    return
  }
  diffs.submitting = true
  diffs.dialogError = ''
  try {
    await props.client.resolveReconDiff(diffs.target.diffId, {
      resolution: diffs.resolution,
      reason: diffs.reason,
      voucherRef: diffs.voucherRef
    })
    emit('notify', '对账差异已处理')
    diffs.dialogOpen = false
    await loadRecon()
  } catch (error) {
    diffs.dialogError = error.message || '差异处理失败'
  } finally {
    diffs.submitting = false
  }
}

async function loadCatalogs(page = catalogs.page) {
  catalogs.loading = true
  catalogs.error = ''
  try {
    const data = await props.client.listInsuranceCatalogs({
      regionCode: catalogs.regionCode,
      policyVersion: catalogs.policyVersion,
      catalogType: catalogs.catalogType === 'ALL' ? '' : catalogs.catalogType,
      page,
      size: catalogs.size
    })
    catalogs.items = data.items
    catalogs.total = data.total
    catalogs.page = data.page
  } catch (error) {
    catalogs.error = error.message || '医保目录加载失败'
  } finally {
    catalogs.loading = false
  }
}

async function submitCatalog() {
  catalogs.submitting = true
  catalogs.error = ''
  try {
    await props.client.createInsuranceCatalog(catalogs.form)
    emit('notify', '医保目录版本已新增')
    catalogs.createOpen = false
    await loadCatalogs(1)
  } catch (error) {
    catalogs.error = error.message || '医保目录新增失败'
  } finally {
    catalogs.submitting = false
  }
}

async function submitMapping() {
  catalogs.submitting = true
  catalogs.error = ''
  try {
    await props.client.mapMedicalItemInsurance(catalogs.mappingForm.itemId, catalogs.mappingForm)
    emit('notify', '收费项目医保映射已保存')
    catalogs.mappingOpen = false
  } catch (error) {
    catalogs.error = error.message || '医保映射失败'
  } finally {
    catalogs.submitting = false
  }
}

async function simulateDrg() {
  if (!drg.visitId.trim()) {
    drg.error = '请输入就诊标识'
    return
  }
  drg.loading = true
  drg.error = ''
  try {
    drg.result = await props.client.simulateDrg(drg.visitId.trim())
  } catch (error) {
    drg.result = null
    drg.error = error.message || 'DRG 模拟失败'
  } finally {
    drg.loading = false
  }
}

watch(view, key => {
  if (key === 'settlements') {
    loadSettlements()
  }
  if (key === 'claims') {
    loadClaims()
    loadSettlements()
  }
  if (key === 'recon') {
    loadRecon()
    loadClaims()
  }
  if (key === 'catalog') {
    loadCatalogs(1)
  }
})

watch(
  () => props.focus,
  focus => {
    if (focus?.tab === 'insurance') {
      if (focus.chargeId) {
        desk.chargeId = focus.chargeId
        view.value = 'desk'
      }
      if (focus.visitId) {
        desk.visitId = focus.visitId
        view.value = 'desk'
      }
    }
  },
  { deep: true }
)

onMounted(() => {
  if (props.focus?.chargeId) {
    desk.chargeId = props.focus.chargeId
  }
  if (props.focus?.visitId) {
    desk.visitId = props.focus.visitId
  }
  loadSettlements()
  loadClaims()
})
</script>

<template>
  <section class="cln-view">
    <div class="cln-subnav">
      <button type="button" :class="{ active: view === 'desk' }" @click="view = 'desk'">结算台</button>
      <button type="button" :class="{ active: view === 'settlements' }" @click="view = 'settlements'">结算单</button>
      <button type="button" :class="{ active: view === 'claims' }" @click="view = 'claims'">申报批次</button>
      <button type="button" :class="{ active: view === 'recon' }" @click="view = 'recon'">回款对账</button>
      <button type="button" :class="{ active: view === 'catalog' }" @click="view = 'catalog'">医保目录</button>
      <button type="button" :class="{ active: view === 'drg' }" @click="view = 'drg'">DRG 模拟</button>
    </div>

    <template v-if="view === 'desk'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>医保结算台</h3>
            <p class="cln-muted">预结算按基金 / 个人账户 / 自付 / 自费四段展示，逐项可查看拒付原因。</p>
          </div>
          <div class="cln-inline">
            <input v-model="settlements.lookupId" class="cln-input-inline" type="text" placeholder="结算单标识" />
            <button class="cln-btn small" type="button" @click="lookupSettlement">调单</button>
          </div>
        </header>

        <form class="cln-filter" @submit.prevent="previewSettlement">
          <label class="cln-field"><span>收费单标识 *</span><input v-model="desk.chargeId" type="text" placeholder="chg_xxx" /></label>
          <label class="cln-field"><span>就诊标识 *</span><input v-model="desk.visitId" type="text" placeholder="vis_xxx" /></label>
          <label class="cln-field"><span>地区编码 *</span><input v-model="desk.regionCode" type="text" placeholder="按医保政策配置" /></label>
          <label class="cln-field"><span>政策版本</span><input v-model="desk.policyVersion" type="text" placeholder="如 2026.1" /></label>
          <button class="cln-btn small primary" type="submit" :disabled="desk.previewing || !canSettle">
            {{ desk.previewing ? '预结算中…' : '预结算' }}
          </button>
        </form>

        <div v-if="desk.error" class="cln-alert danger">{{ desk.error }}</div>
        <div v-if="desk.loading" class="cln-empty">加载中…</div>

        <div v-if="desk.preview" class="cln-settle-preview">
          <div class="cln-split-band">
            <div><span>合计</span><strong>{{ currency(desk.preview.totalAmount) }}</strong></div>
            <div class="fund"><span>医保基金</span><strong>{{ currency(desk.preview.fundAmount) }}</strong></div>
            <div class="account"><span>个人账户</span><strong>{{ currency(desk.preview.accountAmount) }}</strong></div>
            <div class="self"><span>个人自付</span><strong>{{ currency(desk.preview.selfPayAmount) }}</strong></div>
            <div><span>起付线</span><strong>{{ currency(desk.preview.deductibleAmount) }}</strong></div>
            <div><span>报销比例</span><strong>{{ percent(desk.preview.reimburseRatio) }}</strong></div>
          </div>
          <p class="cln-muted">测算来源：{{ desk.preview.source }}（LOCAL_RULE 为本地规则，PLATFORM 为医保平台返回）</p>
          <table class="cln-table compact">
            <thead><tr><th>明细</th><th>医保编码</th><th>等级</th><th class="num">金额</th><th class="num">基金</th><th class="num">自付</th><th>拒付原因</th></tr></thead>
            <tbody>
              <tr v-for="line in desk.preview.lines" :key="line.chargeLineId">
                <td class="mono">{{ line.chargeLineId }}</td>
                <td class="mono">{{ line.insuranceCode }}</td>
                <td><StatusBadge :value="line.grade" kind="INSURANCE_CATEGORIES" /></td>
                <td class="num">{{ currency(line.amount) }}</td>
                <td class="num">{{ currency(line.fundAmount) }}</td>
                <td class="num">{{ currency(line.selfPayAmount) }}</td>
                <td>{{ line.rejectReason || '—' }}</td>
              </tr>
            </tbody>
          </table>
          <div class="cln-form-actions">
            <button class="cln-btn small primary" type="button" :disabled="desk.submitting || !canSettle" @click="createSettlement">
              生成结算单
            </button>
          </div>
        </div>

        <div v-if="desk.settlement" class="cln-receipt">
          <header>
            <span>医保结算单</span>
            <StatusBadge :value="desk.settlement.status" kind="SETTLEMENT_STATUSES" />
          </header>
          <strong class="cln-receipt-no">{{ desk.settlement.settlementNo }}</strong>
          <div class="cln-money-grid">
            <div><span>基金</span><strong>{{ currency(desk.settlement.fundAmount) }}</strong></div>
            <div><span>个人账户</span><strong>{{ currency(desk.settlement.accountAmount) }}</strong></div>
            <div><span>自付</span><strong>{{ currency(desk.settlement.selfPayAmount) }}</strong></div>
            <div><span>平台流水</span><strong class="mono">{{ desk.settlement.platformSerial || '待返回' }}</strong></div>
          </div>
          <p class="cln-muted">政策版本 {{ desk.settlement.policyVersion }} · 结算时间 {{ dateTimeText(desk.settlement.settledAt) }}</p>
          <div class="cln-inline">
            <button class="cln-btn small primary" type="button" :disabled="!settlementState.confirm.allowed || desk.submitting" @click="confirmSettlement">
              正式结算
            </button>
            <button class="cln-btn small" type="button" :disabled="!settlementState.void.allowed || desk.submitting" @click="voidSettlement">撤销结算</button>
            <button class="cln-btn small" type="button" @click="emit('navigate', 'charge', { chargeId: desk.settlement.chargeId })">查看收费单</button>
          </div>
          <p v-if="!settlementState.confirm.allowed" class="cln-muted">{{ settlementState.confirm.reason }}</p>
        </div>
      </article>
    </template>

    <template v-else-if="view === 'settlements'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>结算单</h3>
            <p class="cln-muted">基金 / 账户 / 自付分段与平台流水，可进入结算台撤销。</p>
          </div>
          <div class="cln-inline">
            <input v-model="settlements.lookupId" class="cln-input-inline" type="text" placeholder="结算单标识" />
            <button class="cln-btn small" type="button" @click="lookupSettlement">查询</button>
            <button class="cln-btn small" type="button" @click="loadSettlements">刷新</button>
          </div>
        </header>
        <div v-if="settlements.hint" class="cln-alert info">{{ settlements.hint }}</div>
        <div v-if="settlements.error" class="cln-alert danger">{{ settlements.error }}</div>
        <div v-if="settlements.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!settlements.items.length" class="cln-empty">暂无结算单。</div>
        <table v-else class="cln-table clickable">
          <thead><tr><th>结算单</th><th>就诊</th><th class="num">基金</th><th class="num">账户</th><th class="num">自付</th><th>政策版本</th><th>状态</th></tr></thead>
          <tbody>
            <tr v-for="row in settlements.items" :key="row.settlementId" @click="desk.settlement = row; view = 'desk'">
              <td class="mono">{{ row.settlementNo }}</td>
              <td class="mono">{{ row.visitId }}</td>
              <td class="num">{{ currency(row.fundAmount) }}</td>
              <td class="num">{{ currency(row.accountAmount) }}</td>
              <td class="num">{{ currency(row.selfPayAmount) }}</td>
              <td>{{ row.policyVersion }}</td>
              <td><StatusBadge :value="row.status" kind="SETTLEMENT_STATUSES" /></td>
            </tr>
          </tbody>
        </table>
      </article>
    </template>

    <template v-else-if="view === 'claims'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>申报批次</h3>
            <p class="cln-muted">按期间与地区汇总已结算单，提交医保平台并跟踪受理状态。</p>
          </div>
          <div class="cln-inline">
            <input v-model="claims.lookupId" class="cln-input-inline" type="text" placeholder="申报批次标识" />
            <button class="cln-btn small" type="button" @click="lookupClaim">查询</button>
            <button v-if="canClaim" class="cln-btn small primary" type="button" @click="openClaimCreate">生成申报批次</button>
          </div>
        </header>
        <div v-if="claims.hint" class="cln-alert info">{{ claims.hint }}</div>
        <div v-if="claims.error" class="cln-alert danger">{{ claims.error }}</div>
        <div v-if="claims.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!claims.items.length" class="cln-empty">暂无申报批次。</div>
        <table v-else class="cln-table">
          <thead><tr><th>批次</th><th class="num">结算单数</th><th class="num">总额</th><th class="num">基金</th><th>平台批次</th><th>状态</th><th>操作</th></tr></thead>
          <tbody>
            <tr v-for="claim in claims.items" :key="claim.claimId">
              <td class="mono">{{ claim.claimNo }}</td>
              <td class="num">{{ claim.settlementCount }}</td>
              <td class="num">{{ currency(claim.totalAmount) }}</td>
              <td class="num">{{ currency(claim.fundAmount) }}</td>
              <td class="mono">{{ claim.platformBatchNo || '—' }}</td>
              <td><StatusBadge :value="claim.status" kind="CLAIM_STATUSES" /></td>
              <td>
                <button
                  class="cln-btn tiny primary"
                  type="button"
                  :disabled="!claimActionState(claim, { can: props.can }).submit.allowed"
                  :title="claimActionState(claim, { can: props.can }).submit.reason"
                  @click="submitClaimBatch(claim)"
                >
                  提交申报
                </button>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-if="claims.items.some(item => item.rejectReason)" class="cln-danger-text" style="margin-top: 8px;">
          拒付原因：{{ claims.items.find(item => item.rejectReason)?.rejectReason }}
        </p>
      </article>
    </template>

    <template v-else-if="view === 'recon'">
      <div class="cln-split">
        <div class="cln-pane">
          <article class="cln-card">
            <header class="cln-card-head">
              <div>
                <h3>回款登记</h3>
                <p class="cln-muted">按申报批次登记医保回款，核对基金到账金额。</p>
              </div>
            </header>
            <div class="cln-form grid-2">
              <label class="cln-field">
                <span>申报批次 *</span>
                <select v-model="diffs.claimId" @change="loadRecon">
                  <option value="">请选择批次</option>
                  <option v-for="claim in claims.items" :key="claim.claimId" :value="claim.claimId">
                    {{ claim.claimNo }} · {{ currency(claim.fundAmount) }}
                  </option>
                </select>
              </label>
              <label class="cln-field"><span>回款金额</span><input v-model="receipts.amount" type="number" step="0.01" /></label>
              <label class="cln-field"><span>到账日期</span><input v-model="receipts.receivedDate" type="date" /></label>
              <label class="cln-field"><span>银行流水号</span><input v-model="receipts.bankReference" type="text" /></label>
            </div>
            <div class="cln-form-actions">
              <button class="cln-btn small primary" type="button" :disabled="receipts.submitting || !canRecon" @click="submitReceipt">登记回款</button>
            </div>
            <div v-if="receipts.error" class="cln-alert danger">{{ receipts.error }}</div>
            <h4 class="cln-sub-title">回款记录</h4>
            <div v-if="!receipts.items.length" class="cln-empty">暂无回款记录。</div>
            <table v-else class="cln-table compact">
              <thead><tr><th>回款单</th><th class="num">金额</th><th>到账日期</th><th>银行流水</th><th>状态</th></tr></thead>
              <tbody>
                <tr v-for="row in receipts.items" :key="row.receiptId">
                  <td class="mono">{{ row.receiptId }}</td>
                  <td class="num">{{ currency(row.amount) }}</td>
                  <td>{{ dateText(row.receivedDate) }}</td>
                  <td class="mono">{{ row.bankReference || '—' }}</td>
                  <td>{{ row.status }}</td>
                </tr>
              </tbody>
            </table>
          </article>
        </div>

        <div class="cln-pane">
          <article class="cln-card">
            <header class="cln-card-head">
              <div>
                <h3>对账差异</h3>
                <p class="cln-muted">少付、拒付与金额不符需登记原因并选择处理方式。</p>
              </div>
              <div class="cln-inline">
                <select v-model="diffs.status" class="cln-input-inline" @change="loadRecon">
                  <option value="ALL">全部</option>
                  <option v-for="item in RECON_DIFF_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
                <button class="cln-btn tiny" type="button" @click="loadRecon">刷新</button>
              </div>
            </header>
            <div v-if="diffs.error" class="cln-alert danger">{{ diffs.error }}</div>
            <div v-if="diffs.loading" class="cln-empty">加载中…</div>
            <div v-else-if="!diffs.items.length" class="cln-empty">暂无对账差异。</div>
            <table v-else class="cln-table compact">
              <thead><tr><th>差异</th><th>类型</th><th class="num">金额</th><th>状态</th><th>操作</th></tr></thead>
              <tbody>
                <tr v-for="diff in diffs.items" :key="diff.diffId">
                  <td>
                    <strong class="mono">{{ diff.diffId }}</strong>
                    <p class="cln-muted">{{ diff.reason }}</p>
                  </td>
                  <td>{{ RECON_DIFF_TYPES.find(t => t.value === diff.diffType)?.label }}</td>
                  <td class="num">{{ currency(diff.diffAmount) }}</td>
                  <td><StatusBadge :value="diff.status" kind="RECON_DIFF_STATUSES" /></td>
                  <td>
                    <button
                      class="cln-btn tiny"
                      type="button"
                      :disabled="!reconDiffActionState(diff, { can: props.can }).resolve.allowed"
                      :title="reconDiffActionState(diff, { can: props.can }).resolve.reason"
                      @click="openResolve(diff)"
                    >
                      处理
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </article>
        </div>
      </div>
    </template>

    <template v-else-if="view === 'catalog'">
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>医保目录</h3>
            <p class="cln-muted">按地区与政策版本维护目录，支持收费项目映射与自付比例。</p>
          </div>
          <div class="cln-inline">
            <button v-if="canCatalogWrite" class="cln-btn small" type="button" @click="catalogs.mappingOpen = true">项目映射</button>
            <button v-if="canCatalogWrite" class="cln-btn small primary" type="button" @click="catalogs.createOpen = true">新增目录</button>
          </div>
        </header>
        <form class="cln-filter" @submit.prevent="loadCatalogs(1)">
          <label class="cln-field"><span>地区编码</span><input v-model="catalogs.regionCode" type="text" /></label>
          <label class="cln-field"><span>政策版本</span><input v-model="catalogs.policyVersion" type="text" /></label>
          <label class="cln-field">
            <span>目录类型</span>
            <select v-model="catalogs.catalogType">
              <option value="ALL">全部</option>
              <option v-for="item in CATALOG_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <button class="cln-btn small primary" type="submit">查询</button>
        </form>
        <div v-if="catalogs.error" class="cln-alert danger">{{ catalogs.error }}</div>
        <div v-if="catalogs.loading" class="cln-empty">加载中…</div>
        <div v-else-if="!catalogs.items.length" class="cln-empty">暂无目录版本。</div>
        <table v-else class="cln-table">
          <thead><tr><th>医保编码</th><th>类型</th><th>项目编码</th><th>等级</th><th class="num">自付比例</th><th class="num">限额</th><th>生效期</th><th>状态</th></tr></thead>
          <tbody>
            <tr v-for="row in catalogs.items" :key="row.catalogId">
              <td class="mono">{{ row.insuranceCode }}</td>
              <td>{{ CATALOG_TYPES.find(t => t.value === row.catalogType)?.label }}</td>
              <td class="mono">{{ row.itemCode || '—' }}</td>
              <td><StatusBadge :value="row.reimburseGrade" kind="CATALOG_GRADES" /></td>
              <td class="num">{{ percent(row.selfPayRatio) }}</td>
              <td class="num">{{ row.limitAmount === null ? '—' : currency(row.limitAmount) }}</td>
              <td>{{ dateText(row.effectiveFrom) }} ~ {{ dateText(row.effectiveTo) }}</td>
              <td>{{ row.status }}</td>
            </tr>
          </tbody>
        </table>
        <footer v-if="catalogs.total > catalogs.size" class="cln-pager">
          <button class="cln-btn tiny" type="button" :disabled="catalogs.page <= 1" @click="loadCatalogs(catalogs.page - 1)">上一页</button>
          <span>第 {{ catalogs.page }} 页 / 共 {{ Math.max(1, Math.ceil(catalogs.total / catalogs.size)) }} 页</span>
          <button class="cln-btn tiny" type="button" :disabled="catalogs.page >= Math.ceil(catalogs.total / catalogs.size)" @click="loadCatalogs(catalogs.page + 1)">下一页</button>
        </footer>
      </article>
    </template>

    <template v-else>
      <article class="cln-card">
        <header class="cln-card-head">
          <div>
            <h3>DRG / DIP 模拟</h3>
            <p class="cln-muted">按就诊测算病组、权重与预估拨付，仅作运营参考。</p>
          </div>
        </header>
        <form class="cln-filter" @submit.prevent="simulateDrg">
          <label class="cln-field" style="flex: 1;"><span>就诊标识 *</span><input v-model="drg.visitId" type="text" placeholder="vis_xxx" /></label>
          <button class="cln-btn small primary" type="submit" :disabled="drg.loading">{{ drg.loading ? '测算中…' : '开始模拟' }}</button>
        </form>
        <div v-if="drg.error" class="cln-alert danger">{{ drg.error }}</div>
        <div v-if="drg.result && !drg.result.available" class="cln-alert info">该就诊暂无可用病组，需先完成主诊断与费用归集。</div>
        <div v-if="drg.result && drg.result.available" class="cln-drg">
          <div>
            <span class="cln-kicker">{{ drg.result.drgCode }}</span>
            <h4>{{ drg.result.drgName }}</h4>
            <p class="cln-muted">来源 {{ drg.result.source }} · 权重 {{ drg.result.weight }}</p>
          </div>
          <div class="cln-money-grid">
            <div><span>预估拨付</span><strong>{{ currency(drg.result.estimatedPayment) }}</strong></div>
            <div><span>项目付费</span><strong>{{ currency(drg.result.feeForServiceAmount) }}</strong></div>
            <div><span>差额</span><strong>{{ currency(drg.result.diffAmount) }}</strong></div>
          </div>
        </div>
      </article>
    </template>

    <div v-if="claims.createOpen" class="cln-modal-mask" @click.self="claims.createOpen = false">
      <div class="cln-modal" role="dialog" aria-label="生成申报批次">
        <header class="cln-modal-head">
          <h3>生成申报批次</h3>
          <button class="cln-btn tiny" type="button" @click="claims.createOpen = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form grid-2">
          <label class="cln-field"><span>期间开始 *</span><input v-model="claims.periodStart" type="date" /></label>
          <label class="cln-field"><span>期间结束 *</span><input v-model="claims.periodEnd" type="date" /></label>
          <label class="cln-field span-2"><span>地区编码 *</span><input v-model="claims.regionCode" type="text" /></label>
          <div class="span-2">
            <span class="cln-field-label">指定结算单（不选则按期间汇总已结算单）</span>
            <div v-if="!confirmedSettlements.length" class="cln-empty">暂无可申报的已结算单。</div>
            <label v-for="row in confirmedSettlements" :key="row.settlementId" class="cln-check">
              <input v-model="claims.settlementIds" type="checkbox" :value="row.settlementId" />
              {{ row.settlementNo }} · 基金 {{ currency(row.fundAmount) }}
            </label>
          </div>
          <div v-if="claims.createError" class="cln-alert danger span-2">{{ claims.createError }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="claims.createOpen = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="claims.submitting" @click="submitClaim">生成批次</button>
        </footer>
      </div>
    </div>

    <div v-if="diffs.dialogOpen" class="cln-modal-mask" @click.self="diffs.dialogOpen = false">
      <div class="cln-modal" role="dialog" aria-label="处理对账差异">
        <header class="cln-modal-head">
          <h3>处理对账差异</h3>
          <button class="cln-btn tiny" type="button" @click="diffs.dialogOpen = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form">
          <p class="cln-muted">{{ diffs.target?.diffId }} · {{ currency(diffs.target?.diffAmount) }} · {{ diffs.target?.reason }}</p>
          <label class="cln-field">
            <span>处理方式 *</span>
            <select v-model="diffs.resolution">
              <option v-for="item in RECON_RESOLUTIONS" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field"><span>处理原因 *</span><input v-model="diffs.reason" type="text" maxlength="200" /></label>
          <label class="cln-field"><span>凭证号</span><input v-model="diffs.voucherRef" type="text" /></label>
          <div v-if="diffs.dialogError" class="cln-alert danger">{{ diffs.dialogError }}</div>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="diffs.dialogOpen = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="diffs.submitting" @click="submitResolve">确认处理</button>
        </footer>
      </div>
    </div>

    <div v-if="catalogs.createOpen" class="cln-modal-mask" @click.self="catalogs.createOpen = false">
      <div class="cln-modal" role="dialog" aria-label="新增医保目录">
        <header class="cln-modal-head">
          <h3>新增医保目录版本</h3>
          <button class="cln-btn tiny" type="button" @click="catalogs.createOpen = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form grid-2">
          <label class="cln-field"><span>地区编码 *</span><input v-model="catalogs.form.regionCode" type="text" /></label>
          <label class="cln-field"><span>政策版本 *</span><input v-model="catalogs.form.policyVersion" type="text" /></label>
          <label class="cln-field">
            <span>目录类型 *</span>
            <select v-model="catalogs.form.catalogType">
              <option v-for="item in CATALOG_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field"><span>医保编码 *</span><input v-model="catalogs.form.insuranceCode" type="text" /></label>
          <label class="cln-field"><span>收费项目编码</span><input v-model="catalogs.form.itemCode" type="text" /></label>
          <label class="cln-field">
            <span>报销等级 *</span>
            <select v-model="catalogs.form.reimburseGrade">
              <option v-for="item in CATALOG_GRADES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="cln-field"><span>自付比例</span><input v-model.number="catalogs.form.selfPayRatio" type="number" step="0.01" min="0" max="1" /></label>
          <label class="cln-field"><span>限额</span><input v-model="catalogs.form.limitAmount" type="number" step="0.01" /></label>
          <label class="cln-field"><span>生效日期 *</span><input v-model="catalogs.form.effectiveFrom" type="date" /></label>
          <label class="cln-field"><span>失效日期</span><input v-model="catalogs.form.effectiveTo" type="date" /></label>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="catalogs.createOpen = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="catalogs.submitting" @click="submitCatalog">保存目录</button>
        </footer>
      </div>
    </div>

    <div v-if="catalogs.mappingOpen" class="cln-modal-mask" @click.self="catalogs.mappingOpen = false">
      <div class="cln-modal" role="dialog" aria-label="收费项目医保映射">
        <header class="cln-modal-head">
          <h3>收费项目医保映射</h3>
          <button class="cln-btn tiny" type="button" @click="catalogs.mappingOpen = false">关闭</button>
        </header>
        <div class="cln-modal-body cln-form grid-2">
          <label class="cln-field span-2"><span>收费项目标识 *</span><input v-model="catalogs.mappingForm.itemId" type="text" placeholder="mi_xxx" /></label>
          <label class="cln-field"><span>地区编码 *</span><input v-model="catalogs.mappingForm.regionCode" type="text" /></label>
          <label class="cln-field"><span>政策版本 *</span><input v-model="catalogs.mappingForm.policyVersion" type="text" /></label>
          <label class="cln-field"><span>医保编码 *</span><input v-model="catalogs.mappingForm.insuranceCode" type="text" /></label>
          <label class="cln-field">
            <span>等级 *</span>
            <select v-model="catalogs.mappingForm.grade">
              <option v-for="item in INSURANCE_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
        </div>
        <footer class="cln-modal-foot">
          <button class="cln-btn small" type="button" @click="catalogs.mappingOpen = false">取消</button>
          <button class="cln-btn small primary" type="button" :disabled="catalogs.submitting" @click="submitMapping">保存映射</button>
        </footer>
      </div>
    </div>
  </section>
</template>
