<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import StatusState from './StatusState.vue'
import VehicleModule from './admin/VehicleModule.vue'
import SupplyModule from './admin/SupplyModule.vue'
import MealModule from './admin/MealModule.vue'
import DormModule from './admin/DormModule.vue'
import ExpenseModule from './admin/ExpenseModule.vue'
import ServiceDeskModule from './admin/ServiceDeskModule.vue'
import { ADMIN_SECTIONS } from '../constants'
import { adminAbilities } from '../permissions'
import { addDays, todayISO, weekDates } from '../format'

const props = defineProps({
  client: { type: Object, required: true },
  permissions: { type: Array, default: () => [] },
  userName: { type: String, default: '' },
  employeeId: { type: String, default: '' }
})

const emit = defineEmits(['notify'])

const abilities = computed(() => adminAbilities(props.permissions))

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

function errorText(error, fallback) {
  return error?.message || fallback
}

const initialSection = ADMIN_SECTIONS.some(item => item.key === readParam('section'))
  ? readParam('section')
  : 'vehicle'
const section = ref(initialSection)

const blocks = reactive({
  vehicle: {
    items: [], vehicles: [], loading: false, error: '', loaded: false,
    filters: { status: 'ALL', keyword: '' }
  },
  supply: {
    items: [], requests: [], loading: false, error: '', loaded: false,
    filters: { status: 'ALL', category: 'ALL', keyword: '' }
  },
  meal: {
    menus: [], orders: [], date: '', weekStart: weekDates(todayISO())[0],
    loading: false, error: '', loaded: false
  },
  dorm: {
    rooms: [], assignments: [], loading: false, error: '', loaded: false,
    filter: 'ALL'
  },
  expense: {
    items: [], loading: false, error: '', loaded: false,
    filters: { status: 'ALL', category: 'ALL', keyword: '' }
  },
  desk: {
    catalog: [], tickets: [], loading: false, error: '', loaded: false,
    filters: { status: 'ALL', keyword: '' }
  }
})

const action = reactive({ loading: false, error: '', notice: '' })

const counts = computed(() => ({
  vehicle: blocks.vehicle.loaded
    ? blocks.vehicle.items.filter(item => item.status === 'PENDING' || item.status === 'APPROVED').length : null,
  supply: blocks.supply.loaded
    ? blocks.supply.requests.filter(item => item.status === 'PENDING').length : null,
  meal: blocks.meal.loaded
    ? blocks.meal.orders.filter(item => item.status === 'RESERVED').length : null,
  dorm: blocks.dorm.loaded
    ? blocks.dorm.assignments.filter(item => item.status === 'ACTIVE').length : null,
  expense: blocks.expense.loaded
    ? blocks.expense.items.filter(item => item.status === 'PENDING').length : null,
  desk: blocks.desk.loaded
    ? blocks.desk.tickets.filter(item => ['OPEN', 'ASSIGNED'].includes(item.status)).length : null
}))

function clearAction() {
  action.error = ''
  action.notice = ''
}

async function loadVehicle(force = false) {
  const block = blocks.vehicle
  if (block.loaded && !force) {
    return
  }
  block.loading = true
  block.error = ''
  try {
    const [vehicles, page] = await Promise.all([
      props.client.adminVehicles(),
      props.client.adminVehicleRequests({ ...block.filters, page: 1, size: 100 })
    ])
    block.vehicles = vehicles
    block.items = page.items
    block.loaded = true
  } catch (error) {
    block.items = []
    block.error = errorText(error, '用车申请加载失败')
  } finally {
    block.loading = false
  }
}

async function loadSupply(force = false) {
  const block = blocks.supply
  if (block.loaded && !force) {
    return
  }
  block.loading = true
  block.error = ''
  try {
    const [items, page] = await Promise.all([
      props.client.adminSupplyItems({ category: block.filters.category, keyword: block.filters.keyword }),
      props.client.adminSupplyRequests({ ...block.filters, page: 1, size: 100 })
    ])
    block.items = items
    block.requests = page.items
    block.loaded = true
  } catch (error) {
    block.items = []
    block.requests = []
    block.error = errorText(error, '办公用品数据加载失败')
  } finally {
    block.loading = false
  }
}

async function loadMeal(force = false, selectDate = '') {
  const block = blocks.meal
  if (block.loaded && !force && !selectDate) {
    return
  }
  block.loading = true
  block.error = ''
  try {
    const days = weekDates(block.weekStart)
    const menus = await props.client.adminMealMenus({ from: days[0], to: days[6] })
    block.menus = menus
    const target = selectDate
      || (menus.some(item => item.date === block.date) ? block.date : '')
      || (menus.some(item => item.date === todayISO()) ? todayISO() : menus[0]?.date || todayISO())
    block.date = target
    const orders = await props.client.adminMealOrders({ date: target, status: 'ALL' })
    block.orders = orders.items
    block.loaded = true
  } catch (error) {
    block.menus = []
    block.orders = []
    block.error = errorText(error, '食堂订餐数据加载失败')
  } finally {
    block.loading = false
  }
}

async function loadDorm(force = false) {
  const block = blocks.dorm
  if (block.loaded && !force) {
    return
  }
  block.loading = true
  block.error = ''
  try {
    const [rooms, page] = await Promise.all([
      props.client.adminDormRooms(),
      props.client.adminDormAssignments({ status: block.filter, page: 1, size: 100 })
    ])
    block.rooms = rooms
    block.assignments = page.items
    block.loaded = true
  } catch (error) {
    block.rooms = []
    block.assignments = []
    block.error = errorText(error, '宿舍数据加载失败')
  } finally {
    block.loading = false
  }
}

async function loadExpense(force = false) {
  const block = blocks.expense
  if (block.loaded && !force) {
    return
  }
  block.loading = true
  block.error = ''
  try {
    const page = await props.client.adminExpenses({ ...block.filters, page: 1, size: 100 })
    block.items = page.items
    block.loaded = true
  } catch (error) {
    block.items = []
    block.error = errorText(error, '行政费用加载失败')
  } finally {
    block.loading = false
  }
}

async function loadDesk(force = false) {
  const block = blocks.desk
  if (block.loaded && !force) {
    return
  }
  block.loading = true
  block.error = ''
  try {
    const [catalog, page] = await Promise.all([
      props.client.adminServiceCatalog(),
      props.client.adminServiceTickets({ ...block.filters, page: 1, size: 100 })
    ])
    block.catalog = catalog
    block.tickets = page.items
    block.loaded = true
  } catch (error) {
    block.catalog = []
    block.tickets = []
    block.error = errorText(error, '行政服务台加载失败')
  } finally {
    block.loading = false
  }
}

function loadSection(key = section.value, force = false, extra = '') {
  if (key === 'vehicle') {
    return loadVehicle(force)
  }
  if (key === 'supply') {
    return loadSupply(force)
  }
  if (key === 'meal') {
    return loadMeal(force, extra)
  }
  if (key === 'dorm') {
    return loadDorm(force)
  }
  if (key === 'expense') {
    return loadExpense(force)
  }
  if (key === 'desk') {
    return loadDesk(force)
  }
  return Promise.resolve()
}

function syncUrl(key) {
  try {
    const url = new URL(window.location.href)
    url.searchParams.set('tab', 'admin')
    url.searchParams.set('section', key)
    window.history.replaceState({}, '', url)
  } catch {
    // 独立预览或受限环境下忽略地址同步
  }
}

function switchSection(key) {
  if (section.value === key) {
    return
  }
  section.value = key
  clearAction()
  syncUrl(key)
  loadSection(key)
}

async function runAction(key, task, successText) {
  action.loading = true
  clearAction()
  try {
    const result = await task()
    await loadSection(key, true)
    action.notice = typeof successText === 'function' ? successText(result) : successText
    emit('notify', action.notice)
  } catch (error) {
    action.error = errorText(error, '行政服务操作失败')
  } finally {
    action.loading = false
  }
}

function searchVehicle(filters) {
  blocks.vehicle.filters = { ...filters }
  loadVehicle(true)
}

function applyVehicle(payload) {
  runAction('vehicle',
    () => props.client.adminCreateVehicleRequest(payload),
    created => `用车申请 ${created.code} 已提交，等待行政派车`)
}

function dispatchVehicle(payload) {
  runAction('vehicle',
    () => props.client.adminDispatchVehicle(payload),
    updated => `已为 ${updated.code} 派车 ${updated.vehicleName}（${updated.driverName}）`)
}

function returnVehicle(payload) {
  runAction('vehicle',
    () => props.client.adminReturnVehicle(payload),
    updated => `${updated.code} 已登记归还，里程 ${updated.mileage} 公里`)
}

function searchSupply(filters) {
  blocks.supply.filters = { ...filters }
  loadSupply(true)
}

function applySupply(payload) {
  runAction('supply',
    () => props.client.adminCreateSupplyRequest(payload),
    created => `领用申请 ${created.code} 已提交，等待行政发放`)
}

function issueSupply(payload) {
  runAction('supply',
    () => props.client.adminIssueSupplyRequest(payload),
    updated => `${updated.code} 已发放 ${updated.issuedQuantity} ${updated.unit}`)
}

function restockSupply(payload) {
  runAction('supply',
    () => props.client.adminRestockSupplyItem(payload),
    updated => `${updated.name} 已补货，当前库存 ${updated.stock} ${updated.unit}`)
}

function changeMealDate(date) {
  blocks.meal.date = date
  loadMeal(true, date)
}

function changeMealWeek(offset) {
  blocks.meal.weekStart = addDays(blocks.meal.weekStart, offset * 7)
  blocks.meal.loaded = false
  loadMeal(true)
}

function orderMeal(payload) {
  runAction('meal',
    () => props.client.adminCreateMealOrder(payload),
    created => `${created.date} ${created.menuTitle} 已订餐`)
}

function cancelMeal(id) {
  runAction('meal',
    () => props.client.adminCancelMealOrder(id),
    '订餐已取消，名额已释放')
}

function changeDormFilter(filter) {
  blocks.dorm.filter = filter
  loadDorm(true)
}

function assignDorm(payload) {
  runAction('dorm',
    () => props.client.adminCreateDormAssignment(payload),
    created => `${created.employeeName} 已分配至 ${created.building} ${created.roomNo}`)
}

function checkoutDorm(payload) {
  runAction('dorm',
    () => props.client.adminCheckoutDormAssignment(payload),
    updated => `${updated.employeeName} 已退宿，房间已释放`)
}

function searchExpense(filters) {
  blocks.expense.filters = { ...filters }
  loadExpense(true)
}

function applyExpense(payload) {
  runAction('expense',
    () => props.client.adminCreateExpense(payload),
    created => `行政费用 ${created.code} 已提交，金额 ¥${created.amount}`)
}

function reviewExpense(payload) {
  runAction('expense',
    () => props.client.adminReviewExpense(payload),
    updated => `${updated.code} 已${updated.status === 'APPROVED' ? '通过' : '驳回'}`)
}

function searchDesk(filters) {
  blocks.desk.filters = { ...filters }
  loadDesk(true)
}

function createTicket(payload) {
  runAction('desk',
    () => props.client.adminCreateServiceTicket(payload),
    created => `工单 ${created.code} 已提交，行政服务台将按 SLA 受理`)
}

function assignTicket(payload) {
  runAction('desk',
    () => props.client.adminAssignServiceTicket(payload),
    updated => `${updated.code} 已指派给 ${updated.assignee}`)
}

function resolveTicket(payload) {
  runAction('desk',
    () => props.client.adminResolveServiceTicket(payload),
    updated => `${updated.code} 已处理完成`)
}

watch(() => props.client, () => {
  Object.values(blocks).forEach(block => {
    block.loaded = false
  })
  clearAction()
  loadSection(section.value)
})

onMounted(() => {
  syncUrl(section.value)
  loadSection(section.value)
})

defineExpose({ section, blocks })
</script>

<template>
  <div class="oac-admin">
    <section class="oac-card oac-admin-hero">
      <div>
        <span class="oac-kicker">ADMINISTRATIVE SERVICES</span>
        <h2>行政服务一站式办理</h2>
        <p class="oac-muted">
          用车、办公用品、食堂订餐、宿舍、行政费用与行政服务台统一入口；申请、审批与资源维护按
          <code>oac:admin:*</code> 权限点分离，未授权操作将隐藏或禁用并标注所需权限。
        </p>
      </div>
      <div class="oac-admin-role">
        <span class="oac-chip is-brass">当前身份</span>
        <strong>{{ userName || '当前用户' }}</strong>
        <div class="oac-admin-flags">
          <span :class="['oac-chip', abilities.write ? 'is-ok' : 'is-danger']">
            {{ abilities.write ? '可提交申请' : '缺少 oac:admin:write' }}
          </span>
          <span :class="['oac-chip', abilities.approve ? 'is-ok' : 'is-danger']">
            {{ abilities.approve ? '可审批办理' : '缺少 oac:admin:approve' }}
          </span>
          <span :class="['oac-chip', abilities.write ? 'is-ok' : 'is-danger']">
            {{ abilities.write ? '可维护资源' : '缺少 oac:admin:write' }}
          </span>
        </div>
      </div>
    </section>

    <nav class="oac-admin-tabs" aria-label="行政服务模块">
      <button
        v-for="item in ADMIN_SECTIONS"
        :key="item.key"
        class="oac-admin-tab"
        :class="{ active: section === item.key }"
        type="button"
        @click="switchSection(item.key)"
      >
        <span class="oac-admin-tab-icon" aria-hidden="true">{{ item.icon }}</span>
        <span class="oac-admin-tab-text">
          <strong>{{ item.label }}</strong>
          <small>{{ counts[item.key] === null ? '待查看' : `${counts[item.key]} 项待处理` }}</small>
        </span>
      </button>
    </nav>

    <div v-if="action.error" class="oac-banner error" role="alert">{{ action.error }}</div>
    <div v-else-if="action.notice" class="oac-banner info" role="status">{{ action.notice }}</div>

    <VehicleModule
      v-if="section === 'vehicle'"
      :items="blocks.vehicle.items"
      :vehicles="blocks.vehicle.vehicles"
      :filters="blocks.vehicle.filters"
      :loading="blocks.vehicle.loading"
      :error="blocks.vehicle.error"
      :can-apply="abilities.write"
      :can-dispatch="abilities.approve"
      :can-return="abilities.approve"
      :action-loading="action.loading"
      @search="searchVehicle"
      @retry="loadVehicle(true)"
      @apply="applyVehicle"
      @dispatch="dispatchVehicle"
      @return="returnVehicle"
    />

    <SupplyModule
      v-else-if="section === 'supply'"
      :items="blocks.supply.items"
      :requests="blocks.supply.requests"
      :filters="blocks.supply.filters"
      :loading="blocks.supply.loading"
      :error="blocks.supply.error"
      :can-apply="abilities.write"
      :can-issue="abilities.approve"
      :can-manage="abilities.write"
      :action-loading="action.loading"
      @search="searchSupply"
      @retry="loadSupply(true)"
      @apply="applySupply"
      @issue="issueSupply"
      @restock="restockSupply"
    />

    <MealModule
      v-else-if="section === 'meal'"
      :menus="blocks.meal.menus"
      :orders="blocks.meal.orders"
      :date="blocks.meal.date"
      :week-start="blocks.meal.weekStart"
      :loading="blocks.meal.loading"
      :error="blocks.meal.error"
      :can-apply="abilities.write"
      :action-loading="action.loading"
      @date-change="changeMealDate"
      @week-change="changeMealWeek"
      @retry="loadMeal(true)"
      @order="orderMeal"
      @cancel="cancelMeal"
    />

    <DormModule
      v-else-if="section === 'dorm'"
      :rooms="blocks.dorm.rooms"
      :assignments="blocks.dorm.assignments"
      :filter="blocks.dorm.filter"
      :loading="blocks.dorm.loading"
      :error="blocks.dorm.error"
      :can-manage="abilities.write || abilities.approve"
      :action-loading="action.loading"
      @filter-change="changeDormFilter"
      @retry="loadDorm(true)"
      @assign="assignDorm"
      @checkout="checkoutDorm"
    />

    <ExpenseModule
      v-else-if="section === 'expense'"
      :items="blocks.expense.items"
      :filters="blocks.expense.filters"
      :loading="blocks.expense.loading"
      :error="blocks.expense.error"
      :can-apply="abilities.write"
      :can-approve="abilities.approve"
      :action-loading="action.loading"
      @search="searchExpense"
      @retry="loadExpense(true)"
      @apply="applyExpense"
      @review="reviewExpense"
    />

    <ServiceDeskModule
      v-else-if="section === 'desk'"
      :catalog="blocks.desk.catalog"
      :tickets="blocks.desk.tickets"
      :filters="blocks.desk.filters"
      :loading="blocks.desk.loading"
      :error="blocks.desk.error"
      :can-apply="abilities.write"
      :can-handle="abilities.approve"
      :action-loading="action.loading"
      @search="searchDesk"
      @retry="loadDesk(true)"
      @create="createTicket"
      @assign="assignTicket"
      @resolve="resolveTicket"
    />

    <StatusState
      v-else
      state="empty"
      title="请选择行政服务模块"
      description="从上方页签进入用车、用品、订餐、宿舍、费用或服务台。"
    />
  </div>
</template>
