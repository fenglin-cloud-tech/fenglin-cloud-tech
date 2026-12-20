<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusState from '../StatusState.vue'
import FacilitySpaceView from './FacilitySpaceView.vue'
import FacilityBookingView from './FacilityBookingView.vue'
import FacilityAccessView from './FacilityAccessView.vue'
import FacilityVisitorView from './FacilityVisitorView.vue'
import FacilityEnergyView from './FacilityEnergyView.vue'
import FacilityWorkOrderView from './FacilityWorkOrderView.vue'
import SeatAssignDialog from './SeatAssignDialog.vue'
import BookingDialog from './BookingDialog.vue'
import VisitorDialog from './VisitorDialog.vue'
import MeterReadingDialog from './MeterReadingDialog.vue'
import WorkOrderDialog from './WorkOrderDialog.vue'
import { visibleFacilityViews, facilityWriteState, facilityBookState, visitorWriteState, visitorApproveState } from '../../permissions'
import { compactCurrency, percent, today } from '../../format'

const props = defineProps({
  client: { type: Object, required: true },
  can: { type: Function, default: () => false },
  permissions: { type: Array, default: () => [] },
  refreshToken: { type: Number, default: 0 },
  userName: { type: String, default: '' }
})

const emit = defineEmits(['notify'])

function readParam(key) {
  if (typeof window === 'undefined') {
    return ''
  }
  try {
    return new URLSearchParams(window.location.search).get(key) || ''
  } catch {
    return ''
  }
}

const views = computed(() => visibleFacilityViews(props.permissions))

const initialView = readParam('facility')
const active = ref(
  views.value.some(item => item.key === initialView) ? initialView : views.value[0]?.key || 'space'
)

watch(views, list => {
  if (list.length && !list.some(item => item.key === active.value)) {
    active.value = list[0].key
  }
})

const bookingDate = ref(readParam('date') || today())
const energyPeriod = ref('')

const data = reactive({
  overview: null,
  buildings: [],
  seats: [],
  rooms: [],
  bookings: [],
  accessPermissions: [],
  accessRecords: [],
  visitors: [],
  meters: [],
  allocations: { period: '', items: [], totalAmount: 0, totalUsage: 0 },
  workOrders: []
})

const loading = reactive({
  overview: false,
  space: false,
  booking: false,
  access: false,
  visitor: false,
  energy: false,
  workOrder: false
})

const errors = reactive({
  overview: '',
  space: '',
  booking: '',
  access: '',
  visitor: '',
  energy: '',
  workOrder: ''
})

const facilityWrite = computed(() => facilityWriteState({ can: props.can }))
const facilityBook = computed(() => facilityBookState({ can: props.can }))
const visitorWrite = computed(() => visitorWriteState({ can: props.can }))
const visitorApprove = computed(() => visitorApproveState({ can: props.can }))
const canReadVisitors = computed(() => views.value.some(item => item.key === 'visitor'))

const seatDialog = reactive({ open: false, seat: null })
const bookingDialog = reactive({ open: false, defaults: {} })
const visitorDialogOpen = ref(false)
const meterDialog = reactive({ open: false, meter: null })
const workOrderDialogOpen = ref(false)

const visitorGates = ['张江 1F 访客通道', '虹桥 1F 访客通道', '北京 1F 访客通道']

const summary = computed(() => {
  const overview = data.overview
  if (!overview) {
    return []
  }
  return [
    {
      key: 'seat',
      label: '工位占用率',
      value: percent(overview.seats.occupancyRate),
      foot: `${overview.seats.occupied}/${overview.seats.total} 已分配 · 空闲 ${overview.seats.vacant}`
    },
    {
      key: 'meeting',
      label: '会议室冲突',
      value: overview.meeting.conflictCount,
      foot: `今日预约 ${overview.meeting.todayBookingCount} 场 · ${overview.meeting.roomCount} 间`
    },
    {
      key: 'visitor',
      label: '访客待审批',
      value: canReadVisitors.value ? overview.visitors.pending : '—',
      foot: canReadVisitors.value
        ? `在场 ${overview.visitors.onSite} · 今日预约 ${overview.visitors.total}`
        : '缺少 eam:visitor:read'
    },
    {
      key: 'access',
      label: '今日通行拒绝',
      value: overview.access.deniedCount,
      foot: `有效权限 ${overview.access.permissionCount} 项 · 记录 ${overview.access.todayRecordCount} 条`
    },
    {
      key: 'energy',
      label: '本期能耗分摊',
      value: compactCurrency(overview.energy.amount),
      foot: `${overview.energy.period} · ${overview.energy.meterCount} 个表计`
    },
    {
      key: 'workorder',
      label: '未结物业工单',
      value: overview.workOrders.active,
      foot: `待接单 ${overview.workOrders.pending} · 超时 ${overview.workOrders.overdue}`
    }
  ]
})

function notify(message) {
  emit('notify', message)
}

function setView(key) {
  if (!views.value.some(item => item.key === key)) {
    return
  }
  active.value = key
  try {
    const url = new URL(window.location.href)
    url.searchParams.set('facility', key)
    window.history.replaceState({}, '', url)
  } catch {
    // 忽略 history 不可用场景
  }
}

async function loadOverview() {
  loading.overview = true
  errors.overview = ''
  try {
    data.overview = await props.client.facilityOverview()
    if (!energyPeriod.value && data.overview?.energy?.period) {
      energyPeriod.value = data.overview.energy.period
    }
  } catch (e) {
    data.overview = null
    errors.overview = e.message || '设施总览加载失败'
  } finally {
    loading.overview = false
  }
}

async function loadSpace() {
  loading.space = true
  errors.space = ''
  try {
    const [buildings, seats] = await Promise.all([
      props.client.facilityBuildings(),
      props.client.facilitySeats({})
    ])
    data.buildings = buildings
    data.seats = seats.items
  } catch (e) {
    data.buildings = []
    data.seats = []
    errors.space = e.message || '空间与工位加载失败'
  } finally {
    loading.space = false
  }
}

async function loadBooking(date = bookingDate.value) {
  bookingDate.value = date
  loading.booking = true
  errors.booking = ''
  try {
    const [rooms, bookings] = await Promise.all([
      props.client.meetingRooms(),
      props.client.bookings({ date })
    ])
    data.rooms = rooms
    data.bookings = bookings.items
  } catch (e) {
    data.rooms = []
    data.bookings = []
    errors.booking = e.message || '会议室预约加载失败'
  } finally {
    loading.booking = false
  }
}

async function loadAccess() {
  loading.access = true
  errors.access = ''
  try {
    const [permissions, records] = await Promise.all([
      props.client.accessPermissions({}),
      props.client.accessRecords({})
    ])
    data.accessPermissions = permissions
    data.accessRecords = records
  } catch (e) {
    data.accessPermissions = []
    data.accessRecords = []
    errors.access = e.message || '门禁与通行加载失败'
  } finally {
    loading.access = false
  }
}

async function loadVisitors() {
  if (!canReadVisitors.value) {
    return
  }
  loading.visitor = true
  errors.visitor = ''
  try {
    data.visitors = await props.client.visitors({})
  } catch (e) {
    data.visitors = []
    errors.visitor = e.message || '访客数据加载失败'
  } finally {
    loading.visitor = false
  }
}

async function loadEnergy(period = energyPeriod.value) {
  loading.energy = true
  errors.energy = ''
  try {
    const [meters, allocations] = await Promise.all([
      props.client.energyMeters({}),
      props.client.energyAllocations(period)
    ])
    data.meters = meters
    data.allocations = allocations
    energyPeriod.value = allocations.period || period
  } catch (e) {
    data.meters = []
    data.allocations = { period, items: [], totalAmount: 0, totalUsage: 0 }
    errors.energy = e.message || '能耗与分摊加载失败'
  } finally {
    loading.energy = false
  }
}

async function loadWorkOrders() {
  loading.workOrder = true
  errors.workOrder = ''
  try {
    data.workOrders = await props.client.workOrders({})
  } catch (e) {
    data.workOrders = []
    errors.workOrder = e.message || '物业工单加载失败'
  } finally {
    loading.workOrder = false
  }
}

async function loadAll() {
  const tasks = [loadOverview()]
  if (views.value.some(item => item.key === 'space')) {
    tasks.push(loadSpace())
  }
  if (views.value.some(item => item.key === 'booking')) {
    tasks.push(loadBooking(bookingDate.value))
  }
  if (views.value.some(item => item.key === 'access')) {
    tasks.push(loadAccess())
  }
  if (views.value.some(item => item.key === 'visitor')) {
    tasks.push(loadVisitors())
  }
  if (views.value.some(item => item.key === 'energy')) {
    tasks.push(loadEnergy(energyPeriod.value))
  }
  if (views.value.some(item => item.key === 'workorder')) {
    tasks.push(loadWorkOrders())
  }
  await Promise.all(tasks)
}

function openAssign(seat) {
  seatDialog.seat = seat
  seatDialog.open = true
}

async function submitAssign(payload) {
  return props.client.assignSeat(seatDialog.seat.id, payload)
}

async function onSeatAssigned(seat) {
  seatDialog.open = false
  notify(`工位 ${seat?.code || ''} 已分配给 ${seat?.assignee || ''}`.trim())
  await Promise.all([loadSpace(), loadOverview()])
}

async function releaseSeat(seat) {
  try {
    const result = await props.client.releaseSeat(seat.id, { remark: '工位释放，转为空闲' })
    notify(`工位 ${result?.code || seat.code} 已释放`)
    await Promise.all([loadSpace(), loadOverview()])
  } catch (e) {
    notify(e.message || '工位释放失败')
  }
}

function openBooking() {
  bookingDialog.defaults = { date: bookingDate.value }
  bookingDialog.open = true
}

async function submitBooking(payload) {
  return props.client.createBooking(payload)
}

async function onBookingCreated(booking) {
  bookingDialog.open = false
  notify(`已将「${booking?.title || '会议'}」预约至 ${booking?.roomName || ''}`.trim())
  await Promise.all([loadBooking(booking?.date || bookingDate.value), loadOverview()])
}

async function cancelBooking(booking) {
  try {
    await props.client.cancelBooking(booking.id, { remark: '用户在日历中取消' })
    notify(`已取消「${booking.title}」`)
    await Promise.all([loadBooking(bookingDate.value), loadOverview()])
  } catch (e) {
    notify(e.message || '取消预约失败')
  }
}

function changeBookingDate(date) {
  if (date) {
    loadBooking(date)
  }
}

async function submitVisitor(payload) {
  return props.client.createVisitor({ ...payload, operator: props.userName || '前台' })
}

async function onVisitorCreated(visitor) {
  visitorDialogOpen.value = false
  notify(`访客「${visitor?.name || ''}」预约已登记，等待审批`)
  await Promise.all([loadVisitors(), loadOverview()])
}

async function onVisitorAction({ visitor, action }) {
  const labels = {
    approve: '审批通过',
    reject: '已驳回',
    'check-in': '已放行入场',
    'check-out': '已登记离场',
    cancel: '已取消'
  }
  try {
    await props.client.visitorAction(visitor.id, action, {
      approvedBy: props.userName || '访客审批人',
      remark: action === 'reject' ? '审批未通过' : action === 'cancel' ? '预约已取消' : ''
    })
    notify(`${visitor.name} ${labels[action] || '状态已更新'}`)
    await Promise.all([loadVisitors(), loadOverview()])
  } catch (e) {
    notify(e.message || '访客状态更新失败')
  }
}

function openMeter(meter) {
  meterDialog.meter = meter
  meterDialog.open = true
}

async function submitReading(payload) {
  return props.client.recordMeterReading(payload)
}

async function onReadingRecorded(meter) {
  meterDialog.open = false
  notify(`${meter?.name || '表计'} 抄表完成，本期用量 ${meter?.periodUsage ?? 0} ${meter?.unit || ''}`)
  await Promise.all([loadEnergy(energyPeriod.value), loadOverview()])
}

async function runAllocation() {
  try {
    const result = await props.client.runAllocation({ period: energyPeriod.value })
    data.allocations = result
    notify(`${result?.period || energyPeriod.value} 能耗分摊已重新计算`)
    await loadOverview()
  } catch (e) {
    notify(e.message || '执行分摊失败')
  }
}

async function submitWorkOrder(payload) {
  return props.client.createWorkOrder({
    ...payload,
    reporter: payload.reporter || props.userName || '当前用户'
  })
}

async function onWorkOrderCreated(order) {
  workOrderDialogOpen.value = false
  notify(`物业工单 ${order?.no || ''} 已创建`)
  await Promise.all([loadWorkOrders(), loadOverview()])
}

async function onWorkOrderAction({ order, action }) {
  try {
    await props.client.workOrderAction(
      order.id,
      action,
      action === 'accept' ? { assignee: '物业班组' } : { remark: '现场处理完成' }
    )
    notify(`${order.no} ${action === 'accept' ? '已接单' : '已标记完成'}`)
    await Promise.all([loadWorkOrders(), loadOverview()])
  } catch (e) {
    notify(e.message || '工单操作失败')
  }
}

onMounted(loadAll)

watch(
  () => props.refreshToken,
  () => loadAll()
)
</script>

<template>
  <div class="eam-facility">
    <div v-if="summary.length" class="eam-facility-summary">
      <article v-for="item in summary" :key="item.key" class="eam-facility-stat">
        <span class="eam-facility-stat-label">{{ item.label }}</span>
        <strong class="eam-facility-stat-value eam-num">{{ item.value }}</strong>
        <span class="eam-facility-stat-foot">{{ item.foot }}</span>
      </article>
    </div>
    <StatusState
      v-else-if="errors.overview"
      state="error"
      title="设施总览加载失败"
      :description="errors.overview"
      @retry="loadOverview"
    />

    <nav class="eam-facility-tabs" aria-label="设施与空间子视图">
      <button
        v-for="view in views"
        :key="view.key"
        class="eam-facility-tab"
        :class="{ active: active === view.key }"
        type="button"
        @click="setView(view.key)"
      >
        <span class="eam-facility-tab-icon" aria-hidden="true">{{ view.icon }}</span>
        {{ view.label }}
      </button>
    </nav>

    <div v-if="!facilityWrite.visible" class="eam-inline-note" style="margin-bottom: 12px;">
      <span aria-hidden="true">◆</span>
      <span>{{ facilityWrite.reason }}：工位分配、能耗抄表与物业工单操作已禁用，当前仅可查看。</span>
    </div>
    <div v-if="!facilityBook.visible" class="eam-inline-note" style="margin-bottom: 12px;">
      <span aria-hidden="true">◆</span>
      <span>{{ facilityBook.reason }}：会议室预约与取消预约已禁用，当前仅可查看。</span>
    </div>
    <div v-if="!canReadVisitors" class="eam-inline-note" style="margin-bottom: 12px;">
      <span aria-hidden="true">◆</span>
      <span>缺少权限 eam:visitor:read：访客管理页签已隐藏，访客预约与通行记录不可见。</span>
    </div>

    <FacilitySpaceView
      v-if="active === 'space'"
      :buildings="data.buildings"
      :seats="data.seats"
      :loading="loading.space"
      :error="errors.space"
      :can="can"
      @assign="openAssign"
      @release="releaseSeat"
      @retry="loadSpace"
    />

    <FacilityBookingView
      v-else-if="active === 'booking'"
      :rooms="data.rooms"
      :bookings="data.bookings"
      :date="bookingDate"
      :loading="loading.booking"
      :error="errors.booking"
      :write-state="facilityBook"
      @change-date="changeBookingDate"
      @create="openBooking"
      @cancel="cancelBooking"
      @retry="loadBooking(bookingDate)"
    />

    <FacilityAccessView
      v-else-if="active === 'access'"
      :permissions="data.accessPermissions"
      :records="data.accessRecords"
      :loading="loading.access"
      :error="errors.access"
      @retry="loadAccess"
    />

    <FacilityVisitorView
      v-else-if="active === 'visitor'"
      :visitors="data.visitors"
      :loading="loading.visitor"
      :error="errors.visitor"
      :can="can"
      :write-state="visitorWrite"
      :approve-state="visitorApprove"
      @create="visitorDialogOpen = true"
      @action="onVisitorAction"
      @retry="loadVisitors"
    />

    <FacilityEnergyView
      v-else-if="active === 'energy'"
      :meters="data.meters"
      :allocations="data.allocations"
      :period="energyPeriod"
      :loading="loading.energy"
      :error="errors.energy"
      :write-state="facilityWrite"
      @read="openMeter"
      @allocate="runAllocation"
      @change-period="loadEnergy"
      @retry="loadEnergy(energyPeriod)"
    />

    <FacilityWorkOrderView
      v-else-if="active === 'workorder'"
      :orders="data.workOrders"
      :buildings="data.buildings"
      :loading="loading.workOrder"
      :error="errors.workOrder"
      :write-state="facilityWrite"
      @create="workOrderDialogOpen = true"
      @action="onWorkOrderAction"
      @retry="loadWorkOrders"
    />

    <SeatAssignDialog
      v-if="seatDialog.open && seatDialog.seat"
      :seat="seatDialog.seat"
      :submit-handler="submitAssign"
      @close="seatDialog.open = false"
      @submitted="onSeatAssigned"
    />

    <BookingDialog
      v-if="bookingDialog.open"
      :rooms="data.rooms"
      :bookings="data.bookings"
      :defaults="bookingDialog.defaults"
      :submit-handler="submitBooking"
      @close="bookingDialog.open = false"
      @submitted="onBookingCreated"
    />

    <VisitorDialog
      v-if="visitorDialogOpen"
      :gates="visitorGates"
      :submit-handler="submitVisitor"
      @close="visitorDialogOpen = false"
      @submitted="onVisitorCreated"
    />

    <MeterReadingDialog
      v-if="meterDialog.open && meterDialog.meter"
      :meter="meterDialog.meter"
      :submit-handler="submitReading"
      @close="meterDialog.open = false"
      @submitted="onReadingRecorded"
    />

    <WorkOrderDialog
      v-if="workOrderDialogOpen"
      :buildings="data.buildings"
      :defaults="{ reporter: userName }"
      :submit-handler="submitWorkOrder"
      @close="workOrderDialogOpen = false"
      @submitted="onWorkOrderCreated"
    />
  </div>
</template>
