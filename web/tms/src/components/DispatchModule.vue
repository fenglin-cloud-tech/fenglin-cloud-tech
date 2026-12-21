<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import StatusBadge from './StatusBadge.vue'
import Pager from './Pager.vue'
import EmptyState from './EmptyState.vue'
import ModalDialog from './ModalDialog.vue'
import {
  DISPATCH_STATUS,
  SHIFT_STATUS,
  TMS_PERMISSIONS,
  VEHICLE_STATUS,
  VEHICLE_TYPE
} from '../constants'
import { dispatchActionStates } from '../permissions'
import { dateText, durationText, km, percent, timeOfDay, timeText, toLocalInput, toUtcIso, today, volume, weight } from '../format'

const props = defineProps({
  sub: { type: String, default: 'pool' },
  meta: { type: Object, required: true }
})

const { client, can, showToast, refreshOverview, go, reloadMeta } = inject('tms')

const loading = ref(false)
const error = ref('')
const busy = ref(false)

const poolOrders = ref([])
const poolFilters = reactive({ keyword: '', siteId: '' })
const selectedIds = ref([])
const optimizeResult = ref(null)
const optimizing = ref(false)

const dispatchFilters = reactive({
  dispatchDate: '',
  status: '',
  siteId: '',
  page: 1,
  size: 20
})
const dispatches = ref([])
const dispatchTotal = ref(0)

const detail = ref(null)
const detailLoading = ref(false)
const dialog = ref('')

const vehicles = ref([])
const shifts = ref([])

const createForm = reactive({
  orderIds: [],
  dispatchDate: today(),
  windowStart: `${today()}T08:00`,
  windowEnd: `${today()}T18:00`,
  routeMode: 'SINGLE',
  vehicleId: '',
  driverId: '',
  remark: ''
})
const assignForm = reactive({
  vehicleId: '', driverId: '', driverShiftId: '', windowStart: '', windowEnd: '',
  override: false, overrideReason: ''
})
const reassignForm = reactive({ newVehicleId: '', newDriverId: '', newDriverShiftId: '', reason: '' })
const startForm = reactive({ startOdometerKm: 0, startedAt: '' })
const completeForm = reactive({ endOdometerKm: 0, completedAt: '', waitingMinutes: 0, goodsDamage: false })
const cancelForm = reactive({ reason: '' })
const adjustForm = reactive({ actualDistanceKm: 0, drivingMinutes: 0, waitingMinutes: 0, reason: '' })
const vehicleForm = reactive({
  vehicleNo: '', vehicleType: 'BOX_TRUCK', isRefrigerated: false, tempMinC: 0, tempMaxC: 8,
  ratedWeightKg: 5000, ratedVolumeM3: 30, maxLoadRate: 95, ownerType: 'SELF',
  carrierId: '', deviceId: '', siteId: '', nextMaintenanceAt: ''
})
const shiftForm = reactive({
  driverId: '', shiftDate: today(), startAt: `${today()}T08:00`, endAt: `${today()}T18:00`,
  shiftType: 'DAY', vehicleId: '', driverLicenseType: '', qualificationValidTo: '',
  maxDrivingMinutes: 480, maxContinuousMinutes: 240
})

/** 准驾车型字典：与司机主数据 license_class 同源，班次可直接选择 */
const LICENSE_CLASSES = ['A1', 'A2', 'A3', 'B1', 'B2', 'C1', 'C2', 'C3']

/** 选择司机后按主数据带出准驾车型与有效期，避免班次留空导致派车被资质校验拦截 */
function applyDriverLicense() {
  const driver = driverOf(shiftForm.driverId)
  shiftForm.driverLicenseType = driver.licenseClass || driver.driverLicenseType || ''
  shiftForm.qualificationValidTo = driver.licenseValidTo || driver.qualificationValidTo || ''
}

const label = (dict, value) => dict[value]?.label || value || '—'

function siteName(id) {
  return props.meta.sites.find(item => item.id === id)?.name || id || '—'
}

function vehicleOf(id) {
  return props.meta.vehicles.find(item => item.id === id) || vehicles.value.find(item => item.id === id)
}

function driverOf(id) {
  return props.meta.drivers.find(item => item.id === id) || {}
}

function carrierName(id) {
  return props.meta.carriers.find(item => item.id === id)?.name || id || '自有运力'
}

/**
 * 回写状态：后端如实返回「车辆/司机快照是否已同步到 SCM-04 运单」（DEF-10）。
 * 优先取派车明细上的 assignmentSynced，历史/演示数据回退到 shipments 投影查找。
 */
function syncedOf(line) {
  if (typeof line?.assignmentSynced === 'boolean') {
    return line.assignmentSynced
  }
  return Boolean(detail.value?.shipments?.find(item => item.shipmentId === line?.shipmentId)?.assignmentSynced)
}

const actionStates = computed(() => dispatchActionStates(detail.value?.dispatch, { can }))

const filteredPool = computed(() => {
  const keyword = poolFilters.keyword.trim().toLowerCase()
  return poolOrders.value.filter(order => {
    if (poolFilters.siteId && order.siteId !== poolFilters.siteId) {
      return false
    }
    if (!keyword) {
      return true
    }
    return [order.orderNo, order.customerName, order.origin?.city, order.destination?.city]
      .some(value => String(value || '').toLowerCase().includes(keyword))
  })
})

const selectedOrders = computed(() =>
  poolOrders.value.filter(order => selectedIds.value.includes(order.id)))

const selectedSummary = computed(() => {
  const orders = selectedOrders.value
  return {
    count: orders.length,
    weight: orders.reduce((sum, order) => sum + Number(order.totalWeight || 0), 0),
    volume: orders.reduce((sum, order) => sum + Number(order.totalVolume || 0), 0),
    cold: orders.some(order => order.isTempControlled)
  }
})

const assignVehicles = computed(() => props.meta.vehicles.filter(vehicle =>
  !['RETIRED', 'MAINTENANCE'].includes(vehicle.status) || vehicle.id === detail.value?.dispatch?.vehicleId))

const assignShifts = computed(() => props.meta.shifts.filter(shift =>
  !assignForm.driverId || shift.driverId === assignForm.driverId))

async function loadPool() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.orders.list({ status: 'CONFIRMED', page: 1, size: 100 })
    poolOrders.value = data.items || []
    selectedIds.value = selectedIds.value.filter(id => poolOrders.value.some(order => order.id === id))
  } catch (e) {
    error.value = e?.message || '调度池加载失败'
    poolOrders.value = []
  } finally {
    loading.value = false
  }
}

async function loadDispatches() {
  loading.value = true
  error.value = ''
  try {
    const data = await client.value.dispatches.list(dispatchFilters)
    dispatches.value = data.items || []
    dispatchTotal.value = data.total || 0
  } catch (e) {
    error.value = e?.message || '派车单加载失败'
    dispatches.value = []
    dispatchTotal.value = 0
  } finally {
    loading.value = false
  }
}

async function loadFleet() {
  loading.value = true
  error.value = ''
  try {
    const [vehicleList, shiftList] = await Promise.all([
      client.value.vehicles.list(),
      client.value.shifts.list({ shiftDate: today() })
    ])
    vehicles.value = vehicleList || []
    shifts.value = shiftList || []
  } catch (e) {
    error.value = e?.message || '车辆与班次加载失败'
    vehicles.value = []
    shifts.value = []
  } finally {
    loading.value = false
  }
}

function toggleOrder(id) {
  const index = selectedIds.value.indexOf(id)
  if (index >= 0) {
    selectedIds.value.splice(index, 1)
  } else {
    selectedIds.value.push(id)
  }
}

function toggleAll() {
  if (selectedIds.value.length === filteredPool.value.length) {
    selectedIds.value = []
  } else {
    selectedIds.value = filteredPool.value.map(order => order.id)
  }
}

async function openOptimize() {
  if (!selectedIds.value.length) {
    showToast('请先选择需要派车的订单')
    return
  }
  optimizing.value = true
  optimizeResult.value = null
  dialog.value = 'optimize'
  try {
    optimizeResult.value = await client.value.dispatches.optimize({
      orderIds: selectedIds.value,
      siteId: selectedOrders.value[0]?.siteId || '',
      planDate: today(),
      preferSelfOwned: true,
      maxCandidates: 5
    })
  } catch (e) {
    showToast(e?.message || '候选运力计算失败')
    dialog.value = ''
  } finally {
    optimizing.value = false
  }
}

function applyCandidate(candidate) {
  createForm.orderIds = [...selectedIds.value]
  createForm.dispatchDate = today()
  createForm.windowStart = `${today()}T08:00`
  createForm.windowEnd = `${today()}T18:00`
  createForm.routeMode = selectedIds.value.length > 1 ? 'MULTI_STOP' : 'SINGLE'
  createForm.vehicleId = candidate.vehicleId
  createForm.driverId = candidate.driverId
  createForm.remark = `智能候选评分 ${candidate.score}，装载率 ${candidate.loadRate}%`
  dialog.value = 'create'
}

function openCreateDispatch() {
  if (!selectedIds.value.length) {
    showToast('请先选择需要派车的订单')
    return
  }
  createForm.orderIds = [...selectedIds.value]
  createForm.dispatchDate = today()
  createForm.windowStart = `${today()}T08:00`
  createForm.windowEnd = `${today()}T18:00`
  createForm.routeMode = selectedIds.value.length > 1 ? 'MULTI_STOP' : 'SINGLE'
  createForm.vehicleId = ''
  createForm.driverId = ''
  createForm.remark = ''
  dialog.value = 'create'
}

async function doCreateDispatch() {
  if (!createForm.orderIds.length) {
    showToast('请选择派车订单')
    return
  }
  busy.value = true
  try {
    const created = await client.value.dispatches.create({
      orderIds: createForm.orderIds,
      dispatchDate: createForm.dispatchDate,
      routeMode: createForm.routeMode,
      vehicleId: createForm.vehicleId || null,
      driverId: createForm.driverId || null,
      windowStart: toUtcIso(createForm.windowStart),
      windowEnd: toUtcIso(createForm.windowEnd),
      remark: createForm.remark || null
    })
    dialog.value = ''
    await refreshOverview()
    showToast(`派车单 ${created.dispatch.dispatchNo} 已生成，请完成车辆与司机指派`)
    go('dispatch', 'dispatches')
  } catch (e) {
    showToast(e?.message || '生成派车单失败')
  } finally {
    busy.value = false
  }
}

async function openDetail(row) {
  detail.value = null
  detailLoading.value = true
  dialog.value = 'detail'
  try {
    detail.value = await client.value.dispatches.get(row.id)
  } catch (e) {
    showToast(e?.message || '派车单详情加载失败')
    dialog.value = ''
  } finally {
    detailLoading.value = false
  }
}

async function refreshAfterAction(message) {
  showToast(message)
  await Promise.all([loadDispatches(), refreshOverview()])
  if (detail.value?.dispatch?.id) {
    try {
      detail.value = await client.value.dispatches.get(detail.value.dispatch.id)
    } catch {
      // 保持当前详情
    }
  }
}

function openAssign() {
  const dispatch = detail.value?.dispatch
  if (!dispatch) {
    return
  }
  assignForm.vehicleId = dispatch.vehicleId || ''
  assignForm.driverId = dispatch.driverId || ''
  assignForm.driverShiftId = dispatch.driverShiftId || ''
  // 详情返回 UTC ISO，回填 datetime-local 需转回本地时区（DEF-07）
  assignForm.windowStart = toLocalInput(dispatch.windowStart)
  assignForm.windowEnd = toLocalInput(dispatch.windowEnd)
  assignForm.override = false
  assignForm.overrideReason = ''
  dialog.value = 'assign'
}

async function doAssign() {
  const dispatch = detail.value?.dispatch
  if (!dispatch) {
    return
  }
  if (!assignForm.vehicleId || !assignForm.driverId) {
    showToast('请选择车辆与司机')
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.dispatches.assign(dispatch.id, {
      vehicleId: assignForm.vehicleId,
      driverId: assignForm.driverId,
      driverShiftId: assignForm.driverShiftId || null,
      windowStart: toUtcIso(assignForm.windowStart),
      windowEnd: toUtcIso(assignForm.windowEnd),
      override: assignForm.override,
      overrideReason: assignForm.override ? assignForm.overrideReason : null,
      version: dispatch.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('已派车，车辆/司机快照已回写 SCM-04 运单')
  } catch (e) {
    showToast(e?.message || '派车失败')
  } finally {
    busy.value = false
  }
}

function openReassign() {
  const dispatch = detail.value?.dispatch
  if (!dispatch) {
    return
  }
  reassignForm.newVehicleId = dispatch.vehicleId || ''
  reassignForm.newDriverId = dispatch.driverId || ''
  reassignForm.newDriverShiftId = dispatch.driverShiftId || ''
  reassignForm.reason = ''
  dialog.value = 'reassign'
}

async function doReassign() {
  const dispatch = detail.value?.dispatch
  if (!dispatch) {
    return
  }
  if (!reassignForm.reason.trim()) {
    showToast('请填写改派原因')
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.dispatches.reassign(dispatch.id, {
      reason: reassignForm.reason.trim(),
      newVehicleId: reassignForm.newVehicleId || null,
      newDriverId: reassignForm.newDriverId || null,
      newDriverShiftId: reassignForm.newDriverShiftId || null,
      version: dispatch.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('改派完成，已记录改派日志并同步 SCM 运单')
  } catch (e) {
    showToast(e?.message || '改派失败')
  } finally {
    busy.value = false
  }
}

function openStart() {
  const dispatch = detail.value?.dispatch
  startForm.startOdometerKm = Number(dispatch?.startOdometerKm || 0)
  startForm.startedAt = ''
  dialog.value = 'start'
}

async function doStart() {
  const dispatch = detail.value?.dispatch
  if (!dispatch) {
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.dispatches.start(dispatch.id, {
      startOdometerKm: startForm.startOdometerKm || null,
      startedAt: toUtcIso(startForm.startedAt),
      version: dispatch.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('已出车，订单进入在途状态')
  } catch (e) {
    showToast(e?.message || '出车失败')
  } finally {
    busy.value = false
  }
}

function openComplete() {
  const dispatch = detail.value?.dispatch
  completeForm.endOdometerKm = Number(dispatch?.startOdometerKm || 0) + Number(dispatch?.plannedDistanceKm || 0)
  completeForm.completedAt = ''
  completeForm.waitingMinutes = Number(dispatch?.waitingMinutes || 0)
  completeForm.goodsDamage = false
  dialog.value = 'complete'
}

async function doComplete() {
  const dispatch = detail.value?.dispatch
  if (!dispatch) {
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.dispatches.complete(dispatch.id, {
      endOdometerKm: Number(completeForm.endOdometerKm),
      completedAt: toUtcIso(completeForm.completedAt),
      waitingMinutes: Number(completeForm.waitingMinutes || 0),
      goodsDamage: completeForm.goodsDamage,
      version: dispatch.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('派车单已回场完结，SCM 运单同步签收')
  } catch (e) {
    showToast(e?.message || '完结失败')
  } finally {
    busy.value = false
  }
}

function openCancel() {
  cancelForm.reason = ''
  dialog.value = 'cancel'
}

async function doCancel() {
  const dispatch = detail.value?.dispatch
  if (!dispatch || !cancelForm.reason.trim()) {
    showToast('请填写取消原因')
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.dispatches.cancel(dispatch.id, {
      reason: cancelForm.reason.trim(),
      version: dispatch.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('派车单已取消，订单回到待派车')
  } catch (e) {
    showToast(e?.message || '取消失败')
  } finally {
    busy.value = false
  }
}

function openAdjust() {
  const dispatch = detail.value?.dispatch
  adjustForm.actualDistanceKm = Number(dispatch?.actualDistanceKm || 0)
  adjustForm.drivingMinutes = Number(dispatch?.drivingMinutes || 0)
  adjustForm.waitingMinutes = Number(dispatch?.waitingMinutes || 0)
  adjustForm.reason = ''
  dialog.value = 'adjust'
}

async function doAdjust() {
  const dispatch = detail.value?.dispatch
  if (!dispatch || !adjustForm.reason.trim()) {
    showToast('请填写调整原因')
    return
  }
  busy.value = true
  try {
    detail.value = await client.value.dispatches.adjust(dispatch.id, {
      actualDistanceKm: Number(adjustForm.actualDistanceKm),
      drivingMinutes: Number(adjustForm.drivingMinutes),
      waitingMinutes: Number(adjustForm.waitingMinutes),
      reason: adjustForm.reason.trim(),
      version: dispatch.version
    })
    dialog.value = 'detail'
    await refreshAfterAction('派车单里程与时长已调整')
  } catch (e) {
    showToast(e?.message || '调整失败')
  } finally {
    busy.value = false
  }
}

async function closeShift(shift) {
  busy.value = true
  try {
    await client.value.shifts.close(shift.id, { version: shift.version })
    await loadFleet()
    showToast(`司机 ${shift.driverName} 的班次已收班`)
  } catch (e) {
    showToast(e?.message || '收班失败')
  } finally {
    busy.value = false
  }
}

function openVehicleCreate() {
  Object.assign(vehicleForm, {
    vehicleNo: '', vehicleType: 'BOX_TRUCK', isRefrigerated: false, tempMinC: 0, tempMaxC: 8,
    ratedWeightKg: 5000, ratedVolumeM3: 30, maxLoadRate: 95, ownerType: 'SELF',
    carrierId: '', deviceId: '', siteId: props.meta.sites[0]?.id || '', nextMaintenanceAt: ''
  })
  dialog.value = 'vehicle'
}

async function doCreateVehicle() {
  if (!vehicleForm.vehicleNo.trim() || !vehicleForm.siteId) {
    showToast('请填写车牌号与所属网点')
    return
  }
  busy.value = true
  try {
    await client.value.vehicles.create({
      ...vehicleForm,
      tempMinC: vehicleForm.isRefrigerated ? Number(vehicleForm.tempMinC) : null,
      tempMaxC: vehicleForm.isRefrigerated ? Number(vehicleForm.tempMaxC) : null,
      ratedWeightKg: Number(vehicleForm.ratedWeightKg),
      ratedVolumeM3: Number(vehicleForm.ratedVolumeM3),
      maxLoadRate: Number(vehicleForm.maxLoadRate)
    })
    dialog.value = ''
    await Promise.all([reloadMeta(), loadFleet()])
    showToast(`车辆 ${vehicleForm.vehicleNo} 已建档`)
  } catch (e) {
    showToast(e?.message || '车辆建档失败')
  } finally {
    busy.value = false
  }
}

function openShiftCreate() {
  Object.assign(shiftForm, {
    driverId: props.meta.drivers[0]?.id || '',
    shiftDate: today(),
    startAt: `${today()}T08:00`,
    endAt: `${today()}T18:00`,
    shiftType: 'DAY',
    vehicleId: '',
    driverLicenseType: '',
    qualificationValidTo: '',
    maxDrivingMinutes: 480,
    maxContinuousMinutes: 240
  })
  // 默认选中首位司机时同步带出资质
  applyDriverLicense()
  dialog.value = 'shift'
}

async function doCreateShift() {
  if (!shiftForm.driverId) {
    showToast('请选择司机')
    return
  }
  busy.value = true
  try {
    await client.value.shifts.create({
      ...shiftForm,
      startAt: toUtcIso(shiftForm.startAt),
      endAt: toUtcIso(shiftForm.endAt),
      maxDrivingMinutes: Number(shiftForm.maxDrivingMinutes),
      maxContinuousMinutes: Number(shiftForm.maxContinuousMinutes)
    })
    dialog.value = ''
    await Promise.all([reloadMeta(), loadFleet()])
    showToast('司机班次已创建')
  } catch (e) {
    showToast(e?.message || '班次创建失败')
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  if (props.sub === 'pool') {
    loadPool()
  } else if (props.sub === 'fleet') {
    loadFleet()
  } else {
    loadDispatches()
  }
})
</script>

<template>
  <section class="tms-module">
    <template v-if="sub === 'pool'">
      <div class="tms-toolbar">
        <div class="tms-filter">
          <input v-model.trim="poolFilters.keyword" class="tms-input search" placeholder="订单号 / 客户 / 城市" />
          <select v-model="poolFilters.siteId" class="tms-select">
            <option value="">全部网点</option>
            <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
          </select>
          <span class="tms-filter-note">已确认订单 {{ poolOrders.length }} 张</span>
        </div>
        <div class="tms-toolbar-right">
          <button class="tms-btn" type="button" :disabled="!selectedIds.length || optimizing" @click="openOptimize">
            {{ optimizing ? '计算中…' : '智能候选运力' }}
          </button>
          <button
            class="tms-btn primary"
            type="button"
            :disabled="!selectedIds.length || !can(TMS_PERMISSIONS.DISPATCH_WRITE)"
            @click="openCreateDispatch"
          >生成派车单</button>
        </div>
      </div>

      <div class="tms-selection-bar">
        <div>
          <span>已选 <strong>{{ selectedSummary.count }}</strong> 单</span>
          <span>{{ weight(selectedSummary.weight) }}</span>
          <span>{{ volume(selectedSummary.volume) }}</span>
          <span v-if="selectedSummary.cold" class="tms-temp-tag">含温控订单 · 需冷藏车</span>
        </div>
        <button class="tms-link-btn" type="button" @click="selectedIds = []">清空选择</button>
      </div>

      <div class="tms-card">
        <div v-if="error" class="tms-inline-error">{{ error }}</div>
        <div class="tms-table-wrap">
          <table class="tms-table">
            <thead>
              <tr>
                <th class="check">
                  <input
                    type="checkbox"
                    :checked="filteredPool.length && selectedIds.length === filteredPool.length"
                    @change="toggleAll"
                  />
                </th>
                <th>订单 / 客户</th>
                <th>线路</th>
                <th>提货窗口</th>
                <th>送达要求</th>
                <th class="num">重量 / 体积</th>
                <th>SCM 运单</th>
                <th>计费</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading">
                <td colspan="8"><div class="tms-loading">调度池加载中…</div></td>
              </tr>
              <tr v-else-if="!filteredPool.length">
                <td colspan="8">
                  <EmptyState title="调度池为空" desc="订单确认后会进入调度池；确认订单后即可派车。" icon="调" />
                </td>
              </tr>
              <tr
                v-for="order in filteredPool"
                v-else
                :key="order.id"
                class="clickable"
                :class="{ selected: selectedIds.includes(order.id) }"
                @click="toggleOrder(order.id)"
              >
                <td class="check" @click.stop>
                  <input type="checkbox" :checked="selectedIds.includes(order.id)" @change="toggleOrder(order.id)" />
                </td>
                <td>
                  <strong class="tms-cell-no">{{ order.orderNo }}</strong>
                  <span class="tms-cell-sub">{{ order.customerName }} · {{ siteName(order.siteId) }}</span>
                </td>
                <td>
                  <span class="tms-route-text">{{ order.origin?.city }}<i>→</i>{{ order.destination?.city }}</span>
                  <span v-if="order.isTempControlled" class="tms-temp-tag">{{ order.tempMinC }}~{{ order.tempMaxC }}℃</span>
                </td>
                <td>{{ timeText(order.requiredPickupAt) }}</td>
                <td>{{ timeText(order.requiredDeliveryAt) }}</td>
                <td class="num">
                  <strong>{{ weight(order.totalWeight) }}</strong>
                  <span class="tms-cell-sub">{{ volume(order.totalVolume) }} · {{ order.packageCount }} 件</span>
                </td>
                <td>
                  <strong class="tms-cell-no">{{ order.shipmentNo || '—' }}</strong>
                  <span class="tms-cell-sub">{{ order.planNo || '未关联计划' }}</span>
                </td>
                <td>{{ order.freightMode }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>

    <template v-else-if="sub === 'dispatches'">
      <div class="tms-toolbar">
        <div class="tms-filter">
          <input v-model="dispatchFilters.dispatchDate" type="date" class="tms-input" @change="loadDispatches" />
          <select v-model="dispatchFilters.status" class="tms-select" @change="loadDispatches">
            <option value="">全部状态</option>
            <option v-for="(item, key) in DISPATCH_STATUS" :key="key" :value="key">{{ item.label }}</option>
          </select>
          <select v-model="dispatchFilters.siteId" class="tms-select" @change="loadDispatches">
            <option value="">全部网点</option>
            <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
          </select>
          <button class="tms-btn" type="button" @click="loadDispatches">查询</button>
        </div>
        <div class="tms-toolbar-right">
          <button class="tms-btn" type="button" @click="go('dispatch', 'pool')">去调度池</button>
        </div>
      </div>

      <div class="tms-card">
        <div v-if="error" class="tms-inline-error">{{ error }}</div>
        <div class="tms-table-wrap">
          <table class="tms-table">
            <thead>
              <tr>
                <th>派车单 / 网点</th>
                <th>车辆 / 司机</th>
                <th>线路</th>
                <th>运输窗口</th>
                <th class="num">装载</th>
                <th class="num">里程</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading">
                <td colspan="8"><div class="tms-loading">派车单加载中…</div></td>
              </tr>
              <tr v-else-if="!dispatches.length">
                <td colspan="8"><EmptyState title="暂无派车单" desc="从调度池选择订单生成派车单。" icon="车" /></td>
              </tr>
              <tr v-for="dispatch in dispatches" v-else :key="dispatch.id" class="clickable" @click="openDetail(dispatch)">
                <td>
                  <strong class="tms-cell-no">{{ dispatch.dispatchNo }}</strong>
                  <span class="tms-cell-sub">{{ siteName(dispatch.siteId) }} · {{ dateText(dispatch.dispatchDate) }}</span>
                </td>
                <td>
                  <strong>{{ dispatch.vehicleNo || '未指派车辆' }}</strong>
                  <span class="tms-cell-sub">{{ dispatch.driverName || '未指派司机' }}</span>
                </td>
                <td>{{ dispatch.routeMode === 'MULTI_STOP' ? '多点' : '单点' }} · {{ km(dispatch.plannedDistanceKm) }}</td>
                <td>
                  <span>{{ timeText(dispatch.windowStart) }}</span>
                  <span class="tms-cell-sub">至 {{ timeText(dispatch.windowEnd) }}</span>
                </td>
                <td class="num">
                  <strong>{{ percent(dispatch.loadRate, 0, false) }}</strong>
                  <span class="tms-cell-sub">{{ weight(dispatch.loadWeight) }}</span>
                </td>
                <td class="num">{{ km(dispatch.actualDistanceKm || dispatch.plannedDistanceKm) }}</td>
                <td><StatusBadge :value="dispatch.status" :dict="DISPATCH_STATUS" /></td>
                <td class="right">
                  <button class="tms-link-btn" type="button" @click.stop="openDetail(dispatch)">详情</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager
          :total="dispatchTotal"
          :page="dispatchFilters.page"
          :size="dispatchFilters.size"
          @change="page => { dispatchFilters.page = page; loadDispatches() }"
        />
      </div>
    </template>

    <template v-else>
      <div class="tms-toolbar">
        <div class="tms-filter">
          <span class="tms-filter-note">车辆 {{ vehicles.length }} 台 · 今日班次 {{ shifts.length }} 条</span>
        </div>
        <div class="tms-toolbar-right">
          <button class="tms-btn" type="button" @click="openShiftCreate">+ 新建班次</button>
          <button class="tms-btn primary" type="button" @click="openVehicleCreate">+ 车辆建档</button>
        </div>
      </div>

      <div class="tms-card">
        <div class="tms-card-head">
          <h3>车辆台账</h3>
          <span>资产 SoR 在 EAM，TMS 只维护运输属性与可用状态</span>
        </div>
        <div class="tms-table-wrap">
          <table class="tms-table">
            <thead>
              <tr>
                <th>车牌 / 类型</th>
                <th>归属</th>
                <th class="num">额定载重 / 容积</th>
                <th>温控</th>
                <th>终端</th>
                <th>所属网点</th>
                <th>下次维保</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading"><td colspan="8"><div class="tms-loading">车辆加载中…</div></td></tr>
              <tr v-for="vehicle in vehicles" v-else :key="vehicle.id">
                <td>
                  <strong class="tms-cell-no">{{ vehicle.vehicleNo }}</strong>
                  <span class="tms-cell-sub">{{ VEHICLE_TYPE[vehicle.vehicleType] || vehicle.vehicleType }}</span>
                </td>
                <td>{{ vehicle.ownerType === 'SELF' ? '自有' : carrierName(vehicle.carrierId) }}</td>
                <td class="num">{{ weight(vehicle.ratedWeightKg) }} / {{ volume(vehicle.ratedVolumeM3) }}</td>
                <td>
                  <span v-if="vehicle.isRefrigerated" class="tms-temp-tag">
                    {{ vehicle.tempMinC }}~{{ vehicle.tempMaxC }}℃
                  </span>
                  <span v-else class="tms-muted">普货</span>
                </td>
                <td class="tms-cell-no">{{ vehicle.deviceId || '未绑定' }}</td>
                <td>{{ siteName(vehicle.siteId) }}</td>
                <td>{{ dateText(vehicle.nextMaintenanceAt) }}</td>
                <td><StatusBadge :value="vehicle.status" :dict="VEHICLE_STATUS" /></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="tms-card">
        <div class="tms-card-head">
          <h3>今日司机班次</h3>
          <span>连续驾驶与工时上限由派车校验</span>
        </div>
        <div class="tms-table-wrap">
          <table class="tms-table">
            <thead>
              <tr>
                <th>司机</th>
                <th>班次</th>
                <th>时间</th>
                <th>车辆</th>
                <th class="num">工时上限</th>
                <th>状态</th>
                <th class="right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="loading"><td colspan="7"><div class="tms-loading">班次加载中…</div></td></tr>
              <tr v-else-if="!shifts.length"><td colspan="7"><EmptyState title="今日暂无班次" icon="班" /></td></tr>
              <tr v-for="shift in shifts" v-else :key="shift.id">
                <td>
                  <strong>{{ shift.driverName }}</strong>
                  <span class="tms-cell-sub">准驾 {{ shift.driverLicenseType }} · 资格至 {{ dateText(shift.qualificationValidTo) }}</span>
                </td>
                <td>{{ shift.shiftType }}</td>
                <td>
                  <span>{{ timeText(shift.startAt) }}</span>
                  <span class="tms-cell-sub">至 {{ timeText(shift.endAt) }}</span>
                </td>
                <td>{{ vehicleOf(shift.vehicleId)?.vehicleNo || '—' }}</td>
                <td class="num">{{ durationText(shift.maxDrivingMinutes) }} / {{ durationText(shift.maxContinuousMinutes) }}</td>
                <td><StatusBadge :value="shift.status" :dict="SHIFT_STATUS" /></td>
                <td class="right">
                  <button
                    v-if="shift.status !== 'CLOSED'"
                    class="tms-link-btn"
                    type="button"
                    :disabled="busy"
                    @click="closeShift(shift)"
                  >收班</button>
                  <span v-else class="tms-muted">已收班</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>

    <ModalDialog
      v-if="dialog === 'optimize'"
      title="智能候选运力"
      subtitle="约束过滤 + 贪心评分；MVP 不做全局最优，可人工覆盖"
      width="880px"
      @close="dialog = ''"
    >
      <div v-if="optimizing" class="tms-loading">候选运力计算中…</div>
      <template v-else-if="optimizeResult">
        <div class="tms-candidate-list">
          <article v-for="candidate in optimizeResult.candidates" :key="candidate.vehicleId" class="tms-candidate">
            <div class="tms-candidate-score">
              <strong>{{ candidate.score }}</strong><span>评分</span>
            </div>
            <div class="tms-candidate-main">
              <strong>{{ candidate.vehicleNo }} · {{ VEHICLE_TYPE[candidate.vehicleType] || candidate.vehicleType }}</strong>
              <span>司机 {{ candidate.driverName }} · 装载率 {{ candidate.loadRate }}% · {{ km(candidate.plannedDistanceKm) }}</span>
              <em>预计成本 {{ candidate.estimatedCost }} 元 · 班次 {{ candidate.driverShiftId || '默认' }}</em>
              <div v-if="candidate.warnings?.length" class="tms-candidate-warn">
                {{ candidate.warnings.join(' / ') }}
              </div>
            </div>
            <button class="tms-btn small primary" type="button" @click="applyCandidate(candidate)">采用</button>
          </article>
          <EmptyState v-if="!optimizeResult.candidates.length" title="无满足约束的候选车辆" desc="请检查车辆载重、冷藏能力与司机班次。" icon="候" />
        </div>
        <div v-if="optimizeResult.rejected?.length" class="tms-rejected">
          <h4>被过滤车辆</h4>
          <div v-for="item in optimizeResult.rejected" :key="item.vehicleId" class="tms-rejected-row">
            <strong>{{ item.vehicleNo || item.vehicleId }}</strong>
            <span>{{ item.reasonCode }}</span>
            <em>{{ item.reason }}</em>
          </div>
        </div>
      </template>
      <template #footer>
        <button class="tms-btn" type="button" @click="dialog = ''">关闭</button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'create'"
      title="生成派车单"
      subtitle="派车单生成后订单进入已派车，车辆/司机在指派后回写 SCM 运单"
      width="720px"
      :busy="busy"
      @close="dialog = ''"
    >
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>派车日期</span>
          <input v-model="createForm.dispatchDate" type="date" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>路线模式</span>
          <select v-model="createForm.routeMode" class="tms-select">
            <option value="SINGLE">单点</option>
            <option value="MULTI_STOP">多点</option>
          </select>
        </label>
        <label class="tms-field">
          <span>运输开始</span>
          <input v-model="createForm.windowStart" type="datetime-local" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>运输结束</span>
          <input v-model="createForm.windowEnd" type="datetime-local" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>车辆（可稍后指派）</span>
          <select v-model="createForm.vehicleId" class="tms-select">
            <option value="">稍后指派</option>
            <option v-for="vehicle in assignVehicles" :key="vehicle.id" :value="vehicle.id">
              {{ vehicle.vehicleNo }} · {{ VEHICLE_TYPE[vehicle.vehicleType] || vehicle.vehicleType }}
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>司机（可稍后指派）</span>
          <select v-model="createForm.driverId" class="tms-select">
            <option value="">稍后指派</option>
            <option v-for="driver in meta.drivers" :key="driver.id" :value="driver.id">
              {{ driver.name }} · {{ driver.licenseType }}
            </option>
          </select>
        </label>
      </div>
      <div class="tms-selection-bar" style="margin-top: 14px;">
        <div>
          <span>订单 {{ createForm.orderIds.length }} 张</span>
          <span>{{ weight(selectedSummary.weight) }}</span>
          <span>{{ volume(selectedSummary.volume) }}</span>
        </div>
      </div>
      <label class="tms-field" style="margin-top: 12px;">
        <span>备注</span>
        <input v-model.trim="createForm.remark" class="tms-input" placeholder="装车要求、时效说明等" />
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doCreateDispatch">
          {{ busy ? '生成中…' : '生成派车单' }}
        </button>
      </template>
    </ModalDialog>

    <ModalDialog
      v-if="dialog === 'detail'"
      :title="detail?.dispatch ? `派车单 ${detail.dispatch.dispatchNo}` : '派车单详情'"
      subtitle="车辆与司机为 SCM 运单的执行快照，运单主数据仍归 SCM-04"
      width="980px"
      @close="dialog = ''"
    >
      <div v-if="detailLoading" class="tms-loading">派车单详情加载中…</div>
      <template v-else-if="detail">
        <div class="tms-detail-head">
          <div>
            <div class="tms-detail-title">
              <h3>{{ detail.dispatch.vehicleNo || '待指派车辆' }} · {{ detail.dispatch.driverName || '待指派司机' }}</h3>
              <StatusBadge :value="detail.dispatch.status" :dict="DISPATCH_STATUS" />
            </div>
            <p class="tms-muted">
              {{ siteName(detail.dispatch.siteId) }} · {{ dateText(detail.dispatch.dispatchDate) }} ·
              {{ detail.dispatch.routeMode === 'MULTI_STOP' ? '多点运输' : '单点运输' }} ·
              改派 {{ detail.dispatch.reassignCount }} 次
            </p>
          </div>
          <div class="tms-detail-actions">
            <button
              v-if="actionStates.assign.visible"
              class="tms-btn small"
              type="button"
              :disabled="!actionStates.assign.allowed || busy"
              :title="actionStates.assign.reason"
              @click="openAssign"
            >{{ detail.dispatch.vehicleId ? '调整指派' : '指派车辆' }}</button>
            <button
              v-if="actionStates.reassign.visible"
              class="tms-btn small"
              type="button"
              :disabled="!actionStates.reassign.allowed || busy"
              :title="actionStates.reassign.reason"
              @click="openReassign"
            >改派</button>
            <button
              v-if="actionStates.start.visible"
              class="tms-btn small primary"
              type="button"
              :disabled="!actionStates.start.allowed || busy"
              :title="actionStates.start.reason"
              @click="openStart"
            >出车</button>
            <button
              v-if="actionStates.complete.visible"
              class="tms-btn small primary"
              type="button"
              :disabled="!actionStates.complete.allowed || busy"
              :title="actionStates.complete.reason"
              @click="openComplete"
            >回场完结</button>
            <button
              v-if="['COMPLETED', 'IN_PROGRESS'].includes(detail.dispatch.status)"
              class="tms-btn small"
              type="button"
              :disabled="busy"
              @click="openAdjust"
            >里程调整</button>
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
          <div class="tms-info-card"><span>车辆</span><strong>{{ detail.dispatch.vehicleNo || '—' }}</strong></div>
          <div class="tms-info-card"><span>司机</span><strong>{{ detail.dispatch.driverName || '—' }}</strong></div>
          <div class="tms-info-card"><span>装载重量</span><strong>{{ weight(detail.dispatch.loadWeight) }}</strong></div>
          <div class="tms-info-card"><span>装载率</span><strong>{{ percent(detail.dispatch.loadRate, 0, false) }}</strong></div>
          <div class="tms-info-card"><span>计划 / 实际里程</span><strong>{{ km(detail.dispatch.plannedDistanceKm) }} / {{ km(detail.dispatch.actualDistanceKm) }}</strong></div>
          <div class="tms-info-card"><span>运输窗口</span><strong>{{ timeText(detail.dispatch.windowStart) }}</strong></div>
        </div>

        <div class="tms-detail-columns">
          <div class="tms-detail-main">
            <section class="tms-sub-card">
              <header><h4>路线与节点</h4><span>{{ detail.route?.stops?.length || 0 }} 个停靠点</span></header>
              <div class="tms-stop-list">
                <div v-for="stop in detail.route?.stops || []" :key="stop.id" class="tms-stop">
                  <span class="tms-stop-seq">{{ stop.seq }}</span>
                  <div>
                    <strong>{{ stop.stopType === 'PICKUP' ? '提货' : stop.stopType === 'DELIVERY' ? '交付' : stop.stopType }}</strong>
                    <span>{{ stop.city }} · {{ stop.address }}</span>
                    <em>计划 {{ timeText(stop.plannedArriveAt) }}<template v-if="stop.actualArriveAt"> · 实际 {{ timeText(stop.actualArriveAt) }}</template></em>
                  </div>
                </div>
              </div>
            </section>

            <section class="tms-sub-card">
              <header><h4>承运订单与 SCM 运单</h4><span>唯一运单引用</span></header>
              <div class="tms-table-wrap">
                <table class="tms-table compact">
                  <thead>
                    <tr><th>订单</th><th>SCM 运单</th><th class="num">重量</th><th class="num">件数</th><th>回写</th></tr>
                  </thead>
                  <tbody>
                    <tr v-for="line in detail.lines" :key="line.id">
                      <td><strong class="tms-cell-no">{{ line.orderNo }}</strong></td>
                      <td>{{ line.shipmentNo || '—' }}</td>
                      <td class="num">{{ weight(line.weight) }}</td>
                      <td class="num">{{ line.packageCount }}</td>
                      <td>
                        <span :class="syncedOf(line) ? 'tms-ok-text' : 'tms-warn-text'">
                          {{ syncedOf(line) ? '已同步' : '待同步' }}
                        </span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </section>

            <section class="tms-sub-card">
              <header><h4>运输分段</h4><span>多段运输按支线拆段</span></header>
              <div class="tms-segment-list">
                <div v-for="segment in detail.segments || []" :key="segment.id" class="tms-segment">
                  <strong>{{ segment.segmentType }} · {{ segment.transportMode }}</strong>
                  <span>{{ vehicleOf(segment.vehicleId)?.vehicleNo || segment.vehicleId || '待指派' }} · {{ km(segment.distanceKm) }}</span>
                  <em>{{ segment.status }}</em>
                </div>
                <p v-if="!detail.segments?.length" class="tms-muted">未拆分运输分段。</p>
              </div>
            </section>
          </div>

          <aside class="tms-detail-side">
            <section class="tms-sub-card">
              <header><h4>改派日志</h4></header>
              <ul class="tms-timeline">
                <li v-for="(log, index) in detail.reassignLog || []" :key="index">
                  <i aria-hidden="true"></i>
                  <div>
                    <strong>{{ log.fromVehicleNo || '—' }} → {{ log.toVehicleNo || '—' }}</strong>
                    <span>{{ timeText(log.at) }} · {{ log.operator }}</span>
                    <p>{{ log.reason }}</p>
                  </div>
                </li>
                <li v-if="!detail.reassignLog?.length" class="empty">未发生改派</li>
              </ul>
            </section>

            <section class="tms-sub-card">
              <header><h4>时效与损耗</h4></header>
              <dl class="tms-kv">
                <div><dt>出车时间</dt><dd>{{ timeText(detail.dispatch.tripStartedAt) }}</dd></div>
                <div><dt>回场时间</dt><dd>{{ timeText(detail.dispatch.tripCompletedAt) }}</dd></div>
                <div><dt>驾驶 / 怠速</dt><dd>{{ durationText(detail.dispatch.drivingMinutes) }} / {{ durationText(detail.dispatch.idleMinutes) }}</dd></div>
                <div><dt>等待时长</dt><dd>{{ durationText(detail.dispatch.waitingMinutes) }}</dd></div>
                <div><dt>备注</dt><dd>{{ detail.dispatch.remark || '—' }}</dd></div>
              </dl>
            </section>

            <button class="tms-btn" type="button" @click="go('tracking', 'monitor')">查看轨迹与温控</button>
          </aside>
        </div>
      </template>
      <template #footer>
        <button class="tms-btn" type="button" @click="dialog = ''">关闭</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'assign'" title="指派车辆与司机" width="640px" :busy="busy" @close="dialog = 'detail'">
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>车辆</span>
          <select v-model="assignForm.vehicleId" class="tms-select">
            <option value="">请选择车辆</option>
            <option v-for="vehicle in assignVehicles" :key="vehicle.id" :value="vehicle.id">
              {{ vehicle.vehicleNo }} · {{ VEHICLE_TYPE[vehicle.vehicleType] || vehicle.vehicleType }} · {{ vehicle.status }}
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>司机</span>
          <select v-model="assignForm.driverId" class="tms-select">
            <option value="">请选择司机</option>
            <option v-for="driver in meta.drivers" :key="driver.id" :value="driver.id">
              {{ driver.name }} · {{ driver.licenseType }}
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>司机班次</span>
          <select v-model="assignForm.driverShiftId" class="tms-select">
            <option value="">不指定班次</option>
            <option v-for="shift in assignShifts" :key="shift.id" :value="shift.id">
              {{ shift.driverName }} · {{ timeOfDay(shift.startAt) }}-{{ timeOfDay(shift.endAt) }}
            </option>
          </select>
        </label>
        <label class="tms-field checkbox-field">
          <span>越权放行</span>
          <label class="tms-check"><input v-model="assignForm.override" type="checkbox" />班次/工时越权</label>
        </label>
        <label class="tms-field">
          <span>运输开始</span>
          <input v-model="assignForm.windowStart" type="datetime-local" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>运输结束</span>
          <input v-model="assignForm.windowEnd" type="datetime-local" class="tms-input" />
        </label>
      </div>
      <label v-if="assignForm.override" class="tms-field" style="margin-top: 12px;">
        <span>越权原因</span>
        <input v-model.trim="assignForm.overrideReason" class="tms-input" />
      </label>
      <p class="tms-hint">温控订单仅允许冷藏车；班次校验失败时需车队长越权放行并留痕。</p>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doAssign">确认指派</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'reassign'" title="改派车辆/司机" width="620px" :busy="busy" @close="dialog = 'detail'">
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>新车辆</span>
          <select v-model="reassignForm.newVehicleId" class="tms-select">
            <option v-for="vehicle in assignVehicles" :key="vehicle.id" :value="vehicle.id">
              {{ vehicle.vehicleNo }} · {{ vehicle.status }}
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>新司机</span>
          <select v-model="reassignForm.newDriverId" class="tms-select">
            <option v-for="driver in meta.drivers" :key="driver.id" :value="driver.id">{{ driver.name }}</option>
          </select>
        </label>
      </div>
      <label class="tms-field" style="margin-top: 12px;">
        <span>改派原因</span>
        <input v-model.trim="reassignForm.reason" class="tms-input" placeholder="必填，写入改派日志" />
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy || !reassignForm.reason.trim()" @click="doReassign">确认改派</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'start'" title="确认出车" width="520px" :busy="busy" @close="dialog = 'detail'">
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>出车里程 (km)</span>
          <input v-model.number="startForm.startOdometerKm" type="number" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>出车时间</span>
          <input v-model="startForm.startedAt" type="datetime-local" class="tms-input" />
        </label>
      </div>
      <p class="tms-hint">出车后订单进入在途，SCM 运单状态同步为 DEPARTED。</p>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doStart">确认出车</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'complete'" title="回场完结" width="560px" :busy="busy" @close="dialog = 'detail'">
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>回场里程 (km)</span>
          <input v-model.number="completeForm.endOdometerKm" type="number" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>回场时间</span>
          <input v-model="completeForm.completedAt" type="datetime-local" class="tms-input" />
        </label>
        <label class="tms-field">
          <span>等待时长 (分钟)</span>
          <input v-model.number="completeForm.waitingMinutes" type="number" class="tms-input" />
        </label>
        <label class="tms-field checkbox-field">
          <span>货损</span>
          <label class="tms-check"><input v-model="completeForm.goodsDamage" type="checkbox" />发生货损</label>
        </label>
      </div>
      <p class="tms-hint">完结后派车单与承运订单同步签收，可进入运费计费。</p>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doComplete">确认完结</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'cancel'" title="取消派车单" width="520px" :busy="busy" @close="dialog = 'detail'">
      <label class="tms-field">
        <span>取消原因</span>
        <textarea v-model.trim="cancelForm.reason" class="tms-input" rows="3"></textarea>
      </label>
      <p class="tms-hint">取消后订单回到已确认状态，车辆释放，SCM 运单车辆/司机快照清空。</p>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn danger" type="button" :disabled="busy || !cancelForm.reason.trim()" @click="doCancel">确认取消</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'adjust'" title="里程与时长调整" width="560px" :busy="busy" @close="dialog = 'detail'">
      <div class="tms-form-grid cols-3">
        <label class="tms-field"><span>实际里程 km</span><input v-model.number="adjustForm.actualDistanceKm" type="number" class="tms-input" /></label>
        <label class="tms-field"><span>驾驶分钟</span><input v-model.number="adjustForm.drivingMinutes" type="number" class="tms-input" /></label>
        <label class="tms-field"><span>等待分钟</span><input v-model.number="adjustForm.waitingMinutes" type="number" class="tms-input" /></label>
      </div>
      <label class="tms-field" style="margin-top: 12px;">
        <span>调整原因</span>
        <input v-model.trim="adjustForm.reason" class="tms-input" />
      </label>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = 'detail'">返回</button>
        <button class="tms-btn primary" type="button" :disabled="busy || !adjustForm.reason.trim()" @click="doAdjust">保存调整</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'vehicle'" title="车辆建档" width="720px" :busy="busy" @close="dialog = ''">
      <div class="tms-form-grid cols-3">
        <label class="tms-field"><span>车牌号</span><input v-model.trim="vehicleForm.vehicleNo" class="tms-input" placeholder="沪A·T0000" /></label>
        <label class="tms-field">
          <span>车型</span>
          <select v-model="vehicleForm.vehicleType" class="tms-select">
            <option v-for="(text, value) in VEHICLE_TYPE" :key="value" :value="value">{{ text }}</option>
          </select>
        </label>
        <label class="tms-field">
          <span>所属网点</span>
          <select v-model="vehicleForm.siteId" class="tms-select">
            <option v-for="site in meta.sites" :key="site.id" :value="site.id">{{ site.name }}</option>
          </select>
        </label>
        <label class="tms-field"><span>额定载重 kg</span><input v-model.number="vehicleForm.ratedWeightKg" type="number" class="tms-input" /></label>
        <label class="tms-field"><span>额定容积 m³</span><input v-model.number="vehicleForm.ratedVolumeM3" type="number" class="tms-input" /></label>
        <label class="tms-field"><span>最大装载率 %</span><input v-model.number="vehicleForm.maxLoadRate" type="number" class="tms-input" /></label>
        <label class="tms-field checkbox-field">
          <span>冷藏车</span>
          <label class="tms-check"><input v-model="vehicleForm.isRefrigerated" type="checkbox" />是</label>
        </label>
        <label v-if="vehicleForm.isRefrigerated" class="tms-field"><span>温度下限</span><input v-model.number="vehicleForm.tempMinC" type="number" class="tms-input" /></label>
        <label v-if="vehicleForm.isRefrigerated" class="tms-field"><span>温度上限</span><input v-model.number="vehicleForm.tempMaxC" type="number" class="tms-input" /></label>
        <label class="tms-field">
          <span>归属</span>
          <select v-model="vehicleForm.ownerType" class="tms-select">
            <option value="SELF">自有</option>
            <option value="OUTSOURCED">外协</option>
          </select>
        </label>
        <label class="tms-field">
          <span>承运商</span>
          <select v-model="vehicleForm.carrierId" class="tms-select">
            <option value="">不关联</option>
            <option v-for="carrier in meta.carriers" :key="carrier.id" :value="carrier.id">{{ carrier.name }}</option>
          </select>
        </label>
        <label class="tms-field"><span>JT808 终端号</span><input v-model.trim="vehicleForm.deviceId" class="tms-input" /></label>
        <label class="tms-field"><span>下次维保</span><input v-model="vehicleForm.nextMaintenanceAt" type="date" class="tms-input" /></label>
      </div>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doCreateVehicle">保存车辆</button>
      </template>
    </ModalDialog>

    <ModalDialog v-if="dialog === 'shift'" title="新建司机班次" width="620px" :busy="busy" @close="dialog = ''">
      <div class="tms-form-grid cols-2">
        <label class="tms-field">
          <span>司机</span>
          <select v-model="shiftForm.driverId" class="tms-select" @change="applyDriverLicense">
            <option v-for="driver in meta.drivers" :key="driver.id" :value="driver.id">
              {{ driver.name }}<template v-if="driver.licenseClass"> · 准驾 {{ driver.licenseClass }}</template>
            </option>
          </select>
        </label>
        <label class="tms-field">
          <span>车辆</span>
          <select v-model="shiftForm.vehicleId" class="tms-select">
            <option value="">不绑定</option>
            <option v-for="vehicle in vehicles" :key="vehicle.id" :value="vehicle.id">{{ vehicle.vehicleNo }}</option>
          </select>
        </label>
        <label class="tms-field">
          <span>准驾车型</span>
          <select v-model="shiftForm.driverLicenseType" class="tms-select">
            <option value="">未登记（按宽松策略放行）</option>
            <option v-for="item in LICENSE_CLASSES" :key="item" :value="item">{{ item }}</option>
          </select>
        </label>
        <label class="tms-field">
          <span>驾驶证/资格有效期</span>
          <input v-model="shiftForm.qualificationValidTo" type="date" class="tms-input" />
        </label>
        <label class="tms-field"><span>班次日期</span><input v-model="shiftForm.shiftDate" type="date" class="tms-input" /></label>
        <label class="tms-field">
          <span>班次类型</span>
          <select v-model="shiftForm.shiftType" class="tms-select">
            <option value="DAY">白班</option>
            <option value="NIGHT">夜班</option>
            <option value="LONG_HAUL">长途</option>
          </select>
        </label>
        <label class="tms-field"><span>开始</span><input v-model="shiftForm.startAt" type="datetime-local" class="tms-input" /></label>
        <label class="tms-field"><span>结束</span><input v-model="shiftForm.endAt" type="datetime-local" class="tms-input" /></label>
        <label class="tms-field"><span>工时上限 (分钟)</span><input v-model.number="shiftForm.maxDrivingMinutes" type="number" class="tms-input" /></label>
        <label class="tms-field"><span>连续驾驶上限</span><input v-model.number="shiftForm.maxContinuousMinutes" type="number" class="tms-input" /></label>
      </div>
      <template #footer>
        <button class="tms-btn" type="button" :disabled="busy" @click="dialog = ''">取消</button>
        <button class="tms-btn primary" type="button" :disabled="busy" @click="doCreateShift">保存班次</button>
      </template>
    </ModalDialog>
  </section>
</template>
