<script setup>
import { computed, reactive, ref } from 'vue'
import StatusState from '../StatusState.vue'
import PermissionNote from '../PermissionNote.vue'
import { WAREHOUSE_TYPES } from '../../constants'
import { compactCurrency, percent, quantity } from '../../format'

const props = defineProps({
  warehouses: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  permissionSet: { type: Object, default: null },
  permissionNotes: { type: Array, default: () => [] }
})

const emit = defineEmits(['create-warehouse', 'add-location', 'retry'])

const selectedId = ref('')
const warehouseOpen = ref(false)
const locationOpen = ref(false)
const error = ref('')
const saving = ref(false)

const warehouseForm = reactive({
  code: '',
  name: '',
  type: 'RAW',
  manager: '',
  phone: '',
  address: '',
  capacity: 4000,
  remark: ''
})

const locationForm = reactive({ code: '', name: '', zone: '', type: '货架', capacity: 500 })

const selected = computed(() =>
  props.warehouses.find(item => item.id === selectedId.value) || props.warehouses[0] || null)

const totals = computed(() => ({
  count: props.warehouses.length,
  capacity: props.warehouses.reduce((total, item) => total + Number(item.capacity || 0), 0),
  used: props.warehouses.reduce((total, item) => total + Number(item.used || 0), 0),
  value: props.warehouses.reduce((total, item) => total + Number(item.stockValue || 0), 0),
  kinds: props.warehouses.reduce((total, item) => total + Number(item.materialKinds || 0), 0)
}))

const canWrite = computed(() => props.permissionSet?.has('scm:inventory:write'))

function openWarehouse() {
  error.value = ''
  Object.assign(warehouseForm, { code: '', name: '', type: 'RAW', manager: '', phone: '', address: '', capacity: 4000, remark: '' })
  warehouseOpen.value = true
}

function submitWarehouse() {
  error.value = ''
  if (!warehouseForm.code.trim() || !warehouseForm.name.trim()) {
    error.value = '请填写仓库编码与名称'
    return
  }
  saving.value = true
  emit('create-warehouse', { ...warehouseForm })
  saving.value = false
  warehouseOpen.value = false
}

function openLocation() {
  error.value = ''
  Object.assign(locationForm, { code: '', name: '', zone: '', type: '货架', capacity: 500 })
  locationOpen.value = true
}

function submitLocation() {
  error.value = ''
  if (!selected.value) {
    error.value = '请先选择仓库'
    return
  }
  if (!locationForm.code.trim()) {
    error.value = '请填写库位编码'
    return
  }
  saving.value = true
  emit('add-location', selected.value.id, { ...locationForm })
  saving.value = false
  locationOpen.value = false
}

defineExpose({ submitWarehouse, submitLocation })
</script>

<template>
  <section>
    <div class="scm-stat-grid">
      <div class="scm-stat">
        <span class="scm-stat-label">仓库数量</span>
        <strong class="scm-stat-value">{{ totals.count }}</strong>
        <div class="scm-stat-foot"><span>物料品类 {{ totals.kinds }}</span><span class="scm-muted">租户级隔离</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">总容量 / 已用</span>
        <strong class="scm-stat-value">{{ quantity(totals.used) }}<em class="scm-stat-unit">/ {{ quantity(totals.capacity) }}</em></strong>
        <div class="scm-stat-foot"><span>库容利用率</span><span class="scm-num">{{ percent(totals.capacity ? totals.used / totals.capacity : 0) }}</span></div>
      </div>
      <div class="scm-stat">
        <span class="scm-stat-label">库存金额</span>
        <strong class="scm-stat-value is-currency">{{ compactCurrency(totals.value) }}</strong>
        <div class="scm-stat-foot"><span>移动加权平均成本</span><span class="scm-muted">CNY</span></div>
      </div>
    </div>

    <PermissionNote
      :notes="permissionNotes"
      title="仓库与库位维护已按权限收起"
      description="当前角色可查看仓储结构，以下入口已隐藏或禁用："
    />

    <div class="scm-toolbar">
      <div class="scm-filters">
        <span class="scm-muted" style="font-size: 12px;">选择仓库查看库位明细</span>
      </div>
      <div class="scm-toolbar-right">
        <button
          class="scm-btn"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少权限 scm:inventory:write'"
          @click="openLocation"
        >
          新增库位
        </button>
        <button
          class="scm-btn primary"
          type="button"
          :disabled="!canWrite"
          :title="canWrite ? '' : '缺少权限 scm:inventory:write'"
          @click="openWarehouse"
        >
          新建仓库
        </button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载仓库与库位…" />
    <StatusState v-else-if="error" state="error" title="仓储结构加载失败" :description="error" @retry="emit('retry')" />
    <StatusState v-else-if="!warehouses.length" state="empty" title="暂无仓库" description="新建仓库后可维护库位与库存。" />

    <div v-else class="scm-warehouse-layout">
      <div class="scm-warehouse-list">
        <button
          v-for="item in warehouses"
          :key="item.id"
          class="scm-warehouse-card"
          :class="{ 'is-active': selected?.id === item.id }"
          type="button"
          @click="selectedId = item.id"
        >
          <div class="scm-warehouse-head">
            <div>
              <strong>{{ item.name }}</strong>
              <span class="scm-cell-sub scm-cell-no">{{ item.code }}</span>
            </div>
            <span class="scm-badge info">{{ WAREHOUSE_TYPES.find(type => type.value === item.type)?.label || item.type }}</span>
          </div>
          <div class="scm-warehouse-meta">
            <span>负责人 {{ item.manager }}</span>
            <span>{{ item.locations?.length || 0 }} 个库位</span>
            <span>{{ item.materialKinds }} 种物料</span>
          </div>
          <div class="scm-progress-row">
            <div class="scm-progress"><i :style="{ width: `${Math.min(100, Number(item.usageRate || 0) * 100)}%` }"></i></div>
            <span class="scm-num">{{ percent(item.usageRate) }}</span>
          </div>
          <div class="scm-warehouse-value">
            库存金额 <strong class="scm-num">{{ compactCurrency(item.stockValue) }}</strong>
          </div>
        </button>
      </div>

      <div v-if="selected" class="scm-warehouse-detail">
        <div class="scm-card">
          <div class="scm-card-head">
            <div>
              <h3>{{ selected.name }}</h3>
              <span class="scm-head-note">{{ selected.code }} · {{ selected.manager }} · {{ selected.phone }}</span>
            </div>
            <span class="scm-muted" style="font-size: 11px;">{{ selected.address }}</span>
          </div>
          <div class="scm-card-body">
            <dl class="scm-kv">
              <div class="scm-kv-item"><dt class="scm-kv-label">仓库类型</dt><dd class="scm-kv-value">{{ WAREHOUSE_TYPES.find(type => type.value === selected.type)?.label || selected.type }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">库容</dt><dd class="scm-kv-value scm-num">{{ quantity(selected.used) }} / {{ quantity(selected.capacity) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">库存金额</dt><dd class="scm-kv-value scm-num">{{ compactCurrency(selected.stockValue) }}</dd></div>
              <div class="scm-kv-item"><dt class="scm-kv-label">在库物料</dt><dd class="scm-kv-value">{{ selected.materialKinds }} 种</dd></div>
              <div class="scm-kv-item scm-kv-span"><dt class="scm-kv-label">备注</dt><dd class="scm-kv-value">{{ selected.remark || '—' }}</dd></div>
            </dl>
          </div>
        </div>

        <div class="scm-card" style="margin-top: 14px;">
          <div class="scm-card-head">
            <h3>库位明细</h3>
            <span class="scm-head-note">{{ (selected.locations || []).length }} 个库位</span>
          </div>
          <div class="scm-card-body" style="padding: 0;">
            <div v-if="!(selected.locations || []).length" class="scm-empty-inline">暂无库位，请新增库位。</div>
            <table v-else class="scm-mini-table">
              <thead>
                <tr>
                  <th>库位编码</th>
                  <th>名称</th>
                  <th>分区</th>
                  <th>类型</th>
                  <th class="scm-cell-amount">容量</th>
                  <th class="scm-cell-amount">已用</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="location in selected.locations" :key="location.id">
                  <td class="scm-cell-no">{{ location.code }}</td>
                  <td>{{ location.name }}</td>
                  <td>{{ location.zone }}</td>
                  <td>{{ location.type }}</td>
                  <td class="scm-cell-amount scm-num">{{ quantity(location.capacity) }}</td>
                  <td class="scm-cell-amount scm-num">{{ quantity(location.used) }}</td>
                  <td>
                    <span class="scm-badge" :class="location.status === 'ACTIVE' ? 'ok' : 'danger'">
                      {{ location.status === 'ACTIVE' ? '可用' : '锁定' }}
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>

    <div v-if="warehouseOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新建仓库">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>新建仓库</h2><p>仓库编码在租户内唯一，创建后可继续维护库位。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="warehouseOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-form-grid">
            <label class="scm-field"><span class="scm-field-label scm-required">仓库编码</span><input v-model="warehouseForm.code" class="scm-input" placeholder="WH-SH-05" /></label>
            <label class="scm-field"><span class="scm-field-label scm-required">仓库名称</span><input v-model="warehouseForm.name" class="scm-input" /></label>
            <label class="scm-field">
              <span class="scm-field-label">类型</span>
              <select v-model="warehouseForm.type" class="scm-select">
                <option v-for="item in WAREHOUSE_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
              </select>
            </label>
            <label class="scm-field"><span class="scm-field-label">负责人</span><input v-model="warehouseForm.manager" class="scm-input" /></label>
            <label class="scm-field"><span class="scm-field-label">联系电话</span><input v-model="warehouseForm.phone" class="scm-input" /></label>
            <label class="scm-field"><span class="scm-field-label">容量</span><input v-model.number="warehouseForm.capacity" class="scm-input" type="number" min="0" /></label>
            <label class="scm-field span-2"><span class="scm-field-label">地址</span><input v-model="warehouseForm.address" class="scm-input" /></label>
            <label class="scm-field span-2"><span class="scm-field-label">备注</span><input v-model="warehouseForm.remark" class="scm-input" /></label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">创建后状态为可用。</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="warehouseOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="saving" @click="submitWarehouse">创建仓库</button>
          </div>
        </footer>
      </div>
    </div>

    <div v-if="locationOpen" class="scm-overlay" role="dialog" aria-modal="true" aria-label="新增库位">
      <div class="scm-dialog">
        <header class="scm-dialog-head">
          <div><h2>新增库位</h2><p>为 {{ selected?.name || '所选仓库' }} 增加库位，用于库存定位。</p></div>
          <button class="scm-dialog-close" type="button" aria-label="关闭" @click="locationOpen = false">×</button>
        </header>
        <div class="scm-dialog-body">
          <p v-if="error" class="scm-dialog-error" role="alert">{{ error }}</p>
          <div class="scm-form-grid">
            <label class="scm-field"><span class="scm-field-label scm-required">库位编码</span><input v-model="locationForm.code" class="scm-input" placeholder="A-03-01" /></label>
            <label class="scm-field"><span class="scm-field-label">名称</span><input v-model="locationForm.name" class="scm-input" /></label>
            <label class="scm-field"><span class="scm-field-label">分区</span><input v-model="locationForm.zone" class="scm-input" placeholder="A" /></label>
            <label class="scm-field"><span class="scm-field-label">类型</span><input v-model="locationForm.type" class="scm-input" placeholder="货架 / 地堆" /></label>
            <label class="scm-field"><span class="scm-field-label">容量</span><input v-model.number="locationForm.capacity" class="scm-input" type="number" min="0" /></label>
          </div>
        </div>
        <footer class="scm-dialog-foot">
          <span class="scm-muted" style="font-size: 11px;">库位归属 {{ selected?.code }}</span>
          <div class="scm-dialog-actions">
            <button class="scm-btn" type="button" @click="locationOpen = false">取消</button>
            <button class="scm-btn primary" type="button" :disabled="saving" @click="submitLocation">新增库位</button>
          </div>
        </footer>
      </div>
    </div>
  </section>
</template>
