<script setup>
import { reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import Pager from '../Pager.vue'
import PermissionNote from '../PermissionNote.vue'
import { ABC_CLASSES, MATERIAL_CATEGORIES } from '../../constants'
import { compactCurrency, currency, quantity } from '../../format'

const props = defineProps({
  items: { type: Array, default: () => [] },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 20 },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  suppliers: { type: Array, default: () => [] },
  warehouses: { type: Array, default: () => [] },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['search', 'reset', 'page-change', 'create', 'retry'])

const filters = reactive({ keyword: '', category: 'ALL', abcClass: 'ALL' })
const createOpen = ref(false)
const error = ref('')
const saving = ref(false)

const form = reactive({
  code: '',
  name: '',
  spec: '',
  category: 'RAW',
  unit: '个',
  abcClass: 'C',
  safetyStock: 0,
  minOrderQty: 0,
  leadTimeDays: 7,
  standardCost: 0,
  initialQuantity: 0,
  defaultWarehouseId: props.warehouses[0]?.id || '',
  supplierId: '',
  barcode: ''
})

function search() {
  emit('search', { ...filters })
}

function reset() {
  filters.keyword = ''
  filters.category = 'ALL'
  filters.abcClass = 'ALL'
  emit('reset')
}

function openCreate() {
  error.value = ''
  Object.assign(form, {
    code: '',
    name: '',
    spec: '',
    category: 'RAW',
    unit: '个',
    abcClass: 'C',
    safetyStock: 0,
    minOrderQty: 0,
    leadTimeDays: 7,
    standardCost: 0,
    initialQuantity: 0,
    defaultWarehouseId: props.warehouses[0]?.id || '',
    supplierId: '',
    barcode: ''
  })
  createOpen.value = true
}

function submitCreate() {
  error.value = ''
  if (!form.code.trim() || !form.name.trim()) {
    error.value = '请填写物料编码与名称'
    return
  }
  if (!form.defaultWarehouseId) {
    error.value = '请选择默认仓库'
    return
  }
  saving.value = true
  emit('create', { ...form })
  saving.value = false
  createOpen.value = false
}

defineExpose({ submitCreate })
</script>

<template>
  <section>
    <PermissionNote
      :notes="permissionNotes"
      title="物料维护已按权限收起"
      description="当前角色可查看物料档案，以下入口已隐藏或禁用："
    />

    <div class="scm-toolbar scm-toolbar-stack">
      <div class="scm-filter-row scm-filter-grid">
        <label class="scm-field">
          <span class="scm-field-label">关键词</span>
          <span class="scm-search">
            <input v-model="filters.keyword" class="scm-input" type="search" placeholder="物料编码 / 名称 / 规格" @keyup.enter="search" />
          </span>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">物料分类</span>
          <select v-model="filters.category" class="scm-select">
            <option value="ALL">全部分类</option>
            <option v-for="item in MATERIAL_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
        <label class="scm-field">
          <span class="scm-field-label">ABC 分类</span>
          <select v-model="filters.abcClass" class="scm-select">
            <option value="ALL">全部</option>
            <option v-for="item in ABC_CLASSES" :key="item.value" :value="item.value">{{ item.label }}</option>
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
          :disabled="!permissionSet?.has('scm:inventory:write')"
          :title="permissionSet?.has('scm:inventory:write') ? '' : '缺少权限 scm:inventory:write'"
          @click="openCreate"
        >
          新建物料
        </button>
        <button class="scm-btn" type="button" @click="emit('search', { ...filters })">刷新</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载物料档案…" />
    <StatusState v-else-if="error" state="error" title="物料档案加载失败" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!items.length" state="empty" title="没有匹配的物料" description="调整筛选条件后重试。">
      <template #action><button class="scm-btn" type="button" @click="reset">重置筛选</button></template>
    </StatusState>

    <template v-else>
      <div class="scm-table-wrap">
        <table class="scm-table">
          <thead>
            <tr>
              <th>物料</th>
              <th>分类</th>
              <th class="scm-cell-amount">在库 / 预留</th>
              <th class="scm-cell-amount">可用</th>
              <th class="scm-cell-amount">安全库存</th>
              <th class="scm-cell-amount">移动加权成本</th>
              <th class="scm-cell-amount">标准成本</th>
              <th>默认仓库</th>
              <th>供应商</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in items" :key="item.id">
              <td>
                <div class="scm-cell-main">
                  <strong>{{ item.name }}</strong>
                  <span class="scm-cell-sub scm-cell-no">{{ item.code }}</span>
                  <span class="scm-cell-sub">{{ item.spec }}</span>
                </div>
              </td>
              <td>
                <div class="scm-cell-inline">
                  <span class="scm-tag">{{ MATERIAL_CATEGORIES.find(category => category.value === item.category)?.label || item.category }}</span>
                  <span class="scm-tag">{{ item.abcClass }} 类</span>
                </div>
              </td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.onHand) }} / <span class="scm-muted">{{ quantity(item.reserved) }}</span></td>
              <td class="scm-cell-amount">
                <strong class="scm-num" :class="item.belowSafety ? 'scm-danger-text' : ''">{{ quantity(item.available) }}</strong>
                <span class="scm-cell-sub">{{ item.unit }}</span>
              </td>
              <td class="scm-cell-amount scm-num">{{ quantity(item.safetyStock) }}</td>
              <td class="scm-cell-amount"><strong class="scm-num">{{ currency(item.movingAvgCost) }}</strong></td>
              <td class="scm-cell-amount scm-num scm-muted">{{ currency(item.standardCost) }}</td>
              <td>{{ item.warehouseName || '—' }}</td>
              <td class="scm-muted">{{ item.supplierName || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager :total="total" :page="page" :size="size" :sizes="[20, 50]" @change="page => emit('page-change', page)" />
      <p class="scm-list-foot scm-muted">
        库存金额合计 {{ compactCurrency(items.reduce((sum, item) => sum + Number(item.stockValue || 0), 0)) }} CNY
        · 采购入库按移动加权平均法重算成本，出库按当前平均成本结转。
      </p>
    </template>

    <div v-if="createOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建物料">
      <div class="scm-dialog wide">
        <header class="scm-dialog-head">
          <div><h2>新建物料档案</h2><p>物料编码租户内唯一，可设置安全库存、默认仓库与期初库存。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="createOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-form-grid">
            <label class="scm-field"><span class="scm-field-label scm-required">物料编码</span><input v-model="form.code" class="scm-input" placeholder="PT-XXX-001" /></label>
            <label class="scm-field"><span class="scm-field-label scm-required">物料名称</span><input v-model="form.name" class="scm-input" /></label>
            <label class="scm-field span-2"><span class="scm-field-label">规格型号</span><input v-model="form.spec" class="scm-input" /></label>
            <label class="scm-field">
              <span class="scm-field-label">分类</span>
              <select v-model="form.category" class="scm-select">
                <option v-for="item in MATERIAL_CATEGORIES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label">ABC 分类</span>
              <select v-model="form.abcClass" class="scm-select">
                <option v-for="item in ABC_CLASSES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label">单位</span><input v-model="form.unit" class="scm-input" /></label>
            <label class="scm-field"><span class="scm-field-label">安全库存</span><input v-model.number="form.safetyStock" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">最小起订量</span><input v-model.number="form.minOrderQty" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">采购提前期（天）</span><input v-model.number="form.leadTimeDays" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">标准成本</span><input v-model.number="form.standardCost" class="scm-input" type="number" min="0" step="0.01" /></label>
            <label class="scm-field">
              <span class="scm-field-label scm-required">默认仓库</span>
              <select v-model="form.defaultWarehouseId" class="scm-select">
                <option value="">选择仓库</option>
                <option v-for="item in warehouses" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="scm-field">
              <span class="scm-field-label">主供应商</span>
              <select v-model="form.supplierId" class="scm-select">
                <option value="">暂不指定</option>
                <option v-for="item in suppliers" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label">期初库存</span><input v-model.number="form.initialQuantity" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field"><span class="scm-field-label">条码</span><input v-model="form.barcode" class="scm-input" /></label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">期初库存将生成入库流水并按标准成本入账。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="createOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="saving" @click="submitCreate">保存物料</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
