<script setup>
import { computed, inject, onMounted, reactive, watch } from 'vue'
import WarehouseView from './inventory/WarehouseView.vue'
import MaterialView from './inventory/MaterialView.vue'
import StockMovementView from './inventory/StockMovementView.vue'
import StocktakeView from './inventory/StocktakeView.vue'
import ReservationView from './inventory/ReservationView.vue'
import { SCM_PERMISSIONS } from '../constants'
import { missingPermissionNotes } from '../permissions'

const props = defineProps({
  sub: { type: String, default: 'warehouses' }
})

const emit = defineEmits(['sub-change'])

const ctx = inject('scm')
const client = ctx.client
const permissionSet = computed(() => ctx.permissionSet.value)

const warehouses = reactive({ items: [], loading: false, error: '' })
const materials = reactive({ items: [], total: 0, page: 1, size: 20, loading: false, error: '', filters: { keyword: '', category: 'ALL', abcClass: 'ALL' } })
const stock = reactive({ items: [], total: 0, page: 1, size: 20, loading: false, error: '', summary: null, filters: { keyword: '', warehouseId: 'ALL', stockStatus: 'ALL' } })
const movements = reactive({ items: [], total: 0, page: 1, size: 20, loading: false, error: '', filters: { type: 'ALL', warehouseId: 'ALL', keyword: '' } })
const stocktakes = reactive({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', filters: { status: 'ALL', warehouseId: 'ALL' }, selected: null, selectedLoading: false, selectedError: '' })
const reservations = reactive({ items: [], total: 0, page: 1, size: 10, loading: false, error: '', filters: { status: 'ALL', keyword: '' } })
const alerts = reactive({ items: [], summary: null, loading: false })
const valuation = reactive({ items: [], summary: null, loading: false })
const suppliers = reactive({ items: [] })

const permissionNotes = computed(() => {
  const list = [SCM_PERMISSIONS.INVENTORY_WRITE, SCM_PERMISSIONS.INVENTORY_TRANSFER, SCM_PERMISSIONS.INVENTORY_COUNT, SCM_PERMISSIONS.INVENTORY_RESERVE]
  return missingPermissionNotes(permissionSet.value, list)
})

async function loadWarehouses() {
  warehouses.loading = true
  warehouses.error = ''
  try {
    warehouses.items = await client.value.warehouses()
  } catch (e) {
    warehouses.error = e.message || '仓库加载失败'
  } finally {
    warehouses.loading = false
  }
}

async function loadMaterials(page = materials.page) {
  materials.loading = true
  materials.error = ''
  try {
    const data = await client.value.materials({ ...materials.filters, page, size: materials.size })
    materials.items = data.items || []
    materials.total = data.total || 0
    materials.page = data.page || page
  } catch (e) {
    materials.error = e.message || '物料加载失败'
  } finally {
    materials.loading = false
  }
}

async function loadStock(page = stock.page) {
  stock.loading = true
  stock.error = ''
  try {
    const data = await client.value.stock({ ...stock.filters, page, size: stock.size })
    stock.items = data.items || []
    stock.total = data.total || 0
    stock.page = data.page || page
    stock.summary = data.summary || null
  } catch (e) {
    stock.error = e.message || '库存加载失败'
  } finally {
    stock.loading = false
  }
}

async function loadMovements(page = movements.page) {
  movements.loading = true
  movements.error = ''
  try {
    const data = await client.value.movements({ ...movements.filters, page, size: movements.size })
    movements.items = data.items || []
    movements.total = data.total || 0
    movements.page = data.page || page
  } catch (e) {
    movements.error = e.message || '库存流水加载失败'
  } finally {
    movements.loading = false
  }
}

async function loadStocktakes(page = stocktakes.page) {
  stocktakes.loading = true
  stocktakes.error = ''
  try {
    const data = await client.value.stocktakes({ ...stocktakes.filters, page, size: stocktakes.size })
    stocktakes.items = data.items || []
    stocktakes.total = data.total || 0
    stocktakes.page = data.page || page
  } catch (e) {
    stocktakes.error = e.message || '盘点单加载失败'
  } finally {
    stocktakes.loading = false
  }
}

async function loadStocktakeDetail(id) {
  stocktakes.selectedLoading = true
  stocktakes.selectedError = ''
  try {
    stocktakes.selected = await client.value.stocktake(id)
  } catch (e) {
    stocktakes.selected = null
    stocktakes.selectedError = e.message || '盘点明细加载失败'
  } finally {
    stocktakes.selectedLoading = false
  }
}

async function loadReservations(page = reservations.page) {
  reservations.loading = true
  reservations.error = ''
  try {
    const data = await client.value.reservations({ ...reservations.filters, page, size: reservations.size })
    reservations.items = data.items || []
    reservations.total = data.total || 0
    reservations.page = data.page || page
  } catch (e) {
    reservations.error = e.message || '预留加载失败'
  } finally {
    reservations.loading = false
  }
}

async function loadAlertsAndValuation() {
  alerts.loading = true
  valuation.loading = true
  try {
    const [alertData, valuationData] = await Promise.all([
      client.value.alerts(),
      client.value.valuation()
    ])
    alerts.items = alertData.items || []
    alerts.summary = alertData.summary || null
    valuation.items = valuationData.items || []
    valuation.summary = valuationData.summary || null
  } catch (e) {
    ctx.showToast(e.message || '预警与成本加载失败')
  } finally {
    alerts.loading = false
    valuation.loading = false
  }
}

async function loadLookups() {
  try {
    const [materialData, supplierData] = await Promise.all([
      client.value.materials({ page: 1, size: 100 }),
      client.value.suppliers({ page: 1, size: 100 })
    ])
    materials.items = materialData.items || []
    materials.total = materialData.total || 0
    suppliers.items = supplierData.items || []
  } catch (e) {
    ctx.showToast(e.message || '库存基础数据加载失败')
  }
}

async function loadCurrent() {
  await loadWarehouses()
  if (props.sub === 'warehouses') {
    return
  }
  await loadLookups()
  if (props.sub === 'materials') {
    loadMaterials(1)
  } else if (props.sub === 'movements') {
    loadStock(1)
    loadMovements(1)
  } else if (props.sub === 'stocktakes') {
    loadStocktakes(1)
  } else if (props.sub === 'reservations') {
    loadReservations(1)
    loadAlertsAndValuation()
  }
}

async function onCreateWarehouse(payload) {
  try {
    await client.value.createWarehouse(payload)
    ctx.showToast(`仓库「${payload.name}」已创建`)
    await loadWarehouses()
  } catch (e) {
    ctx.showToast(e.message || '仓库创建失败')
  }
}

async function onAddLocation(warehouseId, payload) {
  try {
    await client.value.addLocation(warehouseId, payload)
    ctx.showToast(`库位「${payload.code}」已新增`)
    await loadWarehouses()
  } catch (e) {
    ctx.showToast(e.message || '库位新增失败')
  }
}

async function onCreateMaterial(payload) {
  try {
    await client.value.createMaterial(payload)
    ctx.showToast(`物料「${payload.name}」已创建`)
    await loadMaterials(1)
    await loadMaterials(1)
    await loadWarehouses()
  } catch (e) {
    ctx.showToast(e.message || '物料创建失败')
  }
}

async function onCreateMovement(payload) {
  try {
    await client.value.createMovement(payload)
    ctx.showToast(payload.type === 'TRANSFER' ? '库存调拨已完成' : payload.type === 'INBOUND' ? '入库已完成' : '出库已完成')
    await Promise.all([loadStock(stock.page), loadMovements(1), loadWarehouses()])
    loadAlertsAndValuation()
  } catch (e) {
    ctx.showToast(e.message || '库存作业失败')
  }
}

async function onCreateStocktake(payload) {
  try {
    const created = await client.value.createStocktake(payload)
    ctx.showToast(`盘点单 ${created.no} 已创建`)
    await loadStocktakes(1)
    await loadStocktakeDetail(created.id)
  } catch (e) {
    ctx.showToast(e.message || '盘点单创建失败')
  }
}

async function onCountStocktake(id, lines) {
  try {
    stocktakes.selected = await client.value.countStocktake(id, { lines })
    ctx.showToast('盘点数量已保存')
    await loadStocktakes(stocktakes.page)
  } catch (e) {
    ctx.showToast(e.message || '盘点结果保存失败')
  }
}

async function onCloseStocktake(item) {
  try {
    stocktakes.selected = await client.value.closeStocktake(item.id)
    ctx.showToast('盘点差异已调整库存并关闭')
    await Promise.all([loadStocktakes(stocktakes.page), loadStock(1), loadMovements(1), loadWarehouses()])
    loadAlertsAndValuation()
  } catch (e) {
    ctx.showToast(e.message || '关闭盘点失败')
  }
}

async function onCreateReservation(payload) {
  try {
    await client.value.createReservation({ ...payload, requester: payload.requester || ctx.userName })
    ctx.showToast('库存预留已创建')
    await Promise.all([loadReservations(1), loadStock(stock.page)])
    loadAlertsAndValuation()
  } catch (e) {
    ctx.showToast(e.message || '预留创建失败')
  }
}

async function onReleaseReservation(item) {
  try {
    await client.value.releaseReservation(item.id)
    ctx.showToast(`预留 ${item.no} 已释放`)
    await Promise.all([loadReservations(reservations.page), loadStock(stock.page)])
    loadAlertsAndValuation()
  } catch (e) {
    ctx.showToast(e.message || '释放预留失败')
  }
}

function backToStocktakes() {
  stocktakes.selected = null
  stocktakes.selectedError = ''
  loadStocktakes(stocktakes.page)
}

function onOpenStocktake(id) {
  loadStocktakeDetail(id)
}

watch(() => props.sub, value => {
  if (value !== 'stocktakes') {
    stocktakes.selected = null
    stocktakes.selectedError = ''
  }
  if (value === 'warehouses') {
    loadWarehouses()
  } else if (value === 'materials') {
    loadLookups()
    loadMaterials(materials.page)
  } else if (value === 'movements') {
    loadLookups()
    loadStock(stock.page)
    loadMovements(movements.page)
  } else if (value === 'stocktakes') {
    loadStocktakes(1)
  } else if (value === 'reservations') {
    loadLookups()
    loadReservations(reservations.page)
    loadAlertsAndValuation()
  }
})

onMounted(loadCurrent)

defineExpose({ loadStock, loadMaterials })
</script>

<template>
  <section class="scm-module">
    <WarehouseView
      v-if="sub === 'warehouses'"
      :warehouses="warehouses.items"
      :loading="warehouses.loading"
      :error="warehouses.error"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @create-warehouse="onCreateWarehouse"
      @add-location="onAddLocation"
      @retry="loadWarehouses"
    />

    <MaterialView
      v-else-if="sub === 'materials'"
      :items="materials.items"
      :total="materials.total"
      :page="materials.page"
      :size="materials.size"
      :loading="materials.loading"
      :error="materials.error"
      :suppliers="suppliers.items"
      :warehouses="warehouses.items"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(materials.filters, value); loadMaterials(1) }"
      @reset="materials.filters.keyword = ''; materials.filters.category = 'ALL'; materials.filters.abcClass = 'ALL'; loadMaterials(1)"
      @page-change="page => loadMaterials(page)"
      @create="onCreateMaterial"
      @retry="loadMaterials(materials.page)"
    />

    <StockMovementView
      v-else-if="sub === 'movements'"
      :stock="stock"
      :movements="movements"
      :warehouses="warehouses.items"
      :materials="materials.items"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      :real-mode="!client.mock"
      @search-stock="value => { Object.assign(stock.filters, value); loadStock(1) }"
      @search-movement="value => { Object.assign(movements.filters, value); loadMovements(1) }"
      @stock-page="page => loadStock(page)"
      @movement-page="page => loadMovements(page)"
      @create-movement="onCreateMovement"
      @retry="loadStock(stock.page); loadMovements(movements.page)"
    />

    <StocktakeView
      v-else-if="sub === 'stocktakes'"
      :items="stocktakes.items"
      :total="stocktakes.total"
      :page="stocktakes.page"
      :size="stocktakes.size"
      :loading="stocktakes.loading"
      :error="stocktakes.error"
      :selected="stocktakes.selected"
      :selected-loading="stocktakes.selectedLoading"
      :selected-error="stocktakes.selectedError"
      :warehouses="warehouses.items"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(stocktakes.filters, value); loadStocktakes(1) }"
      @page-change="page => loadStocktakes(page)"
      @open="onOpenStocktake"
      @create="onCreateStocktake"
      @count="onCountStocktake"
      @close-stocktake="onCloseStocktake"
      @back="backToStocktakes"
      @retry="loadStocktakes(stocktakes.page)"
      @retry-detail="stocktakes.selected && loadStocktakeDetail(stocktakes.selected.id)"
    />

    <ReservationView
      v-else
      :reservations="reservations"
      :alerts="alerts"
      :valuation="valuation"
      :materials="materials.items"
      :warehouses="warehouses.items"
      :permission-set="permissionSet"
      :permission-notes="permissionNotes"
      @search="value => { Object.assign(reservations.filters, value); loadReservations(1) }"
      @page-change="page => loadReservations(page)"
      @create="onCreateReservation"
      @release="onReleaseReservation"
      @retry="loadReservations(reservations.page)"
    />
  </section>
</template>
