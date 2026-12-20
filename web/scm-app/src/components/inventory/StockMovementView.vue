<script setup>
import { computed, reactive, ref } from 'vue'
import StatusBadge from '../StatusBadge.vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { MOVEMENT_TYPES } from '../../constants'
import { compactCurrency, currency, dateText, quantity } from '../../format'
import { inventoryActionStates } from '../../permissions'

const props = defineProps({
  stock: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 20, loading: false, error: '', summary: null }) },
  movements: { type: Object, default: () => ({ items: [], total: 0, page: 1, size: 20, loading: false, error: '' }) },
  warehouses: { type: Array, default: () => [] },
  materials: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] },
  realMode: { type: Boolean, default: false }
})

const emit = defineEmits(['search-stock', 'search-movement', 'stock-page', 'movement-page', 'create-movement', 'retry'])

const stockFilters = reactive({ keyword: '', warehouseId: 'ALL', stockStatus: 'ALL' })
const movementFilters = reactive({ type: 'ALL', warehouseId: 'ALL', keyword: '' })
const dialogOpen = ref(false)
const error = ref('')
const busy = ref(false)

const form = reactive({
  type: 'INBOUND',
  warehouseId: '',
  targetWarehouseId: '',
  materialId: '',
  quantity: 1,
  unitCost: 0,
  sourceNo: '',
  remark: ''
})

const states = computed(() => inventoryActionStates({ permissionSet: props.permissionSet }))
const stockSummary = computed(() => props.stock.summary || {})

const availableTypes = computed(() => {
  const list = []
  if (states.value.inbound.allowed && !props.realMode) {
    list.push({ value: 'INBOUND', label: '入库' })
  }
  if (states.value.outbound.allowed) {
    list.push({ value: 'OUTBOUND', label: '出库' })
  }
  if (states.value.transfer.allowed) {
    list.push({ value: 'TRANSFER', label: '调拨' })
  }
  return list
})

function searchStock() {
  emit('search-stock', { ...stockFilters })
}

function resetStock() {
  stockFilters.keyword = ''
  stockFilters.warehouseId = 'ALL'
  stockFilters.stockStatus = 'ALL'
  emit('search-stock', { ...stockFilters })
}

function openMovement(type = 'INBOUND') {
  error.value = ''
  form.type = type
  form.warehouseId = props.warehouses[0]?.id || ''
  form.targetWarehouseId = props.warehouses[1]?.id || ''
  form.materialId = props.materials[0]?.id || ''
  form.quantity = 1
  form.unitCost = Number(props.materials[0]?.movingAvgCost || props.materials[0]?.standardCost || 0)
  form.sourceNo = ''
  form.remark = ''
  dialogOpen.value = true
}

function submitMovement() {
  error.value = ''
  if (!form.warehouseId) {
    error.value = '请选择仓库'
    return
  }
  if (!form.materialId) {
    error.value = '请选择物料'
    return
  }
  if (!(Number(form.quantity) > 0)) {
    error.value = '数量必须大于 0'
    return
  }
  if (form.type === 'TRANSFER' && form.warehouseId === form.targetWarehouseId) {
    error.value = '调出与调入仓库不能相同'
    return
  }
  busy.value = true
  emit('create-movement', { ...form, quantity: Number(form.quantity), unitCost: Number(form.unitCost) })
  busy.value = false
  dialogOpen.value = false
}

defineExpose({ submitMovement })
</script>

<template>
  <section>
    <div class="scm-stat-grid scm-stat-grid-4">
      <div class="scm-stat">
        <span class="scm-stat-label">在库总量</span>
        <strong class="scm-stat-value">{{ quantity(stockSummary.onHand) }}</strong>
        <div class="scm-stat-foot"><span>物料品类 {{ stockSummary.materialKinds || 0 }}</span><span class="scm-muted">跨仓合计</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">预留占用</span>
        <strong class="scm-stat-value">{{ quantity(stockSummary.reserved) }}</strong>
        <div class="scm-stat-foot"><span>生产 / 销售占用</span><span class="scm-warn-text">不可出库</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">库存金额</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(stockSummary.stockValue) }}</strong>
        <div class="scm-stat-foot"><span>移动加权平均成本</span><span class="scm-muted">CNY</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">低于安全库存</span>
        <strong class="scm-stat-value scm-danger-text">{{ stockSummary.belowSafety || 0 }}</strong>
        <div class="scm-stat-foot"><span>需补货</span><span class="scm-danger-text">查看预警</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="库存作业已按权限收起"
      description="当前角色可查看库存，以下操作已隐藏或禁用："
    />

    <div class="scm-toolbar scm-toolbar-stack">
      <div class="scm-filter-row scm-filter-grid">
        <label class="scm-field">
          <span class="scm-field-label">物料</span>
          <span class="scm-search">
            <input v-model="stockFilters.keyword" class="scm-input" type="search" placeholder="物料编码 / 名称" @keyup.enter="searchStock" />
          </span>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">仓库</span>
          <select v-model="stockFilters.warehouseId" class="scm-select">
            <option value="ALL">全部仓库</option>
            <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">库存状态</span>
          <select v-model="stockFilters.stockStatus" class="scm-select">
            <option value="ALL">全部</option>
            <option value="BELOW_SAFETY">低于安全库存</option>
            <option value="OUT_OF_STOCK">无可用库存</option>
            <option value="NORMAL">正常</option>
          </select>
        </label>
        <div class="scm-filter-actions">
          <button class="scm-btn primary" type="button" @click="searchStock">查询</button>
          <button class="scm-btn" type="button" @click="resetStock">重置</button>
        </div>
      </div>
      <div class="scm-toolbar-right">
        <button
          v-if="states.inbound.visible && !realMode"
          class="scm-btn"
          type="button"
          :disabled="!states.inbound.allowed"
          :title="states.inbound.allowed ? '真实模式入库请通过采购收货办理' : states.inbound.reason"
          @click="openMovement('INBOUND')"
        >
          入库
        </button>
        <button
          v-if="states.outbound.visible"
          class="scm-btn"
          type="button"
          :disabled="!states.outbound.allowed"
          :title="states.outbound.reason"
          @click="openMovement('OUTBOUND')"
        >
          出库
        </button>
        <button
          v-if="states.transfer.visible"
          class="scm-btn primary"
          type="button"
          :disabled="!states.transfer.allowed"
          :title="states.transfer.reason"
          @click="openMovement('TRANSFER')"
        >
          库存调拨
        </button>
      </div>
    </div>

    <StatusState v-if="stock.loading" state="loading" title="正在加载库存…" />
    <StatusState v-else-if="stock.error" state="error" title="库存加载失败" :description="stock.error" @retry="emit('retry')" />
    <StatusState v-else-if="!stock.items.length" state="empty" title="没有匹配的库存" description="调整筛选条件，或先办理入库。" />
    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>物料</th>
              <th>仓库 / 库位</th>
              <th class="scm-cell-amount">在库</th>
              <th class="scm-cell-amount">预留</th>
              <th class="scm-cell-amount">可用</th>
              <th class="scm-cell-amount">安全库存</th>
              <th class="scm-cell-amount">移动加权成本</th>
              <th class="scm-cell-amount">库存金额</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in stock.items" :key="item.id">
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.materialName }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                </div>
              </td>
              <td>
                <div class="scm-cell-main">
                  <span>{{ item.warehouseName }}</span>
                  <span class="scm-cell-sub">{{ item.locationCode }}</span>
                </div>
              </td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.onHand) }}</td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.reserved) }}</td>
              <td class="scm-cell-amount"><strong class="scm-num">{{ quantity(item.available) }}</strong></td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.safetyStock) }}</td>
              <td class="scm-cell-amount"><strong class="scm-num">{{ currency(item.movingAvgCost) }}</strong></td>
              <td class="scm-cell-amount scm-num">{{ currency(item.stockValue) }}</td>
              <td><StatusBadge kind="stock" :value="item.stockStatus" /></td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager :total="stock.total" :page="stock.page" :size="stock.size" :sizes="[20, 50]" @change="page => emit('stock-page', page)" />
    </template>

    <div class="scm-section-head" style="margin-top: 18px;">
      <div>
        <h2>库存流水</h2>
        <p class="scm-muted">入库、出库、调拨与盘点差异统一生成库存流水，出库按移动加权平均成本结转。</p>
      </div>
      <div class="scm-movement-filter">
        <select v-model="movementFilters.type" class="scm-select" aria-label="流水类型">
          <option value="ALL">全部类型</option>
          <option v-for="item in MOVEMENT_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
        <input v-model="movementFilters.keyword" class="scm-input" type="search" placeholder="单号 / 物料 / 来源单" @keyup.enter="emit('search-movement', { ...movementFilters })" />
        <button class="scm-btn" type="button" @click="emit('search-movement', { ...movementFilters })">查询</button>
      </div>
    </div>

    <StatusState v-if="movements.loading" state="loading" title="正在加载库存流水…" />
    <StatusState v-else-if="movements.error" state="error" title="库存流水加载失败" :description="movements.error" @retry="emit('retry')" />
    <StatusState v-else-if="!movements.items.length" state="empty" title="暂无库存流水" description="出入库与调拨后将在此生成流水。" />
    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>流水号</th>
              <th>类型</th>
              <th>物料</th>
              <th>仓库</th>
              <th class="scm-cell-amount">数量</th>
              <th class="scm-cell-amount">单位成本</th>
              <th class="scm-cell-amount">金额</th>
              <th>来源单</th>
              <th>操作人</th>
              <th>日期</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in movements.items" :key="item.id">
              <td class="scm-cell-no">{{ item.no }}</td>
              <td><StatusBadge kind="movement" :value="item.type" /></td>
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.materialName }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.materialCode }}</span>
                </div>
              </td>
              <td>
                <div class="scm-cell-main">
                  <span>{{ item.warehouseName }}</span>
                  <span v-if="item.targetWarehouseName" class="scm-cell-sub">→ {{ item.targetWarehouseName }}</span>
                </div>
              </td>
              <td class="scm-cell-amount scm-num" :class="item.quantity < 0 ? 'scm-danger-text' : 'scm-ok-text'">
                {{ quantity(item.quantity) }} {{ item.unit }}
              </td>
              <td class="scm-cell-amount scm-num">{{ currency(item.unitCost) }}</td>
              <td class="scm-cell-amount scm-num">{{ currency(item.amount) }}</td>
              <td class="scm-muted">{{ item.sourceNo || '—' }}</td>
              <td>{{ item.operator }}</td>
              <td class="scm-cell-date">{{ dateText(item.date) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager :total="movements.total" :page="movements.page" :size="movements.size" :sizes="[20, 50]" @change="page => emit('movement-page', page)" />
    </template>

    <div v-if="dialogOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="库存作业">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>库存作业</h2><p>入库按入库单价重算移动加权平均成本，出库与调拨按当前平均成本结转。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="dialogOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-form-grid">
            <label class="scm-field">
              <span class="scm-field-label">作业类型</span>
              <select v-model="form.type" class="scm-select">
                <option v-for="item in availableTypes" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label scm-required">{{ form.type === 'TRANSFER' ? '调出仓库' : '仓库' }}</span>
              <select v-model="form.warehouseId" class="scm-select">
                <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label v-if="form.type === 'TRANSFER'" class="scm-field">
              <span class="scm-field-label scm-required">调入仓库</span>
              <select v-model="form.targetWarehouseId" class="scm-select">
                <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="scm-field span-2">
              <span class="scm-field-label scm-required">物料</span>
              <select v-model="form.materialId" class="scm-select">
                <option value="">选择物料</option>
                <option v-for="item in materials" :key="item.id" :value="item.id">{{ item.code }} · {{ item.name }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label scm-required">数量</span>
              <input v-model.number="form.quantity" class="scm-input" type="number" min="0" step="1" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">单位成本</span>
              <input v-model.number="form.unitCost" class="scm-input" type="number" min="0" step="0.01" :disabled="form.type !== 'INBOUND'" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">来源单号</span>
              <input v-model="form.sourceNo" class="scm-input" placeholder="可选" />
            </label>
            <label class="scm-field">
              <span class="scm-field-label">备注</span>
              <input v-model="form.remark" class="scm-input" placeholder="作业说明" />
            </label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">提交后立即更新库存与流水，操作写入审计日志。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="dialogOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="busy" @click="submitMovement">确认提交</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
