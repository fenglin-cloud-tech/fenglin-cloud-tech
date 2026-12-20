<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import Pager from './Pager.vue'
import EmptyState from './EmptyState.vue'
import ModalDialog from './ModalDialog.vue'
import {
  DIFF_TYPE,
  FREIGHT_CALC_STATUS,
  FREIGHT_DIRECTION,
  FREIGHT_MODE,
  FREIGHT_RECON_STATUS,
  FREIGHT_RULE_STATUS,
  RESOLUTION,
  SURCHARGE_TYPE,
  TMS_PERMISSIONS
} from '../constants'
import { amount, dateText, percent, timeText, today, weight } from '../format'

const props = defineProps({
  sub: { type: String, default: 'calcs' },
  meta: { type: Object, required: true }
})

const { client, can, showToast, refreshOverview } = inject('tms')

const loading = ref(false)
const error = ref('')
const busy = ref(false)
const dialog = ref('')

const orders = ref([])
const ruleCatalog = ref([])
const calcFilters = reactive({ status: '', partyId: '', billFrom: '', billTo: '', page: 1, size: 20 })
const calcs = ref([])
const calcTotal = ref(0)
const calcDetail = ref(null)
const calcDetailLoading = ref(false)
const calcCreate = reactive({
  shipmentId: '', direction: 'CUSTOMER', billDate: today(),
  waitingMinutes: 0, loadingStops: 0, tempControlled: false
})
const calcPreview = ref(null)
const adjustForm = reactive({ adjustAmount: 0, reason: '' })
const voidForm = reactive({ reason: '' })

const ruleFilters = reactive({ direction: '', status: '', partyId: '' })
const rules = ref([])
const ruleDetail = ref(null)
const ruleDetailLoading = ref(false)

const reconFilters = reactive({ direction: '', status: '', page: 1, size: 20 })
const recons = ref([])
const reconTotal = ref(0)
const reconDetail = ref(null)
const reconDetailLoading = ref(false)
const reconCreate = reactive({
  direction: 'CARRIER', partyId: '', periodStart: today(), periodEnd: today(), linesText: ''
})
const resolveForm = reactive({ resolution: 'ACCEPT_PARTY', note: '' })
const activeLine = ref(null)
const reconConfirmForm = reactive({ confirmNote: '', postToFinance: true })

const parties = computed(() => [
  ...props.meta.customers.map(item => ({ ...item, kind: 'CUSTOMER' })),
  ...props.meta.carriers.map(item => ({ ...item, kind: 'CARRIER' }))
])

const reconParties = computed(() =>
  parties.value.filter(item => !reconCreate.direction || item.kind === reconCreate.direction))

const shipmentOptions = computed(() => {
  const map = new Map()
  orders.value.filter(order => order.shipmentId).forEach(order => {
    if (!map.has(order.shipmentId)) {
      map.set(order.shipmentId, {
        id: order.shipmentId,
        shipmentNo: order.shipmentNo,
        orderNo: order.orderNo,
        customerId: order.customerId,
        carrierId: order.carrierId,
        laneId: order.laneId,
        customerName: order.customerName,
        tempControlled: order.isTempControlled
      })
    }
  })
  return [...map.values()]
})

const openReconLines = computed(() => {
  const lines = reconDetail.value?.lines || []
  return lines.filter(line =>
    Math.abs(line.diffAmount) >= 0.01
    && (!line.resolution || line.resolution === 'OPEN' || line.resolution === 'HOLD'))
})

function partyName(partyId) {
  return parties.value.find(item => item.id === partyId)?.name || partyId || '—'
}

function laneText(laneId) {
  const lane = props.meta.lanes.find(item => item.id === laneId)
  return lane ? `${lane.originCity} → ${lane.destinationCity}` : '全线路'
}

function resetCalcFilters() {
  Object.assign(calcFilters, { status: '', partyId: '', billFrom: '', billTo: '', page: 1 })
  loadCalcs()
}

async function loadOrders() {
  try {
    const data = await client.value.orders.list({ page: 1, size: 100 })
    orders.value = data.items || []
  } catch {
    orders.value = []
  }
}

async function loadRuleCatalog() {
  try {
    ruleCatalog.value = await client.value.freight.rules.list({ status: 'PUBLISHED' })
  } catch {
    ruleCatalog.value = []
  }
}

function publishedPartyIds(direction) {
  return new Set(ruleCatalog.value
    .filter(rule => rule.direction === direction && rule.status === 'PUBLISHED')
    .map(rule => rule.partyId))
}

function pickDefaultShipment(direction) {
  const partyIds = publishedPartyIds(direction)
  return shipmentOptions.value.find(item =>
    partyIds.has(direction === 'CUSTOMER' ? item.customerId : item.carrierId))
    || shipmentOptions.value[0]
}

function selectDefaultCalcShipment() {
  const shipment = pickDefaultShipment(calcCreate.direction)
  calcCreate.shipmentId = shipment?.id || ''
  calcCreate.tempControlled = Boolean(shipment?.tempControlled)
}

async function loadCalcs() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.freight.calcs.list(calcFilters)
    calcs.value = data.items || []
    calcTotal.value = data.total || 0
  } catch (e) {
    error.value = e?.message || '计费单加载失败'
    calcs.value = []
    calcTotal.value = 0
  } finally {
    loading.value = false
  }
}

async function loadRules() {
  loading.value = true
  error.value = ''
  try {
    rules.value = await client.value.freight.rules.list(ruleFilters)
  } catch (e) {
    error.value = e?.message || '运价规则加载失败'
    rules.value = []
  } finally {
    loading.value = false
  }
}

async function loadRecons() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.freight.recons.list(reconFilters)
    recons.value = data.items || []
    reconTotal.value = data.total || 0
  } catch (e) {
    error.value = e?.message || '对账单加载失败'
    recons.value = []
    reconTotal.value = 0
  } finally {
    loading.value = false
  }
}

async function openCalcDetail(row) {
  calcDetail.value = null
  calcDetailLoading.value = true
  dialog.value = 'calc-detail'
  try {
    calcDetail.value = await client.value.freight.calcs.get(row.id)
  } catch (e) {
    showToast(e?.message || '计费单详情加载失败')
    dialog.value = ''
  } finally {
    calcDetailLoading.value = false
  }
}

async function refreshCalc(message) {
  showToast(message)
  await Promise.all([loadCalcs(), refreshOverview()])
  if (calcDetail.value?.calc?.id) {
    try {
      calcDetail.value = await client.value.freight.calcs.get(calcDetail.value.calc.id)
    } catch {
      // 保持当前详情
    }
  }
}

async function confirmCalc() {
  const calc = calcDetail.value?.calc
  if (!calc) {
    return
  }
  busy.value = true
  try {
    calcDetail.value = await client.value.freight.calcs.confirm(calc.id)
    await refreshCalc('计费单已确认，可参与对账')
  } catch (e) {
    showToast(e?.message || '确认失败')
  } finally {
    busy.value = false
  }
}

function openAdjust() {
  adjustForm.adjustAmount = 0
  adjustForm.reason = ''
  dialog.value = 'calc-adjust'
}

async function doAdjust() {
  const calc = calcDetail.value?.calc
  if (!calc || !adjustForm.reason.trim() || !adjustForm.adjustAmount) {
    showToast('请填写调整金额与原因')
    return
  }
  busy.value = true
  try {
    calcDetail.value = await client.value.freight.calcs.adjust(calc.id, {
      adjustAmount: Number(adjustForm.adjustAmount),
      reason: adjustForm.reason.trim()
    })
    dialog.value = 'calc-detail'
    await refreshCalc('计费单已调整')
  } catch (e) {
    showToast(e?.message || '调整失败')
  } finally {
    busy.value = false
  }
}

function openVoid() {
  voidForm.reason = ''
  dialog.value = 'calc-void'
}

async function doVoid() {
  const calc = calcDetail.value?.calc
  if (!calc || !voidForm.reason.trim()) {
    showToast('请填写作废原因')
    return
  }
  busy.value = true
  try {
    calcDetail.value = await client.value.freight.calcs.void(calc.id, voidForm.reason.trim())
    await refreshCalc('计费单已作废')
  } catch (e) {
    showToast(e?.message || '作废失败')
  } finally {
    busy.value = false
  }
}

function openCalcCreate() {
  calcCreate.direction = 'CUSTOMER'
  const shipment = pickDefaultShipment('CUSTOMER')
  calcCreate.shipmentId = shipment?.id || ''
  calcCreate.billDate = today()
  calcCreate.waitingMinutes = 0
  calcCreate.loadingStops = 0
  calcCreate.tempControlled = Boolean(shipment?.tempControlled)
  calcPreview.value = null
  dialog.value = 'calc-create'
}

async function doCalculate(dryRun) {
  if (!calcCreate.shipmentId) {
    showToast('请选择需要计费的 SCM 运单')
    return
  }
  busy.value = true
  try {
    const result = await client.value.freight.calculate({
      shipmentId: calcCreate.shipmentId,
      direction: calcCreate.direction,
      billDate: calcCreate.billDate,
      waitingMinutes: Number(calcCreate.waitingMinutes || 0),
      loadingStops: Number(calcCreate.loadingStops || 0),
      tempControlled: calcCreate.tempControlled,
      dryRun
    })
    calcPreview.value = result
    if (!dryRun) {
      dialog.value = ''
      await Promise.all([loadCalcs(), refreshOverview()])
      showToast(`计费单 ${result.calc.calcNo} 已生成`)
      await openCalcDetail(result.calc)
    }
  } catch (e) {
    showToast(e?.message || '运费计算失败，请确认运价规则已发布')
  } finally {
    busy.value = false
  }
}

async function openRuleDetail(row) {
  ruleDetail.value = null
  ruleDetailLoading.value = true
  dialog.value = 'rule-detail'
  try {
    ruleDetail.value = await client.value.freight.rules.get(row.id)
  } catch (e) {
    showToast(e?.message || '规则详情加载失败')
    dialog.value = ''
  } finally {
    ruleDetailLoading.value = false
  }
}

async function publishRule() {
  const rule = ruleDetail.value?.rule
  if (!rule) {
    return
  }
  busy.value = true
  try {
    ruleDetail.value = await client.value.freight.rules.publish(rule.id)
    await loadRules()
    showToast(`规则 ${rule.ruleCode} 已发布`)
  } catch (e) {
    showToast(e?.message || '发布失败')
  } finally {
    busy.value = false
  }
}

function openReconCreate() {
  reconCreate.direction = 'CARRIER'
  reconCreate.partyId = props.meta.carriers[0]?.id || ''
  reconCreate.periodStart = today()
  reconCreate.periodEnd = today()
  reconCreate.linesText = ''
  dialog.value = 'recon-create'
}

function parseReconLines(text) {
  return String(text || '')
    .split(/\n+/)
    .map(row => row.trim())
    .filter(Boolean)
    .map(row => {
      const parts = row.split(/[,，\s]+/).filter(Boolean)
      const amountValue = Number(parts[parts.length - 1])
      return {
        shipmentNo: parts[0],
        externalWaybillNo: parts[0],
        partyAmount: Number.isFinite(amountValue) ? amountValue : 0
      }
    })
    .filter(item => item.shipmentNo)
}

async function doCreateRecon() {
  if (!reconCreate.partyId || !reconCreate.periodStart || !reconCreate.periodEnd) {
    showToast('请选择对账对象与账期')
    return
  }
  busy.value = true
  try {
    const created = await client.value.freight.recons.create({
      direction: reconCreate.direction,
      partyId: reconCreate.partyId,
      periodStart: reconCreate.periodStart,
      periodEnd: reconCreate.periodEnd,
      partyLines: parseReconLines(reconCreate.linesText)
    })
    dialog.value = ''
    await Promise.all([loadRecons(), refreshOverview()])
    showToast(`对账单 ${created.recon.reconNo} 已生成`)
    await openReconDetail(created.recon)
  } catch (e) {
    showToast(e?.message || '创建对账单失败')
  } finally {
    busy.value = false
  }
}

async function openReconDetail(row) {
  reconDetail.value = null
  reconDetailLoading.value = true
  dialog.value = 'recon-detail'
  try {
    reconDetail.value = await client.value.freight.recons.get(row.id)
  } catch (e) {
    showToast(e?.message || '对账单详情加载失败')
    dialog.value = ''
  } finally {
    reconDetailLoading.value = false
  }
}

function openResolve(line) {
  activeLine.value = line
  resolveForm.resolution = 'ACCEPT_PARTY'
  resolveForm.note = ''
  dialog.value = 'recon-resolve'
}

async function doResolve() {
  const recon = reconDetail.value?.recon
  if (!recon || !activeLine.value) {
    return
  }
  if (!resolveForm.note.trim()) {
    showToast('请填写差异处理说明')
    return
  }
  busy.value = true
  try {
    reconDetail.value = await client.value.freight.recons.resolve(recon.id, activeLine.value.id, {
      resolution: resolveForm.resolution,
      note: resolveForm.note.trim()
    })
    dialog.value = 'recon-detail'
    await Promise.all([loadRecons(), refreshOverview()])
    showToast('差异已处理')
  } catch (e) {
    showToast(e?.message || '差异处理失败')
  } finally {
    busy.value = false
  }
}

function openReconConfirm() {
  reconConfirmForm.confirmNote = ''
  reconConfirmForm.postToFinance = true
  dialog.value = 'recon-confirm'
}

async function doConfirmRecon() {
  const recon = reconDetail.value?.recon
  if (!recon) {
    return
  }
  if (!reconConfirmForm.confirmNote.trim()) {
    showToast('请填写确认说明')
    return
  }
  busy.value = true
  try {
    reconDetail.value = await client.value.freight.recons.confirm(recon.id, {
      confirmNote: reconConfirmForm.confirmNote.trim(),
      postToFinance: reconConfirmForm.postToFinance
    })
    dialog.value = 'recon-detail'
    await Promise.all([loadRecons(), refreshOverview()])
    showToast('对账单已确认并抛转财务')
  } catch (e) {
    showToast(e?.message || '对账确认失败')
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadOrders(), loadRuleCatalog()])
  if (props.sub === 'rules') {
    await loadRules()
  } else if (props.sub === 'recons') {
    await loadRecons()
  } else {
    await loadCalcs()
  }
})
</script>

<template>
  <section class="tms-module">
    <template v-if="sub === 'calcs'">
      <div class="tms-toolbar">
        <div class="tms-filter">
          <select v-model="calcFilters.status" class="tms-select" @change="loadCalcs">
            <option value="">全部状态</option>
            <option v-for="(item, key) in FREIGHT_CALC_STATUS" :key="key" :value="key">{{ item.label }}</option>
          </select>
          <select v-model="calcFilters.partyId" class="tms-select wide" @change="loadCalcs">
            <option value="">全部计费对象</option>
            <option v-for="party in parties" :key="party.id" :value="party.id">
              {{ party.name }}（{{ party.kind === 'CUSTOMER' ? '客户' : '承运商' }}）
            </option>
          </select>
          <input v-model="calcFilters.billFrom" type="date" class="tms-input" @change="loadCalcs" />
          <span class="tms-filter-note">至</span>
          <input v-model="calcFilters.billTo" type="date" class="tms-input" @change="loadCalcs" />
          <button class="tms-btn small" type="button" @click="resetCalcFilters">重置</button>
        </div>
        <div class="tms-toolbar-right">
          <button
            v-if="can(TMS_PERMISSIONS.FREIGHT_CALC)"
            class="tms-btn primary"
            type="button"
            @click="openCalcCreate"
          >+ 新建计费</button>
        </div>
      </div>

      <div class="tms-card">
        <div v-if="error" class="tms-inline-error">{{ error }}</div>
        <div class="tms-table-wrap">
          <table class="tms-table">
            <thead>
              <tr>
                <th>计费单 / 方向</th>
                <th>计费对象</th>
                <th>SCM 运单</th>
                <th>账期</th>
                <th class="num">计费重量</th>
                <th class="num">未税 / 税额</th>
                <th class="num">含税合计</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading"><td colspan="9"><div class="tms-loading">计费单加载中…</div></td></tr>
              <tr v-else-if="!calcs.length"><td colspan="9"><EmptyState title="暂无计费单" desc="运单签收后可按运价规则计算运费。" icon="费" /></td></tr>
              <tr v-for="calc in calcs" v-else :key="calc.id" class="clickable" @click="openCalcDetail(calc)">
                <td>
                  <strong class="tms-cell-no">{{ calc.calcNo }}</strong>
                  <span class="tms-cell-sub">{{ FREIGHT_DIRECTION[calc.direction]?.label || calc.direction }}</span>
                </td>
                <td>{{ calc.partyName || partyName(calc.partyId) }}</td>
                <td>
                  <strong class="tms-cell-no">{{ calc.shipmentNo || '—' }}</strong>
                  <span class="tms-cell-sub">规则 {{ calc.ruleId }} · v{{ calc.ruleVersion }}</span>
                </td>
                <td>{{ dateText(calc.billDate) }}</td>
                <td class="num">{{ weight(calc.chargeableWeightKg) }}</td>
                <td class="num">
                  {{ amount(calc.untaxedAmount) }}
                  <span class="tms-cell-sub">税 {{ amount(calc.taxAmount) }}</span>
                </td>
                <td class="num"><strong class="tms-money">{{ amount(calc.totalAmount) }}</strong></td>
                <td><StatusBadge :value="calc.status" :dict="FREIGHT_CALC_STATUS" /></td>
                <td class="right">
                  <button class="tms-link-btn" type="button" @click.stop="openCalcDetail(calc)">详情</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :total="calcTotal"
          :page="calcFilters.page"
          :size="calcFilters.size"
          @change="page => { calcFilters.page = page; loadCalcs() }"
        />
      </div>
    </template>

    <template v-else-if="sub === 'rules'">
      <div class="tms-toolbar">
        <div class="tms-filter">
          <select v-model="ruleFilters.direction" class="tms-select" @change="loadRules">
            <option value="">全部方向</option>
            <option v-for="(item, key) in FREIGHT_DIRECTION" :key="key" :value="key">{{ item.label }}</option>
          </select>
          <select v-model="ruleFilters.status" class="tms-select" @change="loadRules">
            <option value="">全部状态</option>
            <option v-for="(item, key) in FREIGHT_RULE_STATUS" :key="key" :value="key">{{ item.label }}</option>
          </select>
          <select v-model="ruleFilters.partyId" class="tms-select wide" @change="loadRules">
            <option value="">全部计费对象</option>
            <option v-for="party in parties" :key="party.id" :value="party.id">{{ party.name }}</option>
          </select>
        </div>
        <div class="tms-toolbar-right">
          <span class="tms-muted">规则发布后按优先级与生效期命中；草稿不参与计费</span>
        </div>
      </div>

      <div class="tms-card">
        <div v-if="error" class="tms-inline-error">{{ error }}</div>
        <div class="tms-table-wrap">
          <table class="tms-table">
            <thead>
              <tr>
                <th>规则 / 版本</th>
                <th>方向</th>
                <th>计费对象</th>
                <th>线路</th>
                <th>计费方式</th>
                <th class="num">税率 / 最低收费</th>
                <th>生效期</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading"><td colspan="9"><div class="tms-loading">运价规则加载中…</div></td></tr>
              <tr v-else-if="!rules.length"><td colspan="9"><EmptyState title="暂无运价规则" icon="价" /></td></tr>
              <tr v-for="rule in rules" v-else :key="rule.id" class="clickable" @click="openRuleDetail(rule)">
                <td>
                  <strong>{{ rule.ruleName }}</strong>
                  <span class="tms-cell-sub tms-cell-no">{{ rule.ruleCode }} · v{{ rule.ruleVersion }}</span>
                </td>
                <td>{{ FREIGHT_DIRECTION[rule.direction]?.label || rule.direction }}</td>
                <td>{{ rule.partyName || partyName(rule.partyId) }}</td>
                <td>{{ laneText(rule.laneId) }}</td>
                <td>{{ FREIGHT_MODE[rule.freightMode] || rule.freightMode }}</td>
                <td class="num">
                  {{ percent(rule.taxRate) }}
                  <span class="tms-cell-sub">最低 {{ amount(rule.minCharge) }}</span>
                </td>
                <td>
                  {{ dateText(rule.effectiveFrom) }}
                  <span class="tms-cell-sub">至 {{ dateText(rule.effectiveTo) }}</span>
                </td>
                <td><StatusBadge :value="rule.status" :dict="FREIGHT_RULE_STATUS" /></td>
                <td class="right">
                  <button class="tms-link-btn" type="button" @click.stop="openRuleDetail(rule)">详情</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>

    <template v-else>
      <div class="tms-toolbar">
        <div class="tms-filter">
          <select v-model="reconFilters.direction" class="tms-select" @change="loadRecons">
            <option value="">全部方向</option>
            <option v-for="(item, key) in FREIGHT_DIRECTION" :key="key" :value="key">{{ item.label }}</option>
          </select>
          <select v-model="reconFilters.status" class="tms-select" @change="loadRecons">
            <option value="">全部状态</option>
            <option v-for="(item, key) in FREIGHT_RECON_STATUS" :key="key" :value="key">{{ item.label }}</option>
          </select>
        </div>
        <div class="tms-toolbar-right">
          <button
            v-if="can(TMS_PERMISSIONS.FREIGHT_RECONCILE)"
            class="tms-btn primary"
            type="button"
            @click="openReconCreate"
          >+ 新建对账单</button>
        </div>
      </div>

      <div class="tms-card">
        <div v-if="error" class="tms-inline-error">{{ error }}</div>
        <div class="tms-table-wrap">
          <table class="tms-table">
            <thead>
              <tr>
                <th>对账单 / 方向</th>
                <th>对账对象</th>
                <th>账期</th>
                <th class="num">明细 / 匹配 / 差异</th>
                <th class="num">系统 / 对方</th>
                <th class="num">差异</th>
                <th>抛账</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading"><td colspan="9"><div class="tms-loading">对账单加载中…</div></td></tr>
              <tr v-else-if="!recons.length"><td colspan="9"><EmptyState title="暂无对账单" desc="选择账期与对账对象生成客户应收或承运商应付对账。" icon="账" /></td></tr>
              <tr v-for="recon in recons" v-else :key="recon.id" class="clickable" @click="openReconDetail(recon)">
                <td>
                  <strong class="tms-cell-no">{{ recon.reconNo }}</strong>
                  <span class="tms-cell-sub">{{ FREIGHT_DIRECTION[recon.direction]?.label || recon.direction }}</span>
                </td>
                <td>{{ recon.partyName || partyName(recon.partyId) }}</td>
                <td>
                  {{ dateText(recon.periodStart) }}
                  <span class="tms-cell-sub">至 {{ dateText(recon.periodEnd) }}</span>
                </td>
                <td class="num">{{ recon.lineCount }} / {{ recon.matchedCount }} / {{ recon.diffCount }}</td>
                <td class="num">
                  {{ amount(recon.ourAmount) }}
                  <span class="tms-cell-sub">对方 {{ amount(recon.partyAmount) }}</span>
                </td>
                <td class="num" :class="{ 'tms-danger-text': Math.abs(recon.varianceAmount) >= 0.01 }">
                  {{ amount(recon.varianceAmount) }}
                  <span class="tms-cell-sub">{{ percent(recon.varianceRate, 2) }}</span>
                </td>
                <td>{{ recon.postStatus }}</td>
                <td><StatusBadge :value="recon.status" :dict="FREIGHT_RECON_STATUS" /></td>
                <td class="right">
                  <button class="tms-link-btn" type="button" @click.stop="openReconDetail(recon)">详情</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :total="reconTotal"
          :page="reconFilters.page"
          :size="reconFilters.size"
          @change="page => { reconFilters.page = page; loadRecons() }"
        />
      </div>
    </template>

    <ModalDialog
      v-if="dialog === 'calc-detail'"
      :title="calcDetail?.calc ? `计费单 ${calcDetail.calc.calcNo}` : '计费单详情'"
      subtitle="金额 4 位小数、单价 6 位小数，按行拆解可审计"
      width="960px"
      @close="dialog = ''"
    >
      <div v-if="calcDetailLoading" class="tms-loading">计费单详情加载中…</div>
      <template v-else-if="calcDetail">
        <div class="tms-detail-head">
          <div>
            <div class="tms-detail-title">
              <h3>{{ calcDetail.calc.partyName || partyName(calcDetail.calc.partyId) }}</h3>
              <StatusBadge :value="calcDetail.calc.status" :dict="FREIGHT_CALC_STATUS" />
              <span class="tms-tag">{{ FREIGHT_DIRECTION[calcDetail.calc.direction]?.label }}</span>
            </div>
            <p class="tms-muted">
              {{ calcDetail.calc.shipmentNo || '—' }} · 账期 {{ dateText(calcDetail.calc.billDate) }} ·
              规则 {{ calcDetail.calc.ruleId }} v{{ calcDetail.calc.ruleVersion }} ·
              计费来源 {{ calcDetail.calc.calcSource }}
            </p>
          </div>
          <div class="tms-detail-actions">
            <button
              v-if="calcDetail.calc.status === 'DRAFT' && can(TMS_PERMISSIONS.FREIGHT_CALC)"
              class="tms-btn small primary"
              type="button"
              :disabled="busy"
              @click="confirmCalc"
            >确认计费</button>
            <button
              v-if="calcDetail.calc.status !== 'VOID' && can(TMS_PERMISSIONS.FREIGHT_CALC)"
              class="tms-btn small"
              type="button"
              :disabled="busy"
              @click="openAdjust"
            >金额调整</button>
            <button
              v-if="calcDetail.calc.status !== 'VOID' && can(TMS_PERMISSIONS.FREIGHT_CALC)"
              class="tms-btn small danger"
              type="button"
              :disabled="busy"
              @click="openVoid"
            >作废</button>
          </div>
        </div>

        <div class="tms-detail-grid">
          <div class="tms-info-card"><span>基础运费</span><strong>{{ amount(calcDetail.calc.baseAmount) }}</strong></div>
          <div class="tms-info-card"><span>最低收费补差</span><strong>{{ amount(calcDetail.calc.minChargeAdjust) }}</strong></div>
          <div class="tms-info-card"><span>附加费</span><strong>{{ amount(calcDetail.calc.surchargeAmount) }}</strong></div>
          <div class="tms-info-card"><span>未税金额</span><strong>{{ amount(calcDetail.calc.untaxedAmount) }}</strong></div>
          <div class="tms-info-card"><span>税额（{{ percent(calcDetail.calc.taxRate) }}）</span><strong>{{ amount(calcDetail.calc.taxAmount) }}</strong></div>
          <div class="tms-info-card accent"><span>含税合计</span><strong>{{ amount(calcDetail.calc.totalAmount) }}</strong></div>
        </div>

        <div class="tms-detail-grid cols-4" style="margin-top: 12px;">
          <div class="tms-info-card"><span>实际重量</span><strong>{{ weight(calcDetail.calc.actualWeightKg) }}</strong></div>
          <div class="tms-info-card"><span>体积</span><strong>{{ calcDetail.calc.volumeM3 }} m³</strong></div>
          <div class="tms-info-card"><span>计费重量</span><strong>{{ weight(calcDetail.calc.chargeableWeightKg) }}</strong></div>
          <div class="tms-info-card"><span>里程</span><strong>{{ calcDetail.calc.distanceKm || 0 }} km</strong></div>
        </div>

        <section class="tms-sub-card" style="margin-top: 14px;">
          <header>
            <h4>金额拆解</h4>
            <span>行合计 {{ amount(calcDetail.linesSum) }} · {{ calcDetail.balanced ? '平衡' : '不平衡' }}</span>
          </header>
          <div class="tms-table-wrap">
            <table class="tms-table compact">
              <thead>
                <tr><th>序</th><th>类型</th><th>说明</th><th class="num">数量</th><th class="num">单价/费率</th><th class="num">金额</th><th>公式</th></tr>
              </thead>
              <tbody>
                <tr v-for="line in calcDetail.lines" :key="line.seq">
                  <td>{{ line.seq }}</td>
                  <td>{{ line.lineType }}</td>
                  <td>{{ line.description }}</td>
                  <td class="num">{{ line.quantity ?? '—' }} {{ line.unit || '' }}</td>
                  <td class="num">{{ line.unitPrice ?? line.rate ?? '—' }}</td>
                  <td class="num">{{ amount(line.amount) }}</td>
                  <td class="tms-cell-no">{{ line.formula }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <p v-if="calcDetail.calc.voidReason" class="tms-alert-line">作废原因：{{ calcDetail.calc.voidReason }}</p>
      </template>
      <template #footer>
        <button class="tms-btn" type="button" @click="dialog = ''">关闭</button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'calc-create'"
      title="新建计费"
      subtitle="试算不落库；生成计费单后进入待确认状态"
      width="820px"
      :busy="busy"
      @close="dialog = ''"
    >
      <div class="tms-form-grid cols-3">
        <label class="tms-field span-2">
          <span>SCM 运单</span>
          <select v-model="calcCreate.shipmentId" class="tms-select">
            <option v-for="item in shipmentOptions" :key="item.id" :value="item.id">
              {{ item.shipmentNo }} · {{ item.customerName }} · {{ item.orderNo }}
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>计费方向</span>
          <select v-model="calcCreate.direction" class="tms-select" @change="selectDefaultCalcShipment">
            <option value="CUSTOMER">客户应收</option>
            <option value="CARRIER">承运商应付</option>
          </select>
        </label>
        <label class="tms-field"><span>账期</span><input v-model="calcCreate.billDate" type="date" class="tms-input" /></label>
        <label class="tms-field"><span>等待分钟</span><input v-model.number="calcCreate.waitingMinutes" type="number" class="tms-input" /></label>
        <label class="tms-field"><span>装卸停靠数</span><input v-model.number="calcCreate.loadingStops" type="number" class="tms-input" /></label>
        <label class="tms-field checkbox-field">
          <span>温控</span>
          <label class="tms-check"><input v-model="calcCreate.tempControlled" type="checkbox" />按温控运单计附加费</label>
        </label>
      </div>

      <div v-if="calcPreview" class="tms-quote-card">
        <div class="tms-quote-head">
          <strong>{{ calcPreview.calc.calcNo || '试算结果（未落库）' }}</strong>
          <span>{{ calcPreview.balanced ? '分项平衡' : '分项不平衡' }}</span>
        </div>
        <div class="tms-detail-grid cols-4">
          <div class="tms-info-card"><span>基础运费</span><strong>{{ amount(calcPreview.calc.baseAmount) }}</strong></div>
          <div class="tms-info-card"><span>附加费</span><strong>{{ amount(calcPreview.calc.surchargeAmount) }}</strong></div>
          <div class="tms-info-card"><span>税额</span><strong>{{ amount(calcPreview.calc.taxAmount) }}</strong></div>
          <div class="tms-info-card accent"><span>含税合计</span><strong>{{ amount(calcPreview.calc.totalAmount) }}</strong></div>
        </div>
        <div class="tms-table-wrap" style="margin-top: 10px;">
          <table class="tms-table compact">
            <thead><tr><th>类型</th><th>说明</th><th class="num">金额</th><th>公式</th></tr></thead>
            <tbody>
              <tr v-for="line in calcPreview.lines" :key="line.seq">
                <td>{{ line.lineType }}</td>
                <td>{{ line.description }}</td>
                <td class="num">{{ amount(line.amount) }}</td>
                <td class="tms-cell-no">{{ line.formula }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="doCalculate(true)">试算</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doCalculate(false)">生成计费单</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'calc-adjust'" title="计费金额调整" width="520px" :busy="busy" @close="dialog = 'calc-detail'">
      <label class="tms-field">
        <span>调整金额（正数增加，负数扣减）</span>
        <input v-model.number="adjustForm.adjustAmount" type="number" step="0.01" class="tms-input" />
      </label>
      <label class="tms-field" style="margin-top: 12px;">
        <span>调整原因</span>
        <textarea v-model.trim="adjustForm.reason" class="tms-input" rows="3"></textarea>
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'calc-detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doAdjust">保存调整</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'calc-void'" title="作废计费单" width="500px" :busy="busy" @close="dialog = 'calc-detail'">
      <label class="tms-field">
        <span>作废原因</span>
        <textarea v-model.trim="voidForm.reason" class="tms-input" rows="3"></textarea>
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'calc-detail'">返回</button>
        <button class="tms-btn danger" type="button" :disabled="busy || !voidForm.reason.trim()" @click="doVoid">确认作废</button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'rule-detail'"
      :title="ruleDetail?.rule ? ruleDetail.rule.ruleName : '运价规则详情'"
      subtitle="阶梯运价、附加费与税率均按版本留痕"
      width="900px"
      @close="dialog = ''"
    >
      <div v-if="ruleDetailLoading" class="tms-loading">规则详情加载中…</div>
      <template v-else-if="ruleDetail">
        <div class="tms-detail-head">
          <div>
            <div class="tms-detail-title">
              <h3>{{ ruleDetail.rule.ruleCode }} · v{{ ruleDetail.rule.ruleVersion }}</h3>
              <StatusBadge :value="ruleDetail.rule.status" :dict="FREIGHT_RULE_STATUS" />
            </div>
            <p class="tms-muted">
              {{ FREIGHT_DIRECTION[ruleDetail.rule.direction]?.label }} ·
              {{ ruleDetail.rule.partyName }} · {{ laneText(ruleDetail.rule.laneId) }} ·
              {{ FREIGHT_MODE[ruleDetail.rule.freightMode] }}
            </p>
          </div>
          <div class="tms-detail-actions">
            <button
              v-if="ruleDetail.rule.status === 'DRAFT' && can(TMS_PERMISSIONS.FREIGHT_RULE_WRITE)"
              class="tms-btn small primary"
              type="button"
              :disabled="busy"
              @click="publishRule"
            >发布规则</button>
          </div>
        </div>

        <div class="tms-detail-grid">
          <div class="tms-info-card"><span>体积重系数</span><strong>{{ ruleDetail.rule.volumeWeightRatio }}</strong></div>
          <div class="tms-info-card"><span>最低收费</span><strong>{{ amount(ruleDetail.rule.minCharge) }}</strong></div>
          <div class="tms-info-card"><span>税率</span><strong>{{ percent(ruleDetail.rule.taxRate) }}</strong></div>
          <div class="tms-info-card"><span>生效期</span><strong>{{ dateText(ruleDetail.rule.effectiveFrom) }} ~ {{ dateText(ruleDetail.rule.effectiveTo) }}</strong></div>
          <div class="tms-info-card"><span>优先级</span><strong>{{ ruleDetail.rule.priority }}</strong></div>
          <div class="tms-info-card"><span>发布</span><strong>{{ timeText(ruleDetail.rule.publishedAt) }}</strong></div>
        </div>

        <section class="tms-sub-card" style="margin-top: 14px;">
          <header><h4>阶梯运价</h4><span>{{ ruleDetail.rates.length }} 档</span></header>
          <div class="tms-table-wrap">
            <table class="tms-table compact">
              <thead><tr><th>序</th><th class="num">下界</th><th class="num">上界</th><th class="num">单价</th><th class="num">起步价</th><th>计费单位</th></tr></thead>
              <tbody>
                <tr v-for="rate in ruleDetail.rates" :key="rate.id || rate.seq">
                  <td>{{ rate.seq }}</td>
                  <td class="num">{{ rate.lowerBound }}</td>
                  <td class="num">{{ rate.upperBound ?? '∞' }}</td>
                  <td class="num">{{ rate.unitPrice }}</td>
                  <td class="num">{{ amount(rate.baseCharge) }}</td>
                  <td>{{ rate.rateUnit }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <section class="tms-sub-card" style="margin-top: 14px;">
          <header><h4>附加费</h4><span>{{ ruleDetail.surcharges.length }} 项</span></header>
          <div class="tms-table-wrap">
            <table class="tms-table compact">
              <thead><tr><th>序</th><th>类型</th><th>计算方式</th><th class="num">费率</th><th class="num">免费额度</th><th>可计税</th></tr></thead>
              <tbody>
                <tr v-for="item in ruleDetail.surcharges" :key="item.id || item.seq">
                  <td>{{ item.seq }}</td>
                  <td>{{ SURCHARGE_TYPE[item.surchargeType] || item.surchargeType }}</td>
                  <td>{{ item.calcMethod }}</td>
                  <td class="num">{{ item.rate }}</td>
                  <td class="num">{{ item.freeMinutes ?? item.freeStops ?? '—' }}</td>
                  <td>{{ item.isTaxable ? '是' : '否' }}</td>
                </tr>
                <tr v-if="!ruleDetail.surcharges.length"><td colspan="6" class="tms-muted">无附加费</td></tr>
              </tbody>
            </table>
          </div>
        </section>
      </template>
      <template #footer>
        <button class="tms-btn" type="button" @click="dialog = ''">关闭</button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'recon-create'"
      title="新建对账单"
      subtitle="按账期归集计费单，导入对方账单后自动匹配差异"
      width="720px"
      :busy="busy"
      @close="dialog = ''"
    >
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>对账方向</span>
          <select v-model="reconCreate.direction" class="tms-select" @change="reconCreate.partyId = reconParties[0]?.id || ''">
            <option value="CUSTOMER">客户应收</option>
            <option value="CARRIER">承运商应付</option>
          </select>
        </label>
        <label class="tms-field">
          <span>对账对象</span>
          <select v-model="reconCreate.partyId" class="tms-select">
            <option value="">请选择</option>
            <option v-for="party in reconParties" :key="party.id" :value="party.id">{{ party.name }}</option>
          </select>
        </label>
        <label class="tms-field"><span>账期开始</span><input v-model="reconCreate.periodStart" type="date" class="tms-input" /></label>
        <label class="tms-field"><span>账期结束</span><input v-model="reconCreate.periodEnd" type="date" class="tms-input" /></label>
      </div>
      <label class="tms-field" style="margin-top: 12px;">
        <span>对方账单明细（每行：运单号,金额；留空则仅归集系统计费单）</span>
        <textarea v-model="reconCreate.linesText" class="tms-input" rows="5" placeholder="SHP20261219004,850&#10;SHP20261212012,420"></textarea>
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doCreateRecon">生成对账单</button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'recon-detail'"
      :title="reconDetail?.recon ? `对账单 ${reconDetail.recon.reconNo}` : '对账单详情'"
      subtitle="差异处理完成后确认抛账，输出应收/应付结算行"
      width="980px"
      @close="dialog = ''"
    >
      <div v-if="reconDetailLoading" class="tms-loading">对账单详情加载中…</div>
      <template v-else-if="reconDetail">
        <div class="tms-detail-head">
          <div>
            <div class="tms-detail-title">
              <h3>{{ reconDetail.recon.partyName }}</h3>
              <StatusBadge :value="reconDetail.recon.status" :dict="FREIGHT_RECON_STATUS" />
              <span class="tms-tag">{{ FREIGHT_DIRECTION[reconDetail.recon.direction]?.label }}</span>
            </div>
            <p class="tms-muted">
              账期 {{ dateText(reconDetail.recon.periodStart) }} ~ {{ dateText(reconDetail.recon.periodEnd) }} ·
              差异待处理 {{ openReconLines.length }} 条 · 抛账 {{ reconDetail.recon.postStatus }}
            </p>
          </div>
          <div class="tms-detail-actions">
            <button
              v-if="reconDetail.recon.status !== 'CONFIRMED' && can(TMS_PERMISSIONS.FREIGHT_RECONCILE)"
              class="tms-btn small primary"
              type="button"
              :disabled="busy || openReconLines.length > 0"
              :title="openReconLines.length ? `仍有 ${openReconLines.length} 条差异未处理` : ''"
              @click="openReconConfirm"
            >确认对账并抛账</button>
          </div>
        </div>

        <div class="tms-detail-grid">
          <div class="tms-info-card"><span>系统金额</span><strong>{{ amount(reconDetail.recon.ourAmount) }}</strong></div>
          <div class="tms-info-card"><span>对方金额</span><strong>{{ amount(reconDetail.recon.partyAmount) }}</strong></div>
          <div class="tms-info-card" :class="{ danger: Math.abs(reconDetail.recon.varianceAmount) >= 0.01 }">
            <span>差异金额</span><strong>{{ amount(reconDetail.recon.varianceAmount) }}</strong>
          </div>
          <div class="tms-info-card"><span>差异率</span><strong>{{ percent(reconDetail.recon.varianceRate, 2) }}</strong></div>
          <div class="tms-info-card"><span>核销金额</span><strong>{{ amount(reconDetail.recon.writeOffAmount) }}</strong></div>
          <div class="tms-info-card"><span>财务引用</span><strong>{{ reconDetail.recon.arRef || reconDetail.recon.apRef || '—' }}</strong></div>
        </div>

        <section class="tms-sub-card" style="margin-top: 14px;">
          <header><h4>对账明细</h4><span>共 {{ reconDetail.lines.length }} 条，差异 {{ openReconLines.length }} 条待处理</span></header>
          <div class="tms-table-wrap">
            <table class="tms-table compact">
              <thead>
                <tr>
                  <th>运单</th><th>日期</th><th class="num">系统金额</th><th class="num">对方金额</th>
                  <th class="num">差异</th><th>差异类型</th><th>处理结果</th><th class="right">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="line in reconDetail.lines" :key="line.id">
                  <td>
                    <strong class="tms-cell-no">{{ line.shipmentNo || line.externalWaybillNo || '—' }}</strong>
                    <span class="tms-cell-sub">{{ line.externalWaybillNo }}</span>
                  </td>
                  <td>{{ dateText(line.shipDate) }}</td>
                  <td class="num">{{ amount(line.ourAmount) }}</td>
                  <td class="num">{{ amount(line.partyAmount) }}</td>
                  <td class="num" :class="{ 'tms-danger-text': Math.abs(line.diffAmount) >= 0.01 }">
                    {{ amount(line.diffAmount) }}
                  </td>
                  <td>{{ DIFF_TYPE[line.diffType] || line.diffType || '—' }}</td>
                  <td>
                    <StatusBadge
                      v-if="line.resolution"
                      :value="line.resolution"
                      :dict="RESOLUTION"
                    />
                    <span v-else class="tms-ok-text">已匹配</span>
                  </td>
                  <td class="right">
                    <button
                      v-if="Math.abs(line.diffAmount) >= 0.01 && (!line.resolution || line.resolution === 'OPEN' || line.resolution === 'HOLD') && can(TMS_PERMISSIONS.FREIGHT_RECONCILE)"
                      class="tms-link-btn"
                      type="button"
                      :disabled="busy"
                      @click="openResolve(line)"
                    >处理</button>
                    <span v-else-if="line.resolutionNote" class="tms-muted">{{ line.resolutionNote }}</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
        <p v-if="reconDetail.recon.confirmedAt" class="tms-hint">
          确认人 {{ reconDetail.recon.confirmedBy }} · {{ timeText(reconDetail.recon.confirmedAt) }} ·
          结算单 {{ reconDetail.recon.settlementId || '—' }}
        </p>
      </template>
      <template #footer>
        <button class="tms-btn" type="button" @click="dialog = ''">关闭</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'recon-resolve'" title="处理对账差异" width="560px" :busy="busy" @close="dialog = 'recon-detail'">
      <div class="tms-selection-bar" style="margin: 0 0 12px;">
        <div>
          <span>运单 {{ activeLine?.shipmentNo || '—' }}</span>
          <span>系统 {{ amount(activeLine?.ourAmount) }}</span>
          <span>对方 {{ amount(activeLine?.partyAmount) }}</span>
          <span>差异 {{ amount(activeLine?.diffAmount) }}</span>
        </div>
      </div>
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>处理方式</span>
          <select v-model="resolveForm.resolution" class="tms-select">
            <option value="ACCEPT_PARTY">接受对方金额</option>
            <option value="ADJUST_PARTY">按对方调整系统</option>
            <option value="WRITE_OFF">差异核销</option>
            <option value="REJECT">驳回对方</option>
            <option value="HOLD">挂起</option>
          </select>
        </label>
      </div>
      <label class="tms-field" style="margin-top: 12px;">
        <span>处理说明</span>
        <textarea v-model.trim="resolveForm.note" class="tms-input" rows="3"></textarea>
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'recon-detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy || !resolveForm.note.trim()" @click="doResolve">保存处理</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'recon-confirm'" title="确认对账并抛账" width="560px" :busy="busy" @close="dialog = 'recon-detail'">
      <label class="tms-field">
        <span>确认说明</span>
        <textarea v-model.trim="reconConfirmForm.confirmNote" class="tms-input" rows="3" placeholder="对账结论、差异核销依据等"></textarea>
      </label>
      <label class="tms-field checkbox-field" style="margin-top: 12px;">
        <span>抛转财务</span>
        <label class="tms-check"><input v-model="reconConfirmForm.postToFinance" type="checkbox" />生成应收/应付结算行</label>
      </label>
      <p class="tms-hint">
        {{ reconDetail?.recon?.direction === 'CUSTOMER' ? '确认后生成应收引用 AR。' : '确认后生成应付引用 AP。' }}
      </p>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'recon-detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy || !reconConfirmForm.confirmNote.trim()" @click="doConfirmRecon">确认并抛账</button>
      </template>
    </ModalDialog>
  </section>
</template>
