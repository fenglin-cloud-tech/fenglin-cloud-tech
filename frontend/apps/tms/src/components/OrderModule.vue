<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import Pager from './Pager.vue'
import EmptyState from './EmptyState.vue'
import ModalDialog from './ModalDialog.vue'
import {
  FREIGHT_MODE,
  ORDER_SOURCE_FILTERS,
  ORDER_STATUS,
  ORDER_STATUS_ORDER,
  SOURCE_TYPE,
  TMS_PERMISSIONS
} from '../constants'
import { orderActionStates } from '../permissions'
import { amount, quantity, round4, timeText, toUtcIso, today, volume, weight } from '../format'

const props = defineProps({
  sub: { type: String, default: 'orders' },
  meta: { type: Object, required: true }
})

const { client, can, showToast, refreshOverview, go } = inject('tms')

const injectedMeta = props.meta

const filters = reactive({
  keyword: '',
  status: '',
  siteId: '',
  customerId: '',
  sourceType: '',
  page: 1,
  size: 20
})
const rows = ref([])
const total = ref(0)
const statusCounts = ref({})
const loading = ref(false)
const error = ref('')

const detail = ref(null)
const detailLoading = ref(false)
const busy = ref(false)
const quote = ref(null)
const quoteLoading = ref(false)

const dialog = ref('')
const createForm = reactive(blankOrder())
const confirmForm = reactive({ carrierId: '', laneId: '', planDate: today(), expectedArrival: today() })
const cancelForm = reactive({ reason: '' })
const splitForm = reactive({ lineIds: [], splitReason: '' })

function blankLine() {
  return {
    materialCode: '',
    materialName: '',
    unit: '箱',
    quantity: 1,
    unitWeight: 0,
    unitVolume: 0,
    packageCount: 1,
    tempRequired: false,
    goodsNote: ''
  }
}

function blankOrder() {
  return {
    sourceType: 'MANUAL',
    sourceRef: '',
    siteId: '',
    customerId: '',
    contractId: '',
    customerContactName: '',
    customerContactPhone: '',
    origin: { siteId: '', address: '', city: '', lat: 0, lng: 0, contact: '', phone: '' },
    destination: { siteId: '', address: '', city: '', lat: 0, lng: 0, contact: '', phone: '' },
    requiredPickupAt: '',
    requiredDeliveryAt: '',
    isTempControlled: false,
    tempMinC: 0,
    tempMaxC: 8,
    freightMode: 'BY_WEIGHT',
    remark: '',
    lines: [blankLine()]
  }
}

const totalCount = computed(() =>
  Object.values(statusCounts.value).reduce((sum, count) => sum + Number(count || 0), 0))

const matchingLanes = computed(() => {
  const order = detail.value?.order
  return (injectedMeta.lanes || []).filter(lane =>
    (!order?.origin?.city || lane.originCity === order.origin.city)
    && (!order?.destination?.city || lane.destinationCity === order.destination.city))
})

const carrierOptions = computed(() => {
  const carrierIds = new Set(matchingLanes.value.map(lane => lane.carrierId))
  if (detail.value?.order?.carrierId) {
    carrierIds.add(detail.value.order.carrierId)
  }
  return (injectedMeta.carriers || []).filter(carrier =>
    carrier.status === 'ACTIVE' && carrierIds.has(carrier.id))
})

const carrierLanes = computed(() =>
  matchingLanes.value.filter(lane => lane.carrierId === confirmForm.carrierId))

function siteName(id) {
  return injectedMeta.sites.find(item => item.id === id)?.name || id || '—'
}

function customerName(order) {
  return order.customerName
    || injectedMeta.customers.find(item => item.id === order.customerId)?.name
    || order.customerId
}

function laneText(order) {
  const lane = injectedMeta.lanes.find(item => item.id === order.laneId)
  if (lane) {
    return `${lane.originCity} → ${lane.destinationCity}`
  }
  return `${order.origin?.city || '—'} → ${order.destination?.city || '—'}`
}

const actionStates = computed(() => orderActionStates(detail.value?.order, { can }))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.orders.list(filters)
    rows.value = data.items || []
    total.value = data.total || 0
    statusCounts.value = data.statusCounts || {}
  } catch (e) {
    error.value = e?.message || '订单加载失败'
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function setStatus(status) {
  filters.status = filters.status === status ? '' : status
  filters.page = 1
  load()
}

function search() {
  filters.page = 1
  load()
}

function reset() {
  Object.assign(filters, {
    keyword: '', status: '', siteId: '', customerId: '', sourceType: '', page: 1
  })
  load()
}

function changePage(page) {
  filters.page = page
  load()
}

async function openDetail(row) {
  detail.value = null
  quote.value = null
  dialog.value = 'detail'
  detailLoading.value = true
  try {
    detail.value = await client.value.orders.get(row.id)
  } catch (e) {
    showToast(e?.message || '订单详情加载失败')
    dialog.value = ''
  } finally {
    detailLoading.value = false
  }
}

async function refreshAfterAction(message) {
  showToast(message)
  await Promise.all([load(), refreshOverview()])
  if (detail.value?.order?.id) {
    try {
      detail.value = await client.value.orders.get(detail.value.order.id)
    } catch {
      // 保持当前详情
    }
  }
}

async function submitOrder() {
  const order = detail.value?.order
  if (!order) {
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.orders.submit(order.id, order.version)
    await refreshAfterAction(`订单 ${order.orderNo} 已提交，等待确认`)
  } catch (e) {
    showToast(e?.message || '提交失败')
  } finally {
    busy.value = false
  }
}

function openConfirm() {
  const order = detail.value?.order
  if (!order) {
    return
  }
  const preferredLane = injectedMeta.lanes.find(lane => lane.id === order.laneId)
    || matchingLanes.value[0]
  const carrier = injectedMeta.carriers.find(item => item.id === order.carrierId)
    || injectedMeta.carriers.find(item => item.id === preferredLane?.carrierId)
    || carrierOptions.value[0]
  confirmForm.carrierId = carrier?.id || ''
  const lanes = matchingLanes.value.filter(lane => lane.carrierId === confirmForm.carrierId)
  confirmForm.laneId = preferredLane?.id || lanes[0]?.id || ''
  confirmForm.planDate = today()
  confirmForm.expectedArrival = today()
  dialog.value = 'confirm'
}

function changeConfirmCarrier() {
  confirmForm.laneId = carrierLanes.value[0]?.id || ''
}

async function doConfirm() {
  const order = detail.value?.order
  if (!order) {
    return
  }
  if (!confirmForm.carrierId || !confirmForm.laneId || !confirmForm.planDate) {
    showToast('请选择承运商、线路与计划日期')
    return
  }
  busy.value = true
  try {
    let current = order
    if (current.status === 'DRAFT') {
      const submitted = await client.value.orders.submit(current.id, current.version)
      current = submitted.order
    }
    detail.value = await client.value.orders.confirm(current.id, {
      carrierId: confirmForm.carrierId,
      laneId: confirmForm.laneId,
      planDate: confirmForm.planDate,
      expectedArrival: confirmForm.expectedArrival || confirmForm.planDate,
      version: current.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('订单已确认，已关联 SCM-04 运输计划与运单')
  } catch (e) {
    showToast(e?.message || '确认失败')
  } finally {
    busy.value = false
  }
}

function openCancel() {
  cancelForm.reason = ''
  dialog.value = 'cancel'
}

async function doCancel() {
  const order = detail.value?.order
  if (!order || !cancelForm.reason.trim()) {
    showToast('请填写取消原因')
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.orders.cancel(order.id, {
      reason: cancelForm.reason.trim(),
      cancelPlan: true,
      version: order.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('订单已取消，关联计划已同步取消')
  } catch (e) {
    showToast(e?.message || '取消失败')
  } finally {
    busy.value = false
  }
}

function openSplit() {
  splitForm.lineIds = []
  splitForm.splitReason = ''
  dialog.value = 'split'
}

function toggleSplitLine(id) {
  const index = splitForm.lineIds.indexOf(id)
  if (index >= 0) {
    splitForm.lineIds.splice(index, 1)
  } else {
    splitForm.lineIds.push(id)
  }
}

async function doSplit() {
  const order = detail.value?.order
  if (!order) {
    return
  }
  if (!splitForm.lineIds.length || !splitForm.splitReason.trim()) {
    showToast('请选择拆出明细并填写拆单原因')
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.orders.split(order.id, {
      lineIds: splitForm.lineIds,
      splitReason: splitForm.splitReason.trim(),
      version: order.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('拆单完成，已生成子订单草稿')
  } catch (e) {
    showToast(e?.message || '拆单失败')
  } finally {
    busy.value = false
  }
}

async function resync() {
  const order = detail.value?.order
  if (!order) {
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.orders.resync(order.id)
    await refreshAfterAction('已从 SCM-04 运单同步最新状态')
  } catch (e) {
    showToast(e?.message || '同步失败')
  } finally {
    busy.value = false
  }
}

async function calculateQuote() {
  const order = detail.value?.order
  if (!order) {
    return
  }
  quoteLoading.value = true
  try {
    quote.value = await client.value.freight.calculate({
      orderId: order.id,
      direction: 'CUSTOMER',
      dryRun: true,
      billDate: today()
    })
  } catch (e) {
    showToast(e?.message || '报价试算失败，请确认客户运价规则已发布')
  } finally {
    quoteLoading.value = false
  }
}

function openCreate() {
  const firstSite = injectedMeta.sites[0]
  const secondSite = injectedMeta.sites[1] || firstSite
  const customer = injectedMeta.customers[0]
  Object.assign(createForm, blankOrder())
  createForm.siteId = firstSite?.id || ''
  createForm.customerId = customer?.id || ''
  createForm.customerContactName = customer?.contactName || ''
  createForm.customerContactPhone = customer?.contactPhone || ''
  if (firstSite) {
    applySite(createForm.origin, firstSite.id)
    createForm.origin.contact = customer?.contactName || ''
    createForm.origin.phone = customer?.contactPhone || ''
  }
  if (secondSite) {
    applySite(createForm.destination, secondSite.id)
  }
  createForm.requiredPickupAt = `${today()}T08:00`
  createForm.requiredDeliveryAt = `${today()}T16:00`
  createForm.lines = [blankLine()]
  dialog.value = 'create'
}

function applySite(address, siteId) {
  const site = injectedMeta.sites.find(item => item.id === siteId)
  if (!site) {
    return
  }
  Object.assign(address, {
    siteId: site.id,
    address: site.address,
    city: site.city,
    lat: site.lat,
    lng: site.lng
  })
}

function applyCustomer(customerId) {
  const customer = injectedMeta.customers.find(item => item.id === customerId)
  createForm.customerContactName = customer?.contactName || ''
  createForm.customerContactPhone = customer?.contactPhone || ''
}

function addLine() {
  createForm.lines.push(blankLine())
}

function removeLine(index) {
  if (createForm.lines.length <= 1) {
    return
  }
  createForm.lines.splice(index, 1)
}

const createTotals = computed(() => {
  const weightTotal = createForm.lines.reduce((sum, line) =>
    sum + Number(line.quantity || 0) * Number(line.unitWeight || 0), 0)
  const volumeTotal = createForm.lines.reduce((sum, line) =>
    sum + Number(line.quantity || 0) * Number(line.unitVolume || 0), 0)
  const packages = createForm.lines.reduce((sum, line) => sum + Number(line.packageCount || 0), 0)
  return { weightTotal: round4(weightTotal), volumeTotal: round4(volumeTotal), packages }
})

async function doCreate() {
  if (!createForm.siteId || !createForm.customerId) {
    showToast('请选择接单网点与客户')
    return
  }
  if (!createForm.origin.address || !createForm.destination.address) {
    showToast('请填写完整发收货地址')
    return
  }
  if (!createForm.requiredPickupAt || !createForm.requiredDeliveryAt) {
    showToast('请填写要求提货与送达时间')
    return
  }
  if (createForm.lines.some(line => !line.materialCode.trim() || !line.materialName.trim())) {
    showToast('货物明细的物料编码与名称必填')
    return
  }
  busy.value = true
  try {
    const payload = {
      sourceType: createForm.sourceType,
      sourceRef: createForm.sourceRef || null,
      siteId: createForm.siteId,
      customerId: createForm.customerId,
      contractId: createForm.contractId || null,
      customerContactName: createForm.customerContactName || null,
      customerContactPhone: createForm.customerContactPhone || null,
      origin: { ...createForm.origin },
      destination: { ...createForm.destination },
      // datetime-local 无时区：按本地时区转成 UTC ISO（带 Z），后端按 UTC 解析
      requiredPickupAt: toUtcIso(createForm.requiredPickupAt),
      requiredDeliveryAt: toUtcIso(createForm.requiredDeliveryAt),
      isTimeoutAccepted: true,
      isTempControlled: createForm.isTempControlled,
      tempMinC: createForm.isTempControlled ? Number(createForm.tempMinC) : null,
      tempMaxC: createForm.isTempControlled ? Number(createForm.tempMaxC) : null,
      freightMode: createForm.freightMode,
      podRequired: true,
      remark: createForm.remark || null,
      lines: createForm.lines.map(line => ({
        sourceType: 'MANUAL',
        materialCode: line.materialCode.trim(),
        materialName: line.materialName.trim(),
        unit: line.unit,
        quantity: Number(line.quantity),
        unitWeight: Number(line.unitWeight),
        unitVolume: Number(line.unitVolume),
        packageCount: Number(line.packageCount),
        goodsNote: line.goodsNote || null,
        tempRequired: createForm.isTempControlled || line.tempRequired
      }))
    }
    const created = await client.value.orders.create(payload)
    dialog.value = ''
    await load()
    await refreshOverview()
    showToast(`订单 ${created.order.orderNo} 已创建为草稿`)
    await openDetail(created.order)
  } catch (e) {
    showToast(e?.message || '创建订单失败')
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="tms-module">
    <div class="tms-toolbar">
      <div class="tms-filter">
        <input
          v-model.trim="filters.keyword"
          class="tms-input search"
          placeholder="订单号 / 客户 / 运单号 / 城市"
          @keyup.enter="search"
        />
        <select v-model="filters.siteId" class="tms-select" @change="search">
          <option value="">全部网点</option>
          <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
        </select>
        <select v-model="filters.customerId" class="tms-select" @change="search">
          <option value="">全部客户</option>
          <option v-for="customer in meta.customers" :key="customer.id" :value="customer.id">
            {{ customer.name }}
          </option>
        </select>
        <select v-model="filters.sourceType" class="tms-select" @change="search">
          <option v-for="item in ORDER_SOURCE_FILTERS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
        <button class="tms-btn primary" type="button" @click="search">查询</button>
        <button class="tms-btn" type="button" @click="reset">重置</button>
      </div>
      <div class="tms-toolbar-right">
        <button
          v-if="can(TMS_PERMISSIONS.ORDER_WRITE)"
          class="tms-btn primary"
          type="button"
          @click="openCreate"
        >+ 新建运输订单</button>
      </div>
    </div>

    <div class="tms-status-rail">
      <button
        type="button"
        class="tms-status-chip"
        :class="{ active: !filters.status }"
        @click="setStatus('')"
      >
        全部<strong>{{ totalCount }}</strong>
      </button>
      <button
        v-for="status in ORDER_STATUS_ORDER"
        :key="status"
        type="button"
        class="tms-status-chip"
        :class="[`tone-${ORDER_STATUS[status].tone}`, { active: filters.status === status }]"
        @click="setStatus(status)"
      >
        {{ ORDER_STATUS[status].label }}<strong>{{ statusCounts[status] || 0 }}</strong>
      </button>
    </div>

    <div class="tms-card">
      <div v-if="error" class="tms-inline-error">{{ error }}</div>
      <div class="tms-table-wrap">
        <table class="tms-table orders">
          <thead>
            <tr>
              <th>订单 / 来源</th>
              <th>客户 / 网点</th>
              <th>线路</th>
              <th>要求送达</th>
              <th class="num">重量 / 体积</th>
              <th>计费</th>
              <th>SCM-04 运单</th>
              <th>状态</th>
              <th class="right">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="loading">
              <td colspan="9"><div class="tms-loading">运输订单加载中…</div></td>
            </tr>
            <tr v-else-if="!rows.length">
              <td colspan="9">
                <EmptyState title="没有匹配的运输订单" desc="调整筛选条件，或新建一张运输订单。" icon="单" />
              </td>
            </tr>
            <tr v-for="order in rows" v-else :key="order.id" class="clickable" @click="openDetail(order)">
              <td>
                <strong class="tms-cell-no">{{ order.orderNo }}</strong>
                <span class="tms-cell-sub">{{ SOURCE_TYPE[order.sourceType] || order.sourceType }}</span>
              </td>
              <td>
                <strong>{{ customerName(order) }}</strong>
                <span class="tms-cell-sub">{{ siteName(order.siteId) }}</span>
              </td>
              <td>
                <span class="tms-route-text">
                  {{ order.origin?.city || '—' }}<i>→</i>{{ order.destination?.city || '—' }}
                </span>
                <span v-if="order.isTempControlled" class="tms-temp-tag">
                  温控 {{ order.tempMinC }}~{{ order.tempMaxC }}℃
                </span>
              </td>
              <td>
                <span>{{ timeText(order.requiredDeliveryAt) }}</span>
                <span class="tms-cell-sub">提货 {{ timeText(order.requiredPickupAt) }}</span>
              </td>
              <td class="num">
                <strong>{{ weight(order.totalWeight) }}</strong>
                <span class="tms-cell-sub">{{ volume(order.totalVolume) }} · {{ order.packageCount }} 件</span>
              </td>
              <td>
                <span>{{ FREIGHT_MODE[order.freightMode] || order.freightMode }}</span>
                <span class="tms-cell-sub">参考 {{ amount(order.freightEstimateAmount) }}</span>
              </td>
              <td>
                <template v-if="order.shipmentNo">
                  <strong class="tms-cell-no">{{ order.shipmentNo }}</strong>
                  <span class="tms-cell-sub">{{ order.planNo || 'SCM 计划已关联' }}</span>
                </template>
                <span v-else class="tms-muted">未关联</span>
              </td>
              <td><StatusBadge :value="order.status" :dict="ORDER_STATUS" /></td>
              <td class="right">
                <button class="tms-link-btn" type="button" @click.stop="openDetail(order)">详情</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager :total="total" :page="filters.page" :size="filters.size" @change="changePage" />
    </div>

    <ModalDialog
      v-if="dialog === 'detail'"
      :title="detail?.order ? `运输订单 ${detail.order.orderNo}` : '运输订单详情'"
      subtitle="TMS 订单只保存 SCM-04 shipmentId / shipmentNo 引用，不新增第二套运单"
      width="980px"
      @close="dialog = ''"
    >
      <div v-if="detailLoading" class="tms-loading">订单详情加载中…</div>
      <template v-else-if="detail">
        <div class="tms-detail-head">
          <div>
            <div class="tms-detail-title">
              <h3>{{ customerName(detail.order) }}</h3>
              <StatusBadge :value="detail.order.status" :dict="ORDER_STATUS" />
              <span v-if="detail.order.isTempControlled" class="tms-temp-tag">
                温控 {{ detail.order.tempMinC }}~{{ detail.order.tempMaxC }}℃
              </span>
            </div>
            <p class="tms-muted">
              {{ detail.order.origin?.city }} → {{ detail.order.destination?.city }} ·
              {{ FREIGHT_MODE[detail.order.freightMode] }} ·
              {{ SOURCE_TYPE[detail.order.sourceType] }} · v{{ detail.order.version }}
            </p>
          </div>
          <div class="tms-detail-actions">
            <button
              v-if="actionStates.submit.visible"
              class="tms-btn small"
              type="button"
              :disabled="!actionStates.submit.allowed || busy"
              :title="actionStates.submit.reason"
              @click="submitOrder"
            >提交</button>
            <button
              v-if="actionStates.confirm.visible"
              class="tms-btn small primary"
              type="button"
              :disabled="!actionStates.confirm.allowed || busy"
              :title="actionStates.confirm.reason"
              @click="openConfirm"
            >确认并建计划</button>
            <button
              v-if="actionStates.split.visible"
              class="tms-btn small"
              type="button"
              :disabled="!actionStates.split.allowed || busy"
              :title="actionStates.split.reason"
              @click="openSplit"
            >拆单</button>
            <button
              v-if="actionStates.resync.visible"
              class="tms-btn small"
              type="button"
              :disabled="!actionStates.resync.allowed || busy"
              :title="actionStates.resync.reason"
              @click="resync"
            >同步运单</button>
            <button
              v-if="actionStates.cancel.visible"
              class="tms-btn small danger"
              type="button"
              :disabled="!actionStates.cancel.allowed || busy"
              :title="actionStates.cancel.reason"
              @click="openCancel"
            >取消</button>
          </div>
        </div>

        <div class="tms-detail-grid">
          <div class="tms-info-card">
            <span>接单网点</span>
            <strong>{{ siteName(detail.order.siteId) }}</strong>
          </div>
          <div class="tms-info-card">
            <span>要求提货</span>
            <strong>{{ timeText(detail.order.requiredPickupAt) }}</strong>
          </div>
          <div class="tms-info-card">
            <span>要求送达</span>
            <strong>{{ timeText(detail.order.requiredDeliveryAt) }}</strong>
          </div>
          <div class="tms-info-card">
            <span>合计</span>
            <strong>{{ weight(detail.order.totalWeight) }} / {{ volume(detail.order.totalVolume) }}</strong>
          </div>
          <div class="tms-info-card">
            <span>件数</span>
            <strong>{{ detail.order.packageCount }} 件</strong>
          </div>
          <div class="tms-info-card">
            <span>计费参考</span>
            <strong>{{ amount(detail.order.freightEstimateAmount) }}</strong>
          </div>
        </div>

        <div class="tms-detail-columns">
          <div class="tms-detail-main">
            <section class="tms-sub-card">
              <header>
                <h4>货物明细</h4>
                <span>{{ detail.lines.length }} 行</span>
              </header>
              <div class="tms-table-wrap">
                <table class="tms-table compact">
                  <thead>
                    <tr>
                      <th>行</th>
                      <th>物料</th>
                      <th class="num">数量</th>
                      <th class="num">单重</th>
                      <th class="num">重量</th>
                      <th class="num">体积</th>
                      <th class="num">件数</th>
                      <th>温控</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="line in detail.lines" :key="line.id" :class="{ 'is-split': line.isSplitOut }">
                      <td>{{ line.lineNo }}</td>
                      <td>
                        <strong>{{ line.materialName }}</strong>
                        <span class="tms-cell-sub">{{ line.materialCode }}</span>
                      </td>
                      <td class="num">{{ quantity(line.quantity) }} {{ line.unit }}</td>
                      <td class="num">{{ quantity(line.unitWeight) }} kg</td>
                      <td class="num">{{ weight(line.weight) }}</td>
                      <td class="num">{{ volume(line.volume) }}</td>
                      <td class="num">{{ line.packageCount }}</td>
                      <td>{{ line.tempRequired ? '是' : '—' }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </section>

            <section class="tms-sub-card">
              <header>
                <h4>SCM-04 运单与计划</h4>
                <span>唯一运单主数据</span>
              </header>
              <div v-if="detail.order.shipmentNo" class="tms-linkage">
                <div>
                  <span>运输计划</span>
                  <strong>{{ detail.order.planNo || detail.plan?.planNo || '—' }}</strong>
                  <em>planId {{ detail.order.planId || '—' }}</em>
                </div>
                <div>
                  <span>SCM 运单</span>
                  <strong>{{ detail.order.shipmentNo }}</strong>
                  <em>shipmentId {{ detail.order.shipmentId }}</em>
                </div>
                <div>
                  <span>车辆 / 司机</span>
                  <strong>{{ detail.shipment?.vehicleNo || '待派车' }}</strong>
                  <em>{{ detail.shipment?.driver || '车辆与司机由派车回写' }}</em>
                </div>
                <div>
                  <span>运单状态</span>
                  <strong>{{ detail.shipment?.status || 'PLANNED' }}</strong>
                  <em>状态变更只能由 SCM-04 驱动</em>
                </div>
              </div>
              <p v-else class="tms-muted">
                订单确认后将由服务端调用 SCM-04 生成/关联运输计划与运单，TMS 不直接创建运单。
              </p>
            </section>

            <section class="tms-sub-card">
              <header>
                <h4>报价试算</h4>
                <button class="tms-link-btn" type="button" :disabled="quoteLoading" @click="calculateQuote">
                  {{ quoteLoading ? '试算中…' : '按客户规则试算' }}
                </button>
              </header>
              <div v-if="quote" class="tms-quote">
                <div>
                  <span>命中规则</span>
                  <strong>{{ quote.calc.ruleId }} · v{{ quote.calc.ruleVersion }}</strong>
                </div>
                <div>
                  <span>计费重量</span>
                  <strong>{{ quantity(quote.calc.chargeableWeightKg) }} kg</strong>
                </div>
                <div>
                  <span>未税 / 税额</span>
                  <strong>{{ amount(quote.calc.untaxedAmount) }} + {{ amount(quote.calc.taxAmount) }}</strong>
                </div>
                <div class="total">
                  <span>含税合计</span>
                  <strong>{{ amount(quote.calc.totalAmount) }}</strong>
                </div>
              </div>
              <p v-else class="tms-muted">试算不落库，仅返回命中规则与金额拆解，用于受理时报价参考。</p>
            </section>
          </div>

          <aside class="tms-detail-side">
            <section class="tms-sub-card">
              <header><h4>订单时间线</h4></header>
              <ul class="tms-timeline">
                <li v-for="(node, index) in detail.timeline" :key="index">
                  <i aria-hidden="true"></i>
                  <div>
                    <strong>{{ node.status }}</strong>
                    <span>{{ timeText(node.at) }}</span>
                    <p>{{ node.note || '—' }}</p>
                  </div>
                </li>
                <li v-if="!detail.timeline?.length" class="empty">暂无节点</li>
              </ul>
            </section>

            <section class="tms-sub-card">
              <header><h4>业务规则</h4></header>
              <dl class="tms-kv">
                <div><dt>客户联系人</dt><dd>{{ detail.order.customerContactName || '—' }}</dd></div>
                <div><dt>联系电话</dt><dd>{{ detail.order.customerContactPhone || '—' }}</dd></div>
                <div><dt>合同</dt><dd>{{ detail.order.contractId || '—' }}</dd></div>
                <div><dt>回单要求</dt><dd>{{ detail.order.podRequired ? '必须回单' : '无需回单' }}</dd></div>
                <div><dt>备注</dt><dd>{{ detail.order.remark || '—' }}</dd></div>
              </dl>
            </section>

            <button class="tms-btn" type="button" @click="go('dispatch', 'pool')">
              前往调度池
            </button>
          </aside>
        </div>
      </template>
      <template #footer>
        <button class="tms-btn" type="button" @click="dialog = ''">关闭</button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'create'"
      title="新建运输订单"
      subtitle="受理运输需求，确认后由服务端关联 SCM-04 计划与运单"
      width="980px"
      :busy="busy"
      @close="dialog = ''"
    >
      <div class="tms-form-section">
        <h4>受理信息</h4>
        <div class="tms-form-grid cols-4">
          <label class="tms-field">
            <span>来源类型</span>
            <select v-model="createForm.sourceType" class="tms-select">
              <option v-for="(label, value) in SOURCE_TYPE" :key="value" :value="value">{{ label }}</option>
            </select>
          </label>
          <label class="tms-field">
            <span>接单网点</span>
            <select v-model="createForm.siteId" class="tms-select">
              <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
            </select>
          </label>
          <label class="tms-field">
            <span>客户</span>
            <select v-model="createForm.customerId" class="tms-select" @change="applyCustomer(createForm.customerId)">
              <option v-for="customer in meta.customers" :key="customer.id" :value="customer.id">
                {{ customer.name }}
              </option>
            </select>
          </label>
          <label class="tms-field">
            <span>外部单号 / 合同</span>
            <input v-model.trim="createForm.sourceRef" class="tms-input" placeholder="可选" />
          </label>
        </div>
      </div>

      <div class="tms-form-section">
        <h4>发收货信息</h4>
        <div class="tms-address-grid">
          <div class="tms-address-block">
            <strong>发货</strong>
            <label class="tms-field">
              <span>网点</span>
              <select v-model="createForm.origin.siteId" class="tms-select" @change="applySite(createForm.origin, createForm.origin.siteId)">
                <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
              </select>
            </label>
            <label class="tms-field">
              <span>地址</span>
              <input v-model.trim="createForm.origin.address" class="tms-input" />
            </label>
            <div class="tms-form-grid cols-3">
              <label class="tms-field"><span>城市</span><input v-model.trim="createForm.origin.city" class="tms-input" /></label>
              <label class="tms-field"><span>联系人</span><input v-model.trim="createForm.origin.contact" class="tms-input" /></label>
              <label class="tms-field"><span>电话</span><input v-model.trim="createForm.origin.phone" class="tms-input" /></label>
            </div>
          </div>
          <div class="tms-address-block">
            <strong>收货</strong>
            <label class="tms-field">
              <span>网点</span>
              <select v-model="createForm.destination.siteId" class="tms-select" @change="applySite(createForm.destination, createForm.destination.siteId)">
                <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
              </select>
            </label>
            <label class="tms-field">
              <span>地址</span>
              <input v-model.trim="createForm.destination.address" class="tms-input" />
            </label>
            <div class="tms-form-grid cols-3">
              <label class="tms-field"><span>城市</span><input v-model.trim="createForm.destination.city" class="tms-input" /></label>
              <label class="tms-field"><span>联系人</span><input v-model.trim="createForm.destination.contact" class="tms-input" /></label>
              <label class="tms-field"><span>电话</span><input v-model.trim="createForm.destination.phone" class="tms-input" /></label>
            </div>
          </div>
        </div>
        <div class="tms-form-grid cols-4">
          <label class="tms-field">
            <span>要求提货</span>
            <input v-model="createForm.requiredPickupAt" type="datetime-local" class="tms-input" />
          </label>
          <label class="tms-field">
            <span>要求送达</span>
            <input v-model="createForm.requiredDeliveryAt" type="datetime-local" class="tms-input" />
          </label>
          <label class="tms-field">
            <span>计费方式</span>
            <select v-model="createForm.freightMode" class="tms-select">
              <option v-for="(label, value) in FREIGHT_MODE" :key="value" :value="value">{{ label }}</option>
            </select>
          </label>
          <label class="tms-field checkbox-field">
            <span>温控运输</span>
            <label class="tms-check">
              <input v-model="createForm.isTempControlled" type="checkbox" />
              需要温控
            </label>
          </label>
        </div>
        <div v-if="createForm.isTempControlled" class="tms-form-grid cols-4">
          <label class="tms-field">
            <span>温度下限 ℃</span>
            <input v-model.number="createForm.tempMinC" type="number" step="0.1" class="tms-input" />
          </label>
          <label class="tms-field">
            <span>温度上限 ℃</span>
            <input v-model.number="createForm.tempMaxC" type="number" step="0.1" class="tms-input" />
          </label>
        </div>
      </div>

      <div class="tms-form-section">
        <h4>货物明细 <em>{{ createTotals.packages }} 件 · {{ weight(createTotals.weightTotal) }} · {{ volume(createTotals.volumeTotal) }}</em></h4>
        <div class="tms-line-editor">
          <div class="tms-line-head" aria-hidden="true">
            <span>物料编码</span>
            <span>物料名称</span>
            <span>单位</span>
            <span>数量</span>
            <span>单重 kg</span>
            <span>单体积 m³</span>
            <span>件数</span>
            <span>温控</span>
            <span></span>
          </div>
          <div v-for="(line, index) in createForm.lines" :key="index" class="tms-line-row">
            <input v-model.trim="line.materialCode" class="tms-input" aria-label="物料编码" placeholder="物料编码" />
            <input v-model.trim="line.materialName" class="tms-input wide" aria-label="物料名称" placeholder="物料名称" />
            <input v-model="line.unit" class="tms-input tiny" aria-label="单位" placeholder="单位" />
            <input v-model.number="line.quantity" type="number" min="0" step="0.01" class="tms-input num" aria-label="数量" placeholder="数量" />
            <input v-model.number="line.unitWeight" type="number" min="0" step="0.01" class="tms-input num" aria-label="单件重量" placeholder="单重" />
            <input v-model.number="line.unitVolume" type="number" min="0" step="0.001" class="tms-input num" aria-label="单件体积" placeholder="单体积" />
            <input v-model.number="line.packageCount" type="number" min="1" class="tms-input num" aria-label="件数" placeholder="件数" />
            <label class="tms-check compact">
              <input v-model="line.tempRequired" type="checkbox" />温控
            </label>
            <button class="tms-icon-btn" type="button" :disabled="createForm.lines.length <= 1" @click="removeLine(index)">×</button>
          </div>
          <button class="tms-link-btn" type="button" @click="addLine">+ 增加货物行</button>
        </div>
      </div>

      <div class="tms-form-section">
        <label class="tms-field">
          <span>备注</span>
          <textarea v-model.trim="createForm.remark" class="tms-input" rows="2" placeholder="提货要求、回单要求等"></textarea>
        </label>
      </div>

      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doCreate">
          {{ busy ? '创建中…' : '创建草稿订单' }}
        </button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'confirm'"
      title="确认运输订单"
      subtitle="确认后调用 SCM-04 生成/关联运输计划与唯一运单"
      width="620px"
      :busy="busy"
      @close="dialog = 'detail'"
    >
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>承运商</span>
          <select v-model="confirmForm.carrierId" class="tms-select" @change="changeConfirmCarrier">
            <option value="">请选择承运商</option>
            <option v-for="carrier in carrierOptions" :key="carrier.id" :value="carrier.id">
              {{ carrier.name }}（{{ carrier.code }}）
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>线路</span>
          <select v-model="confirmForm.laneId" class="tms-select">
            <option value="">请选择线路</option>
            <option v-for="lane in carrierLanes" :key="lane.id" :value="lane.id">
              {{ lane.originCity }} → {{ lane.destinationCity }} · {{ lane.distanceKm }}km
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>计划日期</span>
          <input v-model="confirmForm.planDate" type="date" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>预计到达</span>
          <input v-model="confirmForm.expectedArrival" type="date" class="tms-input" />
        </label>
      </div>
      <p v-if="!carrierLanes.length" class="tms-alert-line">
        当前承运商没有匹配发收货城市的线路，请在 SCM-04 承运商线路主数据中补充。
      </p>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doConfirm">
          {{ busy ? '确认中…' : '确认订单并建运单' }}
        </button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'cancel'"
      title="取消运输订单"
      subtitle="取消后同步取消关联的 SCM-04 运输计划"
      width="520px"
      :busy="busy"
      @close="dialog = 'detail'"
    >
      <label class="tms-field">
        <span>取消原因</span>
        <textarea v-model.trim="cancelForm.reason" class="tms-input" rows="3" placeholder="必填，最多 200 字"></textarea>
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn danger" type="button" :disabled="busy || !cancelForm.reason.trim()" @click="doCancel">
          确认取消
        </button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'split'"
      title="拆分运输订单"
      subtitle="勾选需要拆出的货物行，生成新的草稿子订单"
      width="680px"
      :busy="busy"
      @close="dialog = 'detail'"
    >
      <div class="tms-split-list">
        <label v-for="line in detail?.lines || []" :key="line.id" class="tms-split-item" :class="{ disabled: line.isSplitOut }">
          <input
            type="checkbox"
            :checked="splitForm.lineIds.includes(line.id)"
            :disabled="line.isSplitOut"
            @change="toggleSplitLine(line.id)"
          />
          <span>
            <strong>{{ line.materialName }}</strong>
            <em>{{ line.materialCode }} · {{ quantity(line.quantity) }}{{ line.unit }} · {{ weight(line.weight) }}</em>
          </span>
          <span v-if="line.isSplitOut" class="tms-temp-tag">已拆出</span>
        </label>
      </div>
      <label class="tms-field" style="margin-top: 14px;">
        <span>拆单原因</span>
        <input v-model.trim="splitForm.splitReason" class="tms-input" placeholder="必填" />
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy || !splitForm.lineIds.length" @click="doSplit">
          确认拆单
        </button>
      </template>
    </ModalDialog>
  </section>
</template>
